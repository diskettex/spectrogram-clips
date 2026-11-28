package uk.co.palette.spectrogram;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
/** Pure raster generation: transparency preserves gaps and native waveform overrides. */
final class SpectralRaster {
    private static final FrequencyRange[] RANGES=FrequencyRange.values();
    static BufferedImage render(int width,int height,int quality,boolean[] shown,double[] times,Spectrum[] spectra){
        return render(width,height,quality,shown,times,spectra,0,null);
    }
    static BufferedImage render(int width,int height,int quality,boolean[] shown,double[] times,Spectrum[] spectra,int extra,boolean[] headers){
        return render(width,height,quality,shown,times,spectra,extra,headers,HeatPalette.DEFAULT_STYLE);
    }
    static BufferedImage render(int width,int height,int quality,boolean[] shown,double[] times,Spectrum[] spectra,int extra,boolean[] headers,HeatPalette.Style style){
        return render(width,height,shown,times,spectra,extra,headers,style,null,null);
    }
    static BufferedImage render(int width,int height,boolean[] shown,double[] times,Spectrum[] spectra,int extra,
                                boolean[] headers,HeatPalette.Style style,int[] tints,boolean[] expected){
        return render(width,height,shown,times,spectra,extra,headers,style,tints,expected,null);
    }
    static BufferedImage render(int width,int height,boolean[] shown,double[] times,Spectrum[] spectra,int extra,
                                boolean[] headers,HeatPalette.Style style,int[] tints,boolean[] expected,int[] choices){
        return render(width,height,shown,times,spectra,extra,headers,style,tints,expected,choices,null,null);
    }
    static BufferedImage render(int width,int height,boolean[] shown,double[] times,Spectrum[] spectra,int extra,
                                boolean[] headers,HeatPalette.Style style,int[] tints,boolean[] expected,int[] choices,
                                double[] spans,int[] ranges){
        return render(width,height,shown,times,spectra,extra,headers,style,tints,expected,choices,spans,ranges,false);
    }
    static BufferedImage render(int width,int height,boolean[] shown,double[] times,Spectrum[] spectra,int extra,
                                boolean[] headers,HeatPalette.Style style,int[] tints,boolean[] expected,int[] choices,
                                double[] spans,int[] ranges,boolean interactive){
        record PaletteKey(int index,int tint){}
        java.util.Map<PaletteKey,int[]> palettes=new java.util.HashMap<>();
        BufferedImage image=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
        int[] pixels=((DataBufferInt)image.getRaster().getDataBuffer()).getData();
        byte[][] scratch=new byte[5][];
        record BandKey(int bands,float rate,int range){}
        java.util.Map<BandKey,int[]> bounds=new java.util.HashMap<>();
        for(int col=0;col<width;col++){
            if((shown!=null&&!shown[col]) || (spectra[col]==null&&(expected==null||!expected[col])))continue;
            Spectrum spectrum=spectra[col];
            int index=choices==null?style.palette():choices[col];
            int tint=tints==null||index!=HeatPalette.TRACK?-1:tints[col];
            int[] palette=palettes.computeIfAbsent(new PaletteKey(index,tint),key->{
                int[] table=new int[256];
                HeatPalette.Style selected=new HeatPalette.Style(key.index,style.darkness(),style.sensitivity());
                for(int i=0;i<table.length;i++)table[i]=0xff000000|HeatPalette.rgb(i,selected,key.tint);
                return table;
            });
            double time=times[col];
            byte[] first=null,last=null;
            double blend=0;
            int lowBand=0,bandCount=0;
            if(spectrum!=null&&spectrum.covers(time)){
                int range=ranges==null?0:ranges[col];
                int[] visible=bounds.computeIfAbsent(new BandKey(spectrum.bands,spectrum.rate,range),
                    key->new int[]{RANGES[range].firstBand(spectrum),RANGES[range].lastBand(spectrum)});
                lowBand=visible[0];
                bandCount=visible[1]-lowBand;
                double frame=time*spectrum.rate/spectrum.hop-spectrum.firstFrame;
                double footprint=spans==null?0:spans[col]*spectrum.rate/spectrum.hop;
                if(interactive){
                    int nearest=Math.min(spectrum.levels.length-1,(int)Math.round(frame));
                    first=last=spectrum.levels[nearest];
                }else if(footprint>1.5){
                    int freq=spectrum.resolution.frequency();
                    if(scratch[freq]==null)scratch[freq]=new byte[spectrum.bands];
                    first=last=scratch[freq];
                    spectrum.peaks().between((int)Math.ceil(frame-footprint*.5),
                        (int)Math.floor(frame+footprint*.5)+1,first);
                }else{
                    int left=Math.min(spectrum.levels.length-1,(int)frame);
                    first=spectrum.levels[left];
                    last=spectrum.levels[Math.min(spectrum.levels.length-1,left+1)];
                    blend=frame-left;
                }
            }
            boolean title=extra>0&&headers[col];
            int top=title?0:extra,bodyHeight=height-top;
            int stride=interactive?Math.max(1,(bodyHeight+95)/96):1;
            for(int py=top;py<height;py+=stride){
                int level=0;
                if(first!=null){
                    int row=height-1-py;
                    double band=(row+.5)*bandCount/bodyHeight-.5;
                    if(interactive){
                        int nearest=Math.max(0,Math.min(bandCount-1,(int)Math.round(band)));
                        level=first[lowBand+nearest]&255;
                    }else if(bodyHeight>=bandCount){
                        band=Math.max(0,Math.min(bandCount-1,band));
                        int lo=(int)band,hi=Math.min(bandCount-1,lo+1);
                        double a=blend(first,last,lowBand+lo,blend),b=blend(first,last,lowBand+hi,blend);
                        level=(int)Math.round(a+(b-a)*(band-lo));
                    }else{
                        int lo=row*bandCount/bodyHeight,hi=(row+1)*bandCount/bodyHeight;
                        for(int i=lo;i<hi;i++)level=Math.max(level,(int)Math.round(blend(first,last,lowBand+i,blend)));
                    }
                }
                int colour=palette[level];
                for(int y=py;y<Math.min(height,py+stride);y++)
                    pixels[y*width+col]=(title&&y<extra)?(colour&0xffffff)|0xb0000000:colour;
            }
        }
        return image;
    }
    private static double blend(byte[] a,byte[] b,int band,double amount){
        int low=a[band]&255,high=b[band]&255;
        return low+(high-low)*amount;
    }
}

