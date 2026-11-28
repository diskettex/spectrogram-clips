package uk.co.palette.spectrogram;

import javax.sound.sampled.*;
import java.io.*;
import java.util.Arrays;
import java.util.function.DoubleUnaryOperator;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ForkJoinTask;
import java.util.concurrent.RecursiveAction;

/** Source-file analysis, independent of Bitwig. Bounds make this an intentionally small prototype. */
public final class Spectrum {
    public static final int FFT = 4096, HOP = 256, BANDS = 192;
    static final int MIN_HZ=20;
    public static final int MAX_SECONDS = 600;
    static final int MAX_SAMPLES = 32_000_000;
    record Resolution(int time,int frequency,boolean bassDetail) {
        Resolution(int time,int frequency){this(time,frequency,false);}
        int bassFft(){return bassDetail?Math.min(32768,fft()*4):fft();}
        static final Resolution DEFAULT = new Resolution(1, 1);
        int fft() { return 2048 << frequency; }
        int bands() { return 96 << frequency; }
        int hop(int samples) {
            int requested = 512 >> time;
            // Bound retained levels and total FFT work on long sources.
            int maxFrames = Math.min(125_000, 512_000_000 / (fft()+(bassFft()==fft()?0:bassFft())));
            return Math.max(requested, (samples + maxFrames - 1) / maxFrames);
        }
    }

    private static final double[] LEVEL_POWER = new double[256];
    private static final double[][] STAGE_REAL = new double[15][];
    private static final double[][] STAGE_IMAGINARY = new double[15][];
    private static final ConcurrentHashMap<Integer,double[]> WINDOWS = new ConcurrentHashMap<>();
    static {
        for(int level=0;level<256;level++)LEVEL_POWER[level]=Math.pow(10,(level*80.0/255-80)/10);
        for (int stage = 0, len = 2; stage < STAGE_REAL.length; stage++, len <<= 1) {
            double angle = -2 * Math.PI / len;
            double cr = Math.cos(angle), ci = Math.sin(angle);
            double wr = 1, wi = 0;
            double[] real = new double[len / 2], imaginary = new double[len / 2];
            for (int j = 0; j < real.length; j++) {
                real[j] = wr;
                imaginary[j] = wi;
                double next = wr*cr-wi*ci;
                wi=wr*ci+wi*cr;
                wr=next;
            }
            STAGE_REAL[stage] = real;
            STAGE_IMAGINARY[stage] = imaginary;
        }
    }
    private record BandBounds(int[] first,int[] last,int[] centreBin,double[][] weights) {}
    private static double[] makeWindow(int fft) {
        double[] window = new double[fft];
        for (int i = 0; i < fft; i++)
            window[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (fft - 1));
        return window;
    }
    private static BandBounds bandBounds(float rate, int fft, int count) {
        int[] first = new int[count], last = new int[count];
        int[] centreBin=new int[count];
        Arrays.fill(centreBin,-1);
        double[][] weights=new double[count][];
        for (int band = 0; band < count; band++) {
            double lo = MIN_HZ*fft/rate*Math.pow(rate/(2.0*MIN_HZ),band/(double)count);
            double hi = MIN_HZ*fft/rate*Math.pow(rate/(2.0*MIN_HZ),(band+1)/(double)count);
            first[band]=Math.max(1,(int)Math.ceil(lo));
            last[band]=Math.min(fft/2,(int)Math.floor(hi));
            if(hi-lo>=1&&first[band]<=last[band])continue;
            // Sample narrow log bands at their geometric centres. Centre the FFT phase
            // before cubic interpolation so neighbouring bins of a Hann-windowed tone add correctly.
            double centre=Math.sqrt(lo*hi);
            int bin=(int)Math.floor(centre);
            double t=centre-bin,t2=t*t,t3=t2*t;
            centreBin[band]=bin;
            weights[band]=new double[]{.5*t*(1-t)*(1-t),1-2.5*t2+1.5*t3,
                -(.5*t+2*t2-1.5*t3),.5*(t3-t2)};
        }
        return new BandBounds(first,last,centreBin,weights);
    }
    public final float rate;
    public final byte[][] levels;
    public final double duration;

    final float[] samples;
    final Resolution resolution;
    final int bands, hop, firstFrame;
    static final int WHOLE=-1, OVERVIEW=-2, TILE_SECONDS=8;
    static final double OVERVIEW_THRESHOLD=.12;
    static final Resolution OVERVIEW_RESOLUTION=new Resolution(0,0);
    private volatile SpectralPeaks peaks;
    static int overviewHop(int samples){return Math.max(1024,(samples+1023)/1024);}
    static int tile(double seconds){return Math.max(0,(int)(seconds/TILE_SECONDS));}
    static int firstTileFrame(int tile,float rate,int hop){
        return Math.max(0,(int)Math.floor((tile*(double)TILE_SECONDS-OVERVIEW_THRESHOLD*.5)*rate/hop)-1);
    }
    static int lastTileFrame(int tile,float rate,int hop,int totalFrames){
        return Math.min(totalFrames,(int)Math.ceil(((tile+1.0)*TILE_SECONDS+OVERVIEW_THRESHOLD*.5)*rate/hop)+2);
    }
    SpectralPeaks peaks(){
        SpectralPeaks index=peaks;
        if(index!=null)return index;
        synchronized(this){if(peaks==null)peaks=new SpectralPeaks(levels,bands);return peaks;}
    }
    boolean covers(double seconds){
        double frame=seconds*rate/hop;
        return Double.isFinite(seconds)&&seconds>=0&&seconds<duration&&frame>=firstFrame
            &&frame<firstFrame+levels.length;
    }
    private volatile Spectrum displayOnly;
    private Spectrum combinedLeft,combinedRight;
    Spectrum(float rate, byte[][] levels, double duration,float[] samples,Resolution resolution,int hop) {
        this(rate,levels,duration,samples,resolution,hop,0);
    }
    Spectrum(float rate,byte[][] levels,double duration,float[] samples,Resolution resolution,int hop,int firstFrame){
        this.resolution=resolution;this.hop=hop;this.bands=resolution.bands();this.firstFrame=firstFrame;
        this.samples=samples;
        this.rate = rate; this.levels = levels; this.duration = duration;
    }

    public static Spectrum read(File file, int channel) throws Exception {
        return read(file,channel,Resolution.DEFAULT);
    }

    static Spectrum read(File file, int channel, Resolution resolution) throws Exception {
        return decode(file).spectrum(channel,resolution,false,null);
    }

    record Pcm(float rate,float[] left,float[] right) {
        long bytes(){return (long)left.length*Float.BYTES*(right==null?1:2);}
        Spectrum spectrum(int channel,Resolution resolution,boolean preview,DoubleUnaryOperator envelope){
            return spectrum(channel,resolution,preview,envelope,WHOLE);
        }
        Spectrum spectrum(int channel,Resolution resolution,boolean preview,DoubleUnaryOperator envelope,int tile){
            if(channel==-2&&right!=null){
                return combine(analyse(left,rate,resolution,envelope,null,preview,tile),
                    analyse(right,rate,resolution,envelope,null,preview,tile),!preview&&envelope==null&&tile==WHOLE);
            }
            float[] samples=channel==1&&right!=null?right:left;
            if(channel==-1&&right!=null){
                samples=new float[left.length];
                for(int i=0;i<samples.length;i++)samples[i]=(left[i]+right[i])*.5f;
            }
            return analyse(samples,rate,resolution,envelope,null,preview,tile);
        }
    }

    static Pcm decode(File file) throws Exception {
        try (AudioInputStream input = AudioSystem.getAudioInputStream(file)) {
            AudioFormat f=input.getFormat();
            int channels=f.getChannels();
            if(channels<1||channels>2||f.getSampleRate()<8000||f.getSampleRate()>192000)
                throw new IOException("Prototype supports mono/stereo audio at 8–192 kHz");
            AudioFormat target=new AudioFormat(AudioFormat.Encoding.PCM_SIGNED,
                f.getSampleRate(),16,channels,channels*2,f.getSampleRate(),false);
            try(AudioInputStream pcm=AudioSystem.getAudioInputStream(target,input)){
                int frameSize=channels*2;
                int maxFrames=(int)maximumFrames(f.getSampleRate());
                long declared=pcm.getFrameLength();
                if(declared>=0&&!frameCountAllowed(declared,f.getSampleRate()))
                    throw new IOException("Prototype limit: source must be at most 600 seconds and 32 million samples per channel");
                int initial=declared>=0?(int)declared:Math.min(8192,maxFrames);
                float[] left=new float[initial],right=channels==2?new float[initial]:null;
                byte[] block=new byte[65_536];
                int count=0;
                for(int read;(read=pcm.read(block,0,block.length))>=0;){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    if(read%frameSize!=0)throw new IOException("Partial PCM frame");
                    int frames=read/frameSize;
                    long next=(long)count+frames;
                    if(!frameCountAllowed(next,f.getSampleRate()))
                        throw new IOException("Prototype limit: source must be at most 600 seconds and 32 million samples per channel");
                    if(next>left.length){
                        int grown=(int)Math.min(maxFrames,Math.max(next,Math.max(8192L,left.length*2L)));
                        left=Arrays.copyOf(left,grown);
                        if(right!=null)right=Arrays.copyOf(right,grown);
                    }
                    for(int i=0,p=0;i<frames;i++,p+=frameSize){
                        left[count+i]=sample(block,p);
                        if(right!=null)right[count+i]=sample(block,p+2);
                    }
                    count+=frames;
                }
                return new Pcm(f.getSampleRate(),count==left.length?left:Arrays.copyOf(left,count),
                    right==null||count==right.length?right:Arrays.copyOf(right,count));
            }
        }
    }
    private static float sample(byte[] pcm,int offset){
        return (short)((pcm[offset]&255)|(pcm[offset+1]<<8))/32768f;
    }

    private static long maximumFrames(float rate) {
        return Math.min(MAX_SAMPLES, Math.max(0L, (long)((double)rate * MAX_SECONDS)));
    }
    static boolean frameCountAllowed(long frames, float rate) {
        return frames >= 0 && frames <= MAX_SAMPLES && frames <= (double)rate * MAX_SECONDS;
    }

    boolean hasSamples(){return samples!=null||combinedLeft!=null;}

    /** A stable lightweight view for raster/display caches; PCM remains only in the source cache. */
    Spectrum displayOnly() {
        if (samples == null&&combinedLeft==null) return this;
        Spectrum view = displayOnly;
        if (view != null) return view;
        synchronized (this) {
            if (displayOnly == null) displayOnly = new Spectrum(rate, levels, duration, null,resolution,hop,firstFrame);
            return displayOnly;
        }
    }
    long levelBytes(){
        long frames=levels.length;
        if(peaks!=null)frames+=frames/7; // The eight-to-one mip levels occupy at most one seventh more.
        return 16L+frames*(bands+24L);
    }
    long retainedBytes() { return levelBytes() + (samples == null ? 0L : (long)samples.length * Float.BYTES)
        +(combinedLeft==null?0:combinedLeft.retainedBytes()+combinedRight.retainedBytes()); }

    /** Mean channel power after analysis: opposite phase does not cancel spectral energy. */
    private static Spectrum combine(Spectrum left,Spectrum right,boolean retain){
        if(left.rate!=right.rate||left.levels.length!=right.levels.length)throw new IllegalArgumentException("Channel mismatch");
        byte[][] levels=new byte[left.levels.length][left.bands];
        for(int frame=0;frame<levels.length;frame++)for(int band=0;band<left.bands;band++){
            int a=left.levels[frame][band]&255,b=right.levels[frame][band]&255;
            double power=(LEVEL_POWER[a]+LEVEL_POWER[b])*.5;
            levels[frame][band]=(byte)Math.round(Math.max(0,Math.min(255,(10*Math.log10(power)+80)*255/80)));
        }
        Spectrum result=new Spectrum(left.rate,levels,left.duration,null,left.resolution,left.hop,left.firstFrame);
        if(retain){result.combinedLeft=left;result.combinedRight=right;}
        return result;
    }

    public static Spectrum analyse(float[] samples, float rate) {
        return analyse(samples,rate,Resolution.DEFAULT,null,null,false,WHOLE);
    }
    Spectrum faded(java.util.function.DoubleUnaryOperator envelope){
        if(combinedLeft!=null)return combine(combinedLeft.faded(envelope),combinedRight.faded(envelope),false);
        if(samples==null)throw new IllegalStateException("Display-only spectrum has no PCM samples");
        return analyse(samples,rate,resolution,envelope,this,false,WHOLE);
    }
    private static Spectrum analyse(float[] samples,float rate,Resolution resolution,DoubleUnaryOperator envelope,Spectrum base,boolean preview,int tile){
        if (!frameCountAllowed(samples.length, rate)) throw new IllegalArgumentException("Audio exceeds the 600-second / 32-million-sample limit");
        int fft=resolution.fft();
        int hop=preview?Math.max(1024,(samples.length+1023)/1024):resolution.hop(samples.length);
        int total=(samples.length+hop-1)/hop;
        if(tile==OVERVIEW&&samples.length>0)total++;
        int first=tile<0?0:Math.min(total,firstTileFrame(tile,rate,hop));
        int last=tile<0?total:lastTileFrame(tile,rate,hop,total);
        byte[][] levels=new byte[last-first][resolution.bands()];
        BandBounds bands=bandBounds(rate,fft,resolution.bands());
        double[] window=WINDOWS.computeIfAbsent(fft,Spectrum::makeWindow);
        int bassFft=resolution.bassFft();
        int bassBands=bassFft==fft?0:Math.max(0,(int)Math.floor(
            resolution.bands()*Math.log(250.0/MIN_HZ)/Math.log(rate/(2.0*MIN_HZ))));
        BandBounds bassBounds=bassBands==0?null:bandBounds(rate,bassFft,resolution.bands());
        double[] bassWindow=bassBands==0?null:WINDOWS.computeIfAbsent(bassFft,Spectrum::makeWindow);
        float[] processed=samples;
        int processedOffset=0;
        if(envelope!=null&&!preview){
            processedOffset=Math.max(0,first*hop-bassFft/2);
            int end=Math.max(processedOffset,Math.min(samples.length,last*hop+bassFft/2));
            processed=Arrays.copyOfRange(samples,processedOffset,end);
            for(int i=0;i<processed.length;i++)processed[i]*=(float)envelope.applyAsDouble((i+processedOffset)/(double)rate);
        }
        var task=new FrameAnalysis(samples,processed,processedOffset,levels,first,rate,hop,fft,bands,window,bassBands,bassBounds,bassWindow,base,preview?envelope:null,preview);
        var pool=ForkJoinTask.getPool();
        int chunks=pool==null||preview?1:Math.min(pool.getParallelism()*2,Math.max(1,levels.length/256));
        if(chunks<=1)task.run(0,levels.length);
        else{
            var work=new java.util.ArrayList<RecursiveAction>(chunks);
            for(int part=0;part<chunks;part++){
                int from=part*levels.length/chunks,to=(part+1)*levels.length/chunks;
                work.add(new RecursiveAction(){
                    protected void compute(){task.run(from,to);}
                });
            }
            ForkJoinTask.invokeAll(work);
        }
        return new Spectrum(rate,levels,samples.length/(double)rate,base==null&&!preview&&envelope==null&&tile<0?samples:null,resolution,hop,first);
    }

    private record FrameAnalysis(float[] samples,float[] processed,int processedOffset,byte[][] levels,int first,float rate,int hop,int fft,
        BandBounds bands,double[] window,int bassBands,BandBounds bassBounds,double[] bassWindow,
        Spectrum base,DoubleUnaryOperator previewEnvelope,boolean preview){
        void run(int from,int to){
            double[] re=new double[fft],im=new double[fft];
            int bassFft=bassWindow==null?fft:bassWindow.length;
            double[] bassRe=bassBands==0?null:new double[bassFft],bassIm=bassBands==0?null:new double[bassFft];
            int sampleCursor=Math.max(0,(first+from)*hop-bassFft/2),lastChanged=-1;
            for(int frame=from;frame<to;frame++){
                if(Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException();
                int centre=(frame+first)*hop;
                if(preview)centre=peakCentre(centre);
                if(base!=null){
                    int lo=Math.max(0,centre-bassFft/2),hi=Math.min(samples.length,centre+bassFft/2);
                    while(sampleCursor<hi){
                        if(processed[sampleCursor-processedOffset]!=samples[sampleCursor])lastChanged=sampleCursor;
                        sampleCursor++;
                    }
                    if(lastChanged<lo){levels[frame]=base.levels[frame];continue;}
                }
                transform(centre,window,re,im);
                store(levels[frame],bassBands,bands.first.length,bands,re,im);
                if(bassBands>0){
                    transform(centre,bassWindow,bassRe,bassIm);
                    store(levels[frame],0,bassBands,bassBounds,bassRe,bassIm);
                }
            }
        }
        private void transform(int centre,double[] window,double[] re,double[] im){
            for(int i=0;i<window.length;i++){
                int index=centre+i-window.length/2;
                float value=index>=0&&index<samples.length?processed[index-processedOffset]:0;
                if(previewEnvelope!=null&&value!=0)value*=(float)previewEnvelope.applyAsDouble(index/(double)rate);
                re[i]=value*window[i];
                im[i]=0;
            }
            Spectrum.fft(re,im);
        }
        private static void store(byte[] row,int from,int to,BandBounds bounds,double[] re,double[] im){
            double normalisation=re.length*(double)re.length/16;
            for(int band=from;band<to;band++){
                double power=0;
                int bin=bounds.centreBin[band];
                if(bin>=0){
                    double[] w=bounds.weights[band];
                    int prev=(bin-1)&(re.length-1);
                    double real=w[0]*re[prev]+w[1]*re[bin]+w[2]*re[bin+1]+w[3]*re[bin+2];
                    double imag=w[0]*im[prev]+w[1]*im[bin]+w[2]*im[bin+1]+w[3]*im[bin+2];
                    power=real*real+imag*imag;
                }else{
                    for(int k=bounds.first[band];k<=bounds.last[band];k++)
                        power=Math.max(power,re[k]*re[k]+im[k]*im[k]);
                }
                double db=10*Math.log10(Math.max(1e-16,power/normalisation));
                row[band]=(byte)Math.round(Math.max(0,Math.min(1,(db+80)/80))*255);
            }
        }
        private int peakCentre(int centre){
            int lo=Math.max(0,centre-hop/2),hi=Math.min(samples.length,centre+(hop+1)/2);
            double best=-1;
            int where=centre;
            // Score short windows, so a single outlier cannot outvote a useful attack.
            for(int start=lo;start<hi;start+=128){
                double power=0;
                int end=Math.min(hi,start+128),count=0;
                for(int i=start;i<end;i+=4){
                    double value=samples[i];
                    if(previewEnvelope!=null)value*=previewEnvelope.applyAsDouble(i/(double)rate);
                    power+=value*value;count++;
                }
                if(power/count>best){best=power/count;where=(start+end)/2;}
            }
            return where;
        }
    }

    public int level(double seconds, int band) {
        if(!covers(seconds))return 0;
        return levels[Math.min(levels.length - 1, (int)Math.round(seconds * rate / hop)-firstFrame)][band] & 255;
    }

    private static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) { double v = re[i]; re[i] = re[j]; re[j] = v; }
        }
        for (int len = 2, stage = 0; len <= n; len <<= 1, stage++) {
            double[] real = STAGE_REAL[stage], imaginary = STAGE_IMAGINARY[stage];
            for (int i = 0; i < n; i += len) {
                for (int j = 0; j < len / 2; j++) {
                    int a = i+j, b = a+len/2;
                    double wr = real[j], wi = imaginary[j];
                    double r = re[b]*wr-im[b]*wi, m = re[b]*wi+im[b]*wr;
                    re[b]=re[a]-r; im[b]=im[a]-m; re[a]+=r; im[a]+=m;
                }
            }
        }
    }
}
