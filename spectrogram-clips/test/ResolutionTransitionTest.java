package uk.co.palette.spectrogram;

import java.io.*;
import javax.sound.sampled.*;

public final class ResolutionTransitionTest {
    public static void main(String[] args) throws Exception {
        File file=File.createTempFile("spectrogram-resolution-", ".wav");
        file.deleteOnExit();
        int samples=8192;
        byte[] pcm=new byte[2*samples];
        for(int i=0;i<samples;i++){
            short value=(short)(20000*Math.sin(2*Math.PI*440*i/48000.0));
            pcm[2*i]=(byte)value;
            pcm[2*i+1]=(byte)(value>>8);
        }
        try(var input=new AudioInputStream(new ByteArrayInputStream(pcm),
            new AudioFormat(48000,16,1,true,false),samples)){
            AudioSystem.write(input,AudioFileFormat.Type.WAVE,file);
        }
        var audio=new AnalysisCache.Audio(file,0,file.lastModified(),file.length());
        Object clip=new Object();
        var highest=new Spectrum.Resolution(4,3);
        try(var cache=new AnalysisCache(()->{},message->{})){
            Spectrum old=AnalysisCacheTest.await(cache,audio,clip,null,null);
            AnalysisCacheTest.awaitIdle(cache);
            AnalysisCacheTest.check(cache.request(audio,clip,AnalysisCacheTest.fade(.18),true,highest)==old,
                "Changing resolution and mapping together dropped the completed render");
            Spectrum updated=old;
            long deadline=System.nanoTime()+5_000_000_000L;
            while(updated==old && System.nanoTime()<deadline){
                updated=cache.request(audio,clip,AnalysisCacheTest.fade(.18),true,highest);
                Thread.sleep(10);
            }
            AnalysisCacheTest.check(updated!=null && updated.hop==32 && updated.bands==768,
                "High resolution failed to produce real new time and frequency data");
            AnalysisCacheTest.check(cache.request(audio,clip,AnalysisCacheTest.fade(.2),false,highest)==updated,
                "Unsupported replacement lost the last clip spectrum");
        }
        var style=new HeatPalette.Style(HeatPalette.TRACK,0,0);
        var image=SpectralRaster.render(4,16,null,new double[]{.08,.08,0,0},
            new Spectrum[]{Spectrum.read(file,0),Spectrum.read(file,0),null,null},0,null,
            style,new int[]{0xe82929,0x2958ff,-1,-1},new boolean[]{true,true,true,false});
        boolean different=false;
        for(int y=0;y<16;y++){
            different|=image.getRGB(0,y)!=image.getRGB(1,y);
            AnalysisCacheTest.check((image.getRGB(2,y)>>>24)==255 && image.getRGB(3,y)==0,
                "Pending source must have a background while gaps stay transparent");
        }
        AnalysisCacheTest.check(different,"Track colours produced identical spectra");
        System.out.println("PASS: true 32-sample / 768-band analysis, retention across changed mapping, track tint, and pending backgrounds");
    }
}
