package uk.co.palette.spectrogram;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javax.sound.sampled.*;

public final class StartupAnalysisTest {
    private static final int RATE=48_000;
    private static long start(){return System.nanoTime();}
    private static long ms(long start){return TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);}
    private static void check(boolean value,String explanation){if(!value)throw new AssertionError(explanation);}

    private static void write(Path file) throws IOException {
        int count=RATE*12;
        byte[] bytes=new byte[count*4];
        for(int i=0;i<count;i++){
            double second=i/(double)RATE;
            double amplitude=second<2?Math.exp(-second*15):second<6?Math.exp(-((second-2)%.5)*18):.7;
            for(int channel=0;channel<2;channel++){
                short sample=(short)(amplitude*18000*Math.sin(2*Math.PI*(330+110*channel)*second));
                int offset=i*4+channel*2;
                bytes[offset]=(byte)sample;
                bytes[offset+1]=(byte)(sample>>8);
            }
        }
        try(var input=new AudioInputStream(new ByteArrayInputStream(bytes),new AudioFormat(RATE,16,2,true,false),count)){
            AudioSystem.write(input,AudioFileFormat.Type.WAVE,file.toFile());
        }
    }

    private static ClipType awaitType(AnalysisCache cache,AnalysisCache.Audio audio,ClipType.Region region)throws Exception{
        long deadline=start()+TimeUnit.SECONDS.toNanos(10);
        while(start()<deadline){
            ClipType type=cache.classify(audio,region);
            if(type!=null)return type;
            Thread.sleep(4);
        }
        throw new AssertionError("Classifier timed out");
    }

    private static Spectrum awaitDetail(AnalysisCache cache,AnalysisCache.Audio audio,Object clip,FadeEnvelope fade)throws Exception{
        long deadline=start()+TimeUnit.SECONDS.toNanos(15);
        while(start()<deadline){
            Spectrum spectrum=cache.request(audio,clip,fade,true);
            if(spectrum!=null&&spectrum.resolution.equals(Spectrum.Resolution.DEFAULT))return spectrum;
            Thread.sleep(4);
        }
        throw new AssertionError("Analysis timed out");
    }

    public static void main(String[] args)throws Exception{
        Path directory=Files.createTempDirectory("spectrogram-startup-");
        try{
            Path file=directory.resolve("three-types.wav"),cacheDir=directory.resolve("spectra");
            write(file);
            var audio=new AnalysisCache.Audio(file.toFile(),-2,Files.getLastModifiedTime(file).toMillis(),Files.size(file));
            var hit=ClipType.Region.between(0,1);
            var loop=ClipType.Region.between(2,6);
            var pad=ClipType.Region.between(6,12);
            var padFade=AnalysisCacheTest.fade(.25);
            Spectrum a,b;
            CountDownLatch preview=new CountDownLatch(1),release=new CountDownLatch(1);
            long cold=start();
            try(var cache=new AnalysisCache(()->{},message->{
                if(message.startsWith("Spectrum preview")&&preview.getCount()>0){
                    preview.countDown();
                    try{check(release.await(5,TimeUnit.SECONDS),"Preview gate timed out");}
                    catch(InterruptedException e){Thread.currentThread().interrupt();}
                }
            },cacheDir,2,true)){
                check(awaitType(cache,audio,hit)==ClipType.TRANSIENT,"Expected a transient for the trimmed hit");
                check(awaitType(cache,audio,loop)==ClipType.RHYTHMIC,"Expected rhythmic for the trimmed loop");
                check(awaitType(cache,audio,pad)==ClipType.SUSTAINED,"Expected sustained for the trimmed pad");
                Object clip=new Object(),other=new Object();
                cache.request(audio,clip,null,true);
                try{
                    check(preview.await(10,TimeUnit.SECONDS),"Cold source did not publish a preview");
                    Spectrum quick=cache.request(audio,clip,null,true);
                    check(quick!=null&&quick.hop>=1024&&quick.bands==96,"Invalid preview");
                    cache.request(audio,other,padFade,true);
                }finally{release.countDown();}
                a=awaitDetail(cache,audio,clip,null);
                b=awaitDetail(cache,audio,other,padFade);
                check(cache.counts()[0]==1,"Classification, preview and concurrent variants decoded PCM more than once");
                check(cache.counts()[1]==1,"Fade recomputed unexpectedly");
            }
            long coldMs=ms(cold),warm=start();
            try(var cache=new AnalysisCache(()->{},s->{},cacheDir,2,true)){
                check(awaitType(cache,audio,hit)==ClipType.TRANSIENT,"Saved type lost on reopen");
                Spectrum reopened=awaitDetail(cache,audio,new Object(),null);
                Spectrum reopenedFade=awaitDetail(cache,audio,new Object(),padFade);
                check(Arrays.deepEquals(a.levels,reopened.levels)&&Arrays.deepEquals(b.levels,reopenedFade.levels),
                    "Disk cache did not preserve exact spectral data");
                check(cache.counts()[0]==0&&cache.counts()[1]==0,"Reopen did unnecessary decoding or fade FFT");
            }
            long warmMs=ms(warm);
            Spectrum.Pcm pcm=Spectrum.decode(file.toFile());
            // Compare the same FFT, file and output on each worker count.
            byte[][] reference=null;
            for(int workers:new int[]{1,2,4,Runtime.getRuntime().availableProcessors()}){
                ForkJoinPool pool=new ForkJoinPool(workers);
                try{
                    long begin=start();
                    Spectrum result=pool.submit(()->pcm.spectrum(-2,Spectrum.Resolution.DEFAULT,false,null)).get();
                    if(reference==null)reference=result.levels;
                    else check(Arrays.deepEquals(reference,result.levels),"Parallel FFT changed results");
                    System.out.println("Default FFT with "+workers+" worker(s): "+ms(begin)+" ms");
                }finally{pool.shutdown();}
            }
            System.out.println("PASS: preview, trimmed audio types, shared decode, parallel FFT equivalence, zero-decode reopen");
            System.out.println("12 s stereo fixture with one fade: cold "+coldMs+" ms, warm "+warmMs+" ms");
        }finally{
            try(var files=Files.walk(directory)){
                for(Path entry:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(entry);
            }
        }
    }
}
