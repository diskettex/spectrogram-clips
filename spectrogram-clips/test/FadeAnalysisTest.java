package uk.co.palette.spectrogram;
public class FadeAnalysisTest {
 public static void main(String[] args){
  float rate=48000;float[] raw=new float[48000];
  for(int i=0;i<raw.length;i++)raw[i]=(float)(.7*Math.sin(2*Math.PI*440*i/rate));
  Spectrum base=Spectrum.analyse(raw,rate);
  for(boolean cosine:new boolean[]{false,true})for(double shape:new double[]{.5,1,2}){
   var curve=new FadeEnvelope.Curve(1,.02,.2,cosine,cosine,shape,shape,2,2);
   var envelope=new FadeEnvelope(curve,null,1,0,0,0,0,0,1,1);
   Spectrum result=base.faded(envelope);float[] faded=raw.clone();
   for(int i=0;i<faded.length;i++)faded[i]*=(float)envelope.applyAsDouble(i/(double)rate);
   Spectrum reference=Spectrum.analyse(faded,rate);
   for(int f=0;f<reference.levels.length;f++)if(!java.util.Arrays.equals(result.levels[f],reference.levels[f]))throw new AssertionError("FFT mismatch");
   if(result.levels[70]!=base.levels[70])throw new AssertionError("Unchanged interior FFT not reused");
  }
  var hard=base.faded(t->t<.5?0:1);
  int frame=(int)(.5*rate/Spectrum.HOP),differences=0;
  for(int b=0;b<Spectrum.BANDS;b++)if(hard.levels[frame][b]!=base.levels[frame][b])differences++;
  if(differences<10)throw new AssertionError("Sharp boundary did not change frequency content");
  System.out.println("PASS: six fade curves match direct sample-multiply FFT; unchanged frames reused; sharp boundary changes spectrum");
 }
}
