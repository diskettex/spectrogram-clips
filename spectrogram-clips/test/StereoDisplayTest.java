package uk.co.palette.spectrogram;
import javax.sound.sampled.*;
import java.io.*;
import java.nio.file.*;
public class StereoDisplayTest {
 public static void main(String[] args)throws Exception{
  Path path=Files.createTempFile("spectro-stereo-", ".wav");
  try{
   byte[] pcm=new byte[48000*4];
   for(int i=0;i<48000;i++){
    short value=(short)(20000*Math.sin(2*Math.PI*440*i/48000));
    for(int c=0;c<2;c++){int sample=c==0?value:-value,p=i*4+c*2;pcm[p]=(byte)sample;pcm[p+1]=(byte)(sample>>8);}
   }
   AudioFormat format=new AudioFormat(48000,16,2,true,false);
   AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(pcm),format,48000),AudioFileFormat.Type.WAVE,path.toFile());
   Spectrum left=Spectrum.read(path.toFile(),0),mixed=Spectrum.read(path.toFile(),-1),combined=Spectrum.read(path.toFile(),-2);
   int peak=0;
   for(int b=1;b<Spectrum.BANDS;b++)if(left.level(.5,b)>left.level(.5,peak))peak=b;
   if(mixed.level(.5,peak)!=0)throw new AssertionError("Expected cancellation in audio average");
   if(Math.abs(left.level(.5,peak)-combined.level(.5,peak))>1)throw new AssertionError("Energy lost in combined view");
   Spectrum faded=combined.faded(t->.5);
   if(Math.abs(combined.level(.5,peak)-faded.level(.5,peak)-19)>2)throw new AssertionError("Combined gain incorrect");
   if(combined.displayOnly().retainedBytes()>=combined.retainedBytes())throw new AssertionError("Display retains source PCM");
   if(combined.displayOnly()!=combined.displayOnly())throw new AssertionError("Unstable display identity");
   System.out.println("PASS: combined stereo preserves opposite-phase energy, gain, and PCM-free display");
  }finally{Files.deleteIfExists(path);}
 }
}
