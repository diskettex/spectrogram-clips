package uk.co.palette.spectrogram;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.File;
import java.io.ByteArrayInputStream;
import javax.sound.sampled.*;
public class SpectrumTest {
    public static void main(String[] args) throws Exception {
        if(HeatPalette.rgb(0)!=0x202023 || HeatPalette.rgb(255)!=0xffffbd) throw new AssertionError("Palette endpoints");
        int rate=48000;
        float[] signal=new float[rate*4];
        for(int i=0;i<signal.length;i++) {
            double t=i/(double)rate;
            signal[i]=(float)(t<1 ? .7*Math.sin(2*Math.PI*440*t) :
                t<2 ? .7*Math.sin(2*Math.PI*880*t) :
                t<3 ? .5*Math.sin(2*Math.PI*440*t)+.25*Math.sin(2*Math.PI*1320*t) : 0);
        }
        Spectrum s=Spectrum.analyse(signal,rate);
        byte[] pcm=new byte[signal.length*2];
        for(int i=0;i<signal.length;i++) {
            short v=(short)Math.round(signal[i]*32767);
            pcm[i*2]=(byte)v; pcm[i*2+1]=(byte)(v>>8);
        }
        File wav=new File(new File(args[0]).getParentFile(),"spectrogram-test.wav");
        try(AudioInputStream audio=new AudioInputStream(new ByteArrayInputStream(pcm),new AudioFormat(rate,16,1,true,false),signal.length)) {
            AudioSystem.write(audio,AudioFileFormat.Type.WAVE,wav);
        }
        Spectrum decoded=Spectrum.read(wav,0);
        if(decoded.duration!=4) throw new AssertionError("WAV duration");
        for(int b=0;b<Spectrum.BANDS;b++) if(Math.abs(decoded.level(.5,b)-s.level(.5,b))>2) throw new AssertionError("WAV decoding mismatch");
        int peak=0;
        for(int b=0;b<Spectrum.BANDS;b++) if(s.level(.5,b)>s.level(.5,peak)) peak=b;
        double hz=Spectrum.MIN_HZ*Math.pow(rate/(2.0*Spectrum.MIN_HZ),(peak+.5)/Spectrum.BANDS);
        if(Math.abs(hz-440)>60) throw new AssertionError("440 Hz peak misaligned: "+hz);
        for(int b=0;b<Spectrum.BANDS;b++) if(s.level(3.5,b)!=0) throw new AssertionError("Silence not black");
        if(s.level(-1,10)!=0 || s.level(4,10)!=0) throw new AssertionError("Out-of-range time");
        BufferedImage image=new BufferedImage(960,288,BufferedImage.TYPE_INT_RGB);
        for(int x=0;x<960;x++) for(int y=0;y<288;y++) {
            int v=s.level(x/240.0,(287-y)*Spectrum.BANDS/288);
            image.setRGB(x,y,HeatPalette.rgb(v));
        }
        ImageIO.write(image,"png",new File(args[0]));
        System.out.println("PASS: PCM WAV decoding, frequency location, silence, bounds, four-second spectral preview");
    }
}
