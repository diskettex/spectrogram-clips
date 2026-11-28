package uk.co.palette.spectrogram;
import java.io.*;
import javax.sound.sampled.*;
import java.util.*;
public class AnalysisCacheTest {
 static void check(boolean v,String s){if(!v)throw new AssertionError(s);}
 static FadeEnvelope fade(double in){return new FadeEnvelope(new FadeEnvelope.Curve(1,in,0,false,false,1,1,1,1),null,1,0,0,0,0,0,1,1);}
 static Spectrum await(AnalysisCache c,AnalysisCache.Audio a,Object owner,FadeEnvelope e,Spectrum old)throws Exception{
  long end=System.nanoTime()+5_000_000_000L;
  while(System.nanoTime()<end){Spectrum s=c.request(a,owner,e,true);if(s!=null&&s!=old)return s;Thread.sleep(10);}
  throw new AssertionError("Analysis timed out");
 }
 static void awaitIdle(AnalysisCache c)throws Exception{
  long end=System.nanoTime()+5_000_000_000L;
  while(System.nanoTime()<end){if(c.counts()[2]==0)return;Thread.sleep(5);}
  throw new AssertionError("Analysis worker did not become idle");
 }
 public static void main(String[] args)throws Exception{
  File file=File.createTempFile("spectrogram-cache-", ".wav");file.deleteOnExit();
  byte[] pcm=new byte[48000*2];for(int i=0;i<48000;i++){short v=(short)(20000*Math.sin(2*Math.PI*440*i/48000.));pcm[2*i]=(byte)v;pcm[2*i+1]=(byte)(v>>8);}
  try(var stream=new AudioInputStream(new ByteArrayInputStream(pcm),new AudioFormat(48000,16,1,true,false),48000)){AudioSystem.write(stream,AudioFileFormat.Type.WAVE,file);}
  var audio=new AnalysisCache.Audio(file,0,file.lastModified(),file.length());Object owner=new Object();
  try(var cache=new AnalysisCache(()->{},s->{})){
   Spectrum first=await(cache,audio,owner,fade(.1),null);awaitIdle(cache);long[] before=cache.counts();
   cache.hold(true);
   check(cache.request(audio,new Object(),fade(.1),true)==first,
       "Held new view slot did not reuse its completed exact-key spectrum");
   check(Arrays.equals(before,cache.counts()),"Cached held-view seed changed analysis counts");
   check(cache.request(audio,new Object(),fade(.315),true)==null,
       "Held new view slot displayed an uncached fade variant");
   check(Arrays.equals(before,cache.counts()),"Uncached held-view request scheduled work");
   for(int i=1;i<100;i++)check(cache.request(audio,owner,fade(.1+i*.005),true)==first,"Old result lost during drag");
   Thread.sleep(50);check(Arrays.equals(before,cache.counts()),"Analysis ran during hold");
   cache.hold(false);
   check(cache.request(audio,owner,fade(.7),true)==first,"Pending replacement flashed");
   Spectrum second=await(cache,audio,owner,fade(.7),first);
   check(cache.counts()[0]==1&&cache.counts()[1]==2,"Expected one decode and two committed fades");
   for(int i=0;i<500;i++)check(cache.request(audio,owner,fade(.7),true)==second,"View-only redraw changed analysis");
   check(cache.counts()[1]==2,"Redraw repeated FFT");
   // A pan/zoom can map the same source and fade through different visible slots.
   // Those slots must reuse the completed analysis rather than scheduling another fade.
   Object viewOwner=null;
   for(int i=0;i<100;i++){
    viewOwner=new Object();
    check(cache.request(audio,viewOwner,fade(.7),true)==second,"View change missed cached fade");
   }
   check(cache.counts()[0]==1&&cache.counts()[1]==2,"View changes repeated source or fade analysis");
   Spectrum original=cache.request(audio,new Object(),null,true);
   check(original!=null&&cache.counts()[0]==1&&cache.counts()[1]==2,"Original spectrum was not reused");
   check(cache.request(audio,viewOwner,fade(.8),false)==second,"Unsupported mapping lost completed display");
   FadeEnvelope unity=new FadeEnvelope(new FadeEnvelope.Curve(999,0,0,true,true,9,8,7,6),null,3,47,22,4,0,0,222,1);
   check(FadeEnvelope.canonical(unity)==null,"Unity envelope was not normalized");
   // Canonical keys fold affine offsets and remove inactive endpoint parameters;
   // verify the resulting envelope remains sample-equivalent across curve modes.
   for(boolean inCos:new boolean[]{false,true})for(boolean outCos:new boolean[]{false,true})
    for(double in:new double[]{-0.31,0,0.27})for(double out:new double[]{0,0.22})
     for(double origin:new double[]{-1.2,0,.01,.4}){
      FadeEnvelope.Curve a=new FadeEnvelope.Curve(.83,in,out,inCos,outCos,.63,1.4,2.2,1.7);
      FadeEnvelope.Curve b=new FadeEnvelope.Curve(1.17,-.19,.28,!inCos,!outCos,1.2,.71,1.4,2.3);
      FadeEnvelope e=new FadeEnvelope(a,b,1.4,origin,.3,.6,0,0,1,.8);
      FadeEnvelope canon=FadeEnvelope.canonical(e);
      for(int i=0;i<1000;i++)check(Math.abs(e.applyAsDouble(i/1000.)-canon.applyAsDouble(i/1000.))<1e-8,"Canonical envelope changed gain");
     }
  }
  System.out.println("PASS: release-only scheduling, old-result retention, view reuse, one source decode, canonical envelope equivalence, unity normalization");
 }
}
