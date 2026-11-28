package uk.co.palette.spectrogram;

import bitwig.obf.dwF;
import com.bitwig.graphics.*;
import java.awt.image.BufferedImage;
import java.util.*;

/** Clip decorations are composed by the parent after Bitwig presents the audio widget. */
final class RulerOverlay {
    private record Key(ZtI backend,int width,int height,int header,float rate,int range,int size){}
    private record LaneStart(long left,long bodyTop){}
    private static final Map<dwF,Map<LaneStart,FrequencyScale.Strip>> STRIPS=new WeakHashMap<>();
    private static final LinkedHashMap<Key,pQW> IMAGES=new LinkedHashMap<>(32,.75f,true);

    static void invalidate(dwF widget,ijY graphics){
        var strips=STRIPS.get(widget);
        if(strips==null)return;
        var dirty=graphics.ny_();
        strips.values().removeIf(s->s.intersects(dirty.MgQ(),dirty.BBg(),dirty.byf(),dirty.Bqk()));
        if(strips.isEmpty())STRIPS.remove(widget);
    }

    static void collect(dwF widget,long x,long y,int width,int height,int extra,int title,boolean[] headers,
                        TimelineMap view,Spectrum[] spectra,boolean[] expected){
        for(int i=0;i<width;){
            TimelineMap.Source source=view.sources[i];
            int end=i+1;
            while(end<width&&view.sources[end]==source)end++;
            var bounds=source==null?null:source.bounds();
            if(bounds!=null && bounds.left()<x+end && bounds.left()+FrequencyScale.STRIP_WIDTH>x+i){
                int first=(int)Math.max(i,bounds.left()-x);
                int last=(int)Math.min(end,bounds.left()+Math.min(bounds.width(),FrequencyScale.STRIP_WIDTH)-x);
                for(int col=first;col<last;col++){
                    if(!expected[col]||spectra[col]==null)continue;
                    int above=headers[col]?extra:0;
                    var strip=FrequencyScale.strip(bounds,y-above,height+above,title+above,spectra[col].rate,
                        SpectralCache.range(source),ViewOptions.labelSize(),ViewOptions.labelMode(source));
                    if(strip!=null)STRIPS.computeIfAbsent(widget,k->new LinkedHashMap<>())
                        .put(new LaneStart(bounds.left(),y),strip);
                    break;
                }
            }
            i=end;
        }
    }

    static void composite(ijY graphics,dwF child){
        var strips=STRIPS.get(child);
        if(strips==null)return;
        // Both child presentation paths leave the parent's clip and child-local transform active.
        var dirty=graphics.ny_();
        for(var strip:strips.values()){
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
