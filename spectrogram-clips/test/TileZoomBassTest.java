package uk.co.palette.spectrogram;

import java.nio.file.*;
import java.util.Arrays;
import java.util.Comparator;

public final class TileZoomBassTest {
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    public static void main(String[] args)throws Exception{
        int rate=48_000;
        float[] samples=new float[rate*17];
        for(int i=0;i<samples.length;i++)
            samples[i]=(float)(.4*Math.sin(2*Math.PI*53*i/rate)+.15*Math.sin(2*Math.PI*880*i/rate));
        var pcm=new Spectrum.Pcm(rate,samples,null);
        var resolution=Spectrum.Resolution.DEFAULT;
        Spectrum whole=pcm.spectrum(0,resolution,false,null);
        var fade=AnalysisCacheTest.fade(.2);
        Spectrum fullFade=whole.faded(fade);
        for(int tile=0;tile<3;tile++){
            Spectrum piece=pcm.spectrum(0,resolution,false,fade,tile);
            check(piece.levels.length<whole.levels.length,"Tile recomputed the whole source");
            for(int i=0;i<piece.levels.length;i++)
                check(Arrays.equals(piece.levels[i],fullFade.levels[i+piece.firstFrame]),"Fade or FFT changed at tile boundary");
            if(tile==1)check(piece.covers(8.001)&&piece.covers(15.999)&&!piece.covers(7),"Invalid source-time mapping");
        }
        byte[][] data=new byte[127][192];
        data[38][15]=(byte)210;
        data[119][70]=(byte)240;
        var sparse=new Spectrum(48_000,data,data.length/187.5,null,resolution,256);
        byte[] levels=new byte[192];
        sparse.peaks().between(15,70,levels);
        check((levels[15]&255)==210&&levels[70]==0,"Peak hierarchy dropped a short event or included an offscreen event");
        double[] times={.31,.31};
        var image=SpectralRaster.render(2,90,null,times,new Spectrum[]{sparse,sparse},0,null,
            HeatPalette.DEFAULT_STYLE,null,null,null,new double[]{.3,0},new int[]{1,1});
        boolean different=false;
        for(int y=0;y<90;y++)different|=image.getRGB(0,y)!=image.getRGB(1,y);
        check(different,"Zoomed-out raster still point-sampled and lost an attack");
        var dragging=SpectralRaster.render(2,220,new boolean[]{true,false},times,
            new Spectrum[]{sparse,sparse},0,null,HeatPalette.DEFAULT_STYLE,null,null,null,
            new double[]{.3,0},new int[]{1,1},true);
        for(int y=0;y<220;y++){
            check((dragging.getRGB(0,y)>>>24)==255,"Drag preview left an undrawn row");
            check(dragging.getRGB(1,y)==0,"Drag preview filled a hidden column");
        }
        check(FrequencyScale.fontSize(240,0)>FrequencyScale.fontSize(48,0),"Auto label size ignored clip height");
        check(FrequencyScale.fontSize(200,2)>FrequencyScale.fontSize(200,1),"Large label option did not increase text size");
        check(FrequencyRange.BASS.lastBand(whole)<FrequencyRange.FULL.lastBand(whole),"Bass range did not crop higher frequencies");
        Spectrum detail=pcm.spectrum(0,new Spectrum.Resolution(1,1,true),false,null,1);
        Spectrum plain=pcm.spectrum(0,resolution,false,null,1);
        int at=(int)(9.5*rate/plain.hop)-plain.firstFrame;
        int mid=(int)FrequencyRange.index(plain,880);
        check(detail.levels[at][mid]==plain.levels[at][mid],"Bass detail changed a mid-frequency value");
        check(!Arrays.equals(detail.levels[at],plain.levels[at]),"Bass detail had no effect on the spectrum");

        // Compare fractional-bin bass levels against a direct windowed Fourier sum.
        // Around the 53 Hz tone, adjacent log bands share FFT bins but have distinct levels.
        int frame=whole.levels.length/2,fft=resolution.fft();
        for(int band=0;band<whole.bands;band++){
            double hz=Spectrum.MIN_HZ*Math.pow(rate/(2.0*Spectrum.MIN_HZ),(band+.5)/whole.bands);
            if(hz<44||hz>62)continue;
            double re=0,im=0;
            for(int n=0;n<fft;n++){
                double sample=samples[frame*whole.hop+n-fft/2]*(.5-.5*Math.cos(2*Math.PI*n/(fft-1)));
                double phase=2*Math.PI*hz*n/rate;
                re+=sample*Math.cos(phase);
                im-=sample*Math.sin(phase);
            }
            double db=10*Math.log10((re*re+im*im)*16/(fft*(double)fft));
            int reference=(int)Math.round(255*(db+80)/80);
            check(Math.abs(reference-(whole.levels[frame][band]&255))<=3,
                "Bass band at "+hz+" Hz missed the direct windowed Fourier level");
        }

        Path directory=Files.createTempDirectory("spec-tiles-");
        try{
            var audio=new AnalysisCache.Audio(directory.resolve("mock.wav").toFile(),0,12,3456);
            var disk=new SpectrumDiskCache(directory);
            disk.save(audio,null,plain,1);
            var restored=disk.load(audio,null,resolution,1);
            check(restored!=null&&restored.firstFrame==plain.firstFrame&&Arrays.deepEquals(restored.levels,plain.levels),
                "Cached tile lost its offset or data on reopen");
            check(disk.load(audio,null,resolution,2)==null,"Unanalysed tile wrongly appeared cached");
            Spectrum overview=pcm.spectrum(0,new Spectrum.Resolution(0,0),true,null,Spectrum.OVERVIEW);
            disk.save(audio,null,overview,Spectrum.OVERVIEW);
            check(disk.load(audio,null,overview.resolution,Spectrum.OVERVIEW)!=null,"Overview failed to reopen");
        }finally{
            try(var files=Files.walk(directory)){
                for(Path entry:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(entry);
            }
        }
        System.out.println("PASS: fade-exact tiles and boundaries, disk reuse, peak-preserving zoom, bass filter and longer low-frequency FFT");
    }
}
