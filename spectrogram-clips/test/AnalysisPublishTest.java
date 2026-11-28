package uk.co.palette.spectrogram;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.sound.sampled.*;
/** A completed channel must not replace the old view ahead of its sibling. */
public final class AnalysisPublishTest {
 public static void main(String[] args)throws Exception{
  File file=File.createTempFile("spectrogram-publish-",".wav");file.deleteOnExit();
  byte[] pcm=new byte[48000*4];
  for(int i=0;i<48000;i++)for(int c=0;c<2;c++){
   short v=(short)(20000*Math.sin(2*Math.PI*(440+220*c)*i/48000.));
   int at=4*i+2*c;pcm[at]=(byte)v;pcm[at+1]=(byte)(v>>8);
  }
  try(var stream=new AudioInputStream(new ByteArrayInputStream(pcm),new AudioFormat(48000,16,2,true,false),48000)){
   AudioSystem.write(stream,AudioFileFormat.Type.WAVE,file);
  }
  var a=new AnalysisCache.Audio(file,0,file.lastModified(),file.length());
  var b=new AnalysisCache.Audio(file,1,file.lastModified(),file.length());
  Object owner=new Object();AtomicBoolean gate=new AtomicBoolean();
  CountDownLatch firstReady=new CountDownLatch(1),release=new CountDownLatch(1);
  try(var cache=new AnalysisCache(()->{},message->{
   if(message.startsWith("Analysis ready")&&gate.compareAndSet(true,false)){
    firstReady.countDown();try{if(!release.await(5,TimeUnit.SECONDS))throw new AssertionError("Gate timed out");}
    catch(InterruptedException ex){Thread.currentThread().interrupt();}
   }
  })){
   var initial=AnalysisCacheTest.fade(.1);var changed=AnalysisCacheTest.fade(.7);
   var mixAudio=new AnalysisCache.Audio(file,-1,file.lastModified(),file.length());
   Spectrum mix=AnalysisCacheTest.await(cache,mixAudio,owner,initial,null);AnalysisCacheTest.awaitIdle(cache);
   long[] before=cache.counts();cache.hold(true);
   AnalysisCacheTest.check(cache.request(a,owner,initial,true)==mix,"Expanded left lane lost completed mix");
   AnalysisCacheTest.check(cache.request(b,owner,initial,true)==mix,"Expanded right lane lost completed mix");
   AnalysisCacheTest.check(java.util.Arrays.equals(before,cache.counts()),"Auto-height started work during hold");
   cache.hold(false);
   Spectrum oldA=AnalysisCacheTest.await(cache,a,owner,initial,mix);
   Spectrum oldB=AnalysisCacheTest.await(cache,b,owner,initial,mix);AnalysisCacheTest.awaitIdle(cache);
   gate.set(true);cache.request(a,owner,changed,true);cache.request(b,owner,changed,true);
   AnalysisCacheTest.check(firstReady.await(5,TimeUnit.SECONDS),"First channel did not complete");
   try{
    AnalysisCacheTest.check(cache.request(a,owner,changed,true)==oldA,"First channel published before sibling");
    AnalysisCacheTest.check(cache.request(b,owner,changed,true)==oldB,"Pending sibling lost old display");
   }finally{release.countDown();}
   AnalysisCacheTest.awaitIdle(cache);
   AnalysisCacheTest.check(cache.request(a,owner,changed,true)!=oldA,"First channel did not publish");
   AnalysisCacheTest.check(cache.request(b,owner,changed,true)!=oldB,"Second channel did not publish");
  }
  System.out.println("PASS: stereo variants publish together after analysis settles");
 }
}
