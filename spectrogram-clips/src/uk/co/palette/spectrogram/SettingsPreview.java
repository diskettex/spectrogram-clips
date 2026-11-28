package uk.co.palette.spectrogram;

import bitwig.obf.SZB;
import com.bitwig.graphics.Hvv;
import com.bitwig.graphics.ZtI;
import com.bitwig.graphics.ijY;
import com.bitwig.graphics.pQW;
import java.awt.Color;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.concurrent.*;

/** A native Preferences widget. Example synthesis and analysis use a separate low priority worker. */
final class SettingsPreview extends bitwig.obf.dXL {
    private static final Set<SettingsPreview> WIDGETS=Collections.newSetFromMap(new WeakHashMap<>());
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor(r->{
        Thread thread=new Thread(r,"Spectrogram settings preview");
        thread.setDaemon(true);thread.setPriority(Thread.MIN_PRIORITY);return thread;
    });
    private record ExampleKey(ClipType type,Spectrum.Resolution resolution) {}
    // Only the single preview worker accesses this cache.
    private static final Map<ExampleKey,Spectrum> EXAMPLES=new LinkedHashMap<>(8,.75f,true);
    private static final Map<Settings,BufferedImage> IMAGES=new LinkedHashMap<>(16,.75f,true);
    private static final Map<ClipType,BufferedImage> LAST=new EnumMap<>(ClipType.class);
    private final ClipType type;
    private int width=WIDTH;
    private static final int WIDTH=360, HEIGHT=164, LABEL=18, MIN_WIDTH=128, RATE=48000;
    private static final double LENGTH=1.8;
    private record Settings(ClipType type,Spectrum.Resolution resolution,HeatPalette.Style style,int range,boolean scale,int width) {}
    private volatile BufferedImage pixels;
    private Future<?> job;
    private Settings requested;
    private BufferedImage uploaded;
    private ZtI backend;
    private pQW bitmap;
    private long generation;
    private volatile boolean failed;

    SettingsPreview(ClipType type){
        this.type=type;
        pixels=LAST.get(type);
        MgQ(com.bitwig.base.geom.mLC.Gef);
        H_();
        WIDGETS.add(this);
    }
    static void refresh(){for(SettingsPreview widget:List.copyOf(WIDGETS))widget.OCx();}
    @Override public com.bitwig.base.geom.ijY iH_(){return new com.bitwig.base.geom.ijY(MIN_WIDTH,HEIGHT);}
    @Override public com.bitwig.base.geom.ijY mL_(){return new com.bitwig.base.geom.ijY(WIDTH,HEIGHT);}
    @Override public com.bitwig.base.geom.ijY iI_(){return new com.bitwig.base.geom.ijY(WIDTH,HEIGHT);}

    @Override public com.bitwig.base.geom.ijY nj_(){return new com.bitwig.base.geom.ijY(WIDTH,HEIGHT);}

    @Override public void beI(ijY g){
        try{
            long available=mFV();
            // Popup layout can briefly report zero or a narrower measurement.
            // Keep the last real-sized image during that layout pass.
            if(available>=MIN_WIDTH)width=(int)Math.min(WIDTH,available)/8*8;
            HeatPalette.Style global=ViewOptions.style();
            Settings next=new Settings(type,ViewOptions.resolution(type),
                new HeatPalette.Style(ViewOptions.palette(type),global.darkness(),global.sensitivity()),
                ViewOptions.range(type),ViewOptions.frequencyLabels(),width);
            if(!next.equals(requested))update(next);
            BufferedImage ready=pixels;
            if(ready==null){
                g.beI(4.,16.,failed?"Preview unavailable":"Preparing example…",new SZB(.8,.8,.8,1.));
                return;
            }
            if(backend!=g.beI()||uploaded!=ready){
                ZtI nextBackend=g.beI();
                pQW nextBitmap=nextBackend.beI(ready,false);
                if(nextBitmap!=null){
                    if(bitmap!=null)bitmap.iy_();
                    bitmap=nextBitmap;backend=nextBackend;uploaded=ready;
                }
            }
            if(bitmap!=null)g.beI(bitmap,0.,0.,Hvv.MgQ);
        }catch(RuntimeException|LinkageError ex){
            if(!failed){failed=true;SpectrogramHooks.log("Settings preview unavailable: "+ex);}
        }
    }

    private void update(Settings next){
        requested=next;
        if(job!=null)job.cancel(true);
        long id=++generation;
        BufferedImage cached=IMAGES.get(next);
        if(cached!=null){pixels=cached;failed=false;return;}
        job=WORKER.submit(()->{
            try{
                BufferedImage image=render(next);
                bitwig.obf.drf.EO().asyncExec(()->{
                    IMAGES.put(next,image);
                    while(IMAGES.size()>18)IMAGES.remove(IMAGES.keySet().iterator().next());
                    if(generation==id){LAST.put(type,image);pixels=image;failed=false;OCx();}
                });
            }catch(CancellationException ignored){}
            catch(RuntimeException ex){
                SpectrogramHooks.log("Settings preview failed: "+ex);
                bitwig.obf.drf.EO().asyncExec(()->{if(generation==id){failed=true;OCx();}});
            }
        });
    }

    private static BufferedImage render(Settings settings){
        var key=new ExampleKey(settings.type,settings.resolution);
        Spectrum spectrum=EXAMPLES.computeIfAbsent(key,k->new Spectrum.Pcm(RATE,example(k.type),null)
            .spectrum(0,k.resolution,false,null).displayOnly());
        while(EXAMPLES.size()>6)EXAMPLES.remove(EXAMPLES.keySet().iterator().next());
        int height=HEIGHT-LABEL,width=settings.width;
        double[] times=new double[width],spans=new double[width];
        Spectrum[] spectra=new Spectrum[width];
        int[] tints=new int[width],ranges=new int[width];
        Arrays.fill(spans,LENGTH/width);
        Arrays.fill(spectra,spectrum);
        Arrays.fill(tints,0x44cbb4);
        Arrays.fill(ranges,settings.range);
        for(int x=0;x<width;x++)times[x]=(x+.5)*LENGTH/width;
        BufferedImage graph=SpectralRaster.render(width,height,null,times,spectra,0,null,
            settings.style,tints,null,null,spans,ranges);
        if(settings.scale)FrequencyScale.draw(graph,0,width,height,0,spectrum,settings.range);
        var image=new BufferedImage(width,HEIGHT,BufferedImage.TYPE_INT_ARGB);
        var g=image.createGraphics();
        try{
            g.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,11));
            g.setColor(new Color(235,235,235));
            g.drawString("Example",3,12);
            g.drawImage(graph,0,LABEL,null);
        }finally{g.dispose();}
        return image;
    }

    private static float[] example(ClipType type){
        float[] samples=new float[(int)(RATE*LENGTH)];
        Random noise=new Random(4261);
        double[] chord={45,52,62,110,165,221,440,659,880,1322,2201};
        for(int i=0;i<samples.length;i++){
            double t=i/(double)RATE,raw=noise.nextDouble()*2-1;
            switch(type){
                case TRANSIENT -> {
                    double a=t-.12;
                    if(a>=0)samples[i]=(float)(.7*Math.exp(-7*a)*Math.sin(2*Math.PI*(53*a+4*(1-Math.exp(-32*a))))
                        +.28*Math.exp(-32*a)*raw);
                }
                case RHYTHMIC -> {
                    double phase=(t+.025)%.225;
                    int beat=(int)((t+.025)/.225);
                    if(beat%4==0)samples[i]=(float)(.62*Math.exp(-18*phase)*Math.sin(2*Math.PI*52*phase)+.15*Math.exp(-70*phase)*raw);
                    else samples[i]=(float)((beat%4==2?.59:.27)*Math.exp(-(beat%4==2?35:90)*phase)*raw);
                }
                default -> {
                    double v=0;
                    for(double hz:chord)v+=Math.sin(2*Math.PI*hz*t)/Math.sqrt(hz/50);
                    samples[i]=(float)(.13*v*Math.min(1,t*4)*Math.min(1,(LENGTH-t)*5)*(.75+.25*Math.cos(t*5)));
                }
            }
        }
        return samples;
    }
}
