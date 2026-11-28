package uk.co.palette.spectrogram;

import bitwig.obf.dwF;
import com.bitwig.graphics.*;
import java.awt.image.BufferedImage;
import java.util.*;

/** Clip decorations are composed by the parent after Bitwig presents the audio widget. */
final class RulerOverlay {
    private record Key(ZtI backend,int width,int height,int header,float rate,int range,int size){}
    private record Geometry(long width,long height,TimelineMap.Projection projection) {}
    private record Layout(Geometry geometry,FrequencyScale.Rulers rulers) {}
    private static final Map<dwF,Layout> LAYOUTS=new WeakHashMap<>();
    private static final LinkedHashMap<Key,pQW> IMAGES=new LinkedHashMap<>(32,.75f,true);

    static TimelineMap.Projection projection(dwF widget){
        if(widget instanceof com.bitwig.flt.widget.core.timeline.c2C timeline)
            return new TimelineMap.Projection(timeline.r_(0),timeline.r_(1));
        return null;
    }

    private static Geometry geometry(dwF widget){
        return new Geometry(widget.rtK(),widget.cBV(),projection(widget));
    }

    static void invalidate(dwF widget,ijY graphics){
        var layout=LAYOUTS.get(widget);
        if(layout==null)return;
        if(!layout.geometry.equals(geometry(widget))){
            LAYOUTS.remove(widget);
            return;
        }
        var dirty=graphics.ny_();
        layout.rulers.invalidate(dirty.MgQ(),dirty.BBg(),dirty.byf(),dirty.Bqk());
    }

    static void collect(dwF widget,long x,long y,int width,int height,int extra,int title,boolean[] headers,
                        TimelineMap view,Spectrum[] spectra,boolean[] expected){
        Geometry geometry=geometry(widget);
        Layout layout=LAYOUTS.get(widget);
        if(layout==null||!layout.geometry.equals(geometry)){
            layout=new Layout(geometry,new FrequencyScale.Rulers());
            LAYOUTS.put(widget,layout);
        }
        var rulers=layout.rulers;
        for(int i=0;i<width;){
            TimelineMap.Source source=view.sources[i];
            int end=i+1;
            while(end<width&&view.sources[end]==source)end++;
            if(source!=null&&source.event()!=null){
                var bounds=source.bounds();
                // A reused native waveform buffer may still describe the old viewport.
                if(bounds!=null&&(bounds.projection()==null||bounds.projection().equals(geometry.projection))){
                    FrequencyScale.Mode mode=ViewOptions.spectrum(source.event())
                        ?ViewOptions.labelMode(source):FrequencyScale.Mode.HIDE;
                    rulers.observe(source.event(),source.channel(),bounds,mode);
                    if(mode!=FrequencyScale.Mode.HIDE&&bounds.left()<x+end&&bounds.left()+FrequencyScale.STRIP_WIDTH>x+i){
                        int first=(int)Math.max(i,bounds.left()-x);
                        int last=(int)Math.min(end,bounds.left()+Math.min(bounds.width(),FrequencyScale.STRIP_WIDTH)-x);
                        for(int col=first;col<last;col++){
                            if(!expected[col]||spectra[col]==null)continue;
                            int above=headers[col]?extra:0;
                            var strip=FrequencyScale.strip(bounds,y-above,height+above,title+above,spectra[col].rate,
                                SpectralCache.range(source),ViewOptions.labelSize(),mode);
                            if(strip!=null)rulers.put(source.event(),source.channel(),strip);
                            break;
                        }
                    }
                }
            }
            i=end;
        }
    }

    static void composite(ijY graphics,dwF child){
        var layout=LAYOUTS.get(child);
        if(layout==null)return;
        if(!layout.geometry.equals(geometry(child))){
            LAYOUTS.remove(child);
            return;
        }
        // Both child presentation paths leave the parent's clip and child-local transform active.
        var dirty=graphics.ny_();
        for(var strip:layout.rulers.strips()){
            if(!strip.intersects(dirty.MgQ(),dirty.BBg(),dirty.byf(),dirty.Bqk()))continue;
            var key=new Key(graphics.beI(),strip.width(),strip.height(),strip.header(),strip.rate(),strip.range(),strip.size());
            var image=IMAGES.get(key);
            if(image==null){
                var bitmap=new BufferedImage(key.width,key.height,BufferedImage.TYPE_INT_ARGB);
                FrequencyScale.draw(bitmap,0,key.width,key.height,key.header,key.rate,key.range,key.size);
                image=key.backend.beI(bitmap,false);
                IMAGES.put(key,image);
                if(IMAGES.size()>32)IMAGES.pollFirstEntry().getValue().iy_();
            }
            graphics.beI(image,(double)strip.left(),(double)strip.top(),Hvv.MgQ);
        }
    }
}
