package uk.co.palette.spectrogram;

import com.bitwig.graphics.*;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;

/** Draw the ruler in the same native paint pass and coordinate system as the audio. */
final class RulerOverlay {
    private record Key(ZtI backend,int width,int height,int header,float rate,int range,int size,int from,int length){}
    private static final LinkedHashMap<Key,pQW> IMAGES=new LinkedHashMap<>(32,.75f,true);

    static TimelineMap.Projection projection(bitwig.obf.dwF widget){
        if(widget instanceof com.bitwig.flt.widget.core.timeline.c2C timeline)
            return new TimelineMap.Projection(timeline.r_(0),timeline.r_(1));
        return null;
    }

    static void draw(ijY graphics,bitwig.obf.dwF widget,long x,long y,int width,int height,int extra,int title,
                     boolean[] headers,TimelineMap view,Spectrum[] spectra,boolean[] expected){
        var dirty=graphics.ny_();
        var projection=projection(widget);
        for(int i=0;i<width;){
            var source=view.sources[i];
            int end=i+1;
            while(end<width&&view.sources[end]==source)end++;
            if(source!=null&&source.event()!=null&&source.bounds()!=null
                &&(source.bounds().projection()==null||source.bounds().projection().equals(projection))
                &&ViewOptions.spectrum(source.event())){
                var bounds=source.bounds();
                var gutter=FrequencyScale.gutter(bounds,Math.max(x+i,dirty.MgQ()),Math.min(x+end,dirty.byf()));
                var mode=ViewOptions.labelMode(source);
                if(gutter!=null&&mode!=FrequencyScale.Mode.HIDE){
                    for(int col=(int)(gutter.left()-x);col<gutter.right()-x;col++){
                        if(!expected[col]||spectra[col]==null)continue;
                        int above=headers[col]?extra:0;
                        var strip=FrequencyScale.strip(bounds,y-above,height+above,title+above,spectra[col].rate,
                            SpectralCache.range(source),ViewOptions.labelSize(),mode);
                        if(strip!=null)drawStrip(graphics,strip,gutter);
                        break;
                    }
                }
            }
            i=end;
        }
    }

    private static void drawStrip(ijY graphics,FrequencyScale.Strip strip,FrequencyScale.Gutter gutter){
        int start=(int)(gutter.left()-strip.left());
        int length=(int)(gutter.right()-gutter.left());
        var key=new Key(graphics.beI(),strip.width(),strip.height(),strip.header(),strip.rate(),strip.range(),strip.size(),start,length);
        var image=IMAGES.get(key);
        if(image==null){
            var bitmap=new BufferedImage(key.width,key.height,BufferedImage.TYPE_INT_ARGB);
            FrequencyScale.draw(bitmap,0,key.width,key.height,key.header,key.rate,key.range,key.size);
            if(key.length!=key.width){
                var cropped=new BufferedImage(key.length,key.height,BufferedImage.TYPE_INT_ARGB);
                var pixels=bitmap.getRGB(key.from,0,key.length,key.height,null,0,key.length);
                cropped.setRGB(0,0,key.length,key.height,pixels,0,key.length);
                bitmap=cropped;
            }
            image=key.backend.beI(bitmap,false);
            if(image==null)return;
            IMAGES.put(key,image);
            if(IMAGES.size()>32)IMAGES.pollFirstEntry().getValue().iy_();
        }
        graphics.beI(image,(double)gutter.left(),(double)strip.top(),Hvv.MgQ);
    }
}
