package uk.co.palette.spectrogram;

import java.awt.*;
import java.awt.image.BufferedImage;

final class FrequencyScale {
    enum Mode {AUTO, SHOW, HIDE}
    private static final FrequencyRange[] RANGES=FrequencyRange.values();
    private static final int[] HZ={20,25,40,50,63,80,100,125,160,200,250,315,500,800,1000,1500,2000,3000,4000,6000,8000,12000,16000,20000};

    static void draw(BufferedImage image,int x,int width,int height,int header,Spectrum spectrum,int rangeIndex){
        draw(image,x,width,height,header,spectrum.rate,rangeIndex,0);
    }

    static int fontSize(int height,int setting){
        return switch(setting){
            case 1->12;
            case 2->17;
            default->Math.max(11,Math.min(21,10+height/22));
        };
    }
    static void draw(BufferedImage image,int x,int width,int height,int header,float rate,int rangeIndex,int size){
        int labelSize=fontSize(height-header,size),half=(labelSize+4)/2;
        if(width<compactWidth(labelSize)||height-header<labelSize*2+4)return;
        boolean compact=width<labelSize*5;
        FrequencyRange range=RANGES[rangeIndex];
        Graphics2D g=image.createGraphics();
        try{
            g.clipRect(x,header,width,height-header);
            g.setFont(new Font(Font.SANS_SERIF,Font.BOLD,labelSize));
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            FontMetrics font=g.getFontMetrics();
            boolean[] marked=new boolean[height];
            int max=Math.max(1,Math.min(9,(height-header)/(labelSize+9))),drawn=0;
            // Select round, widely spaced numbers first. Fill spare space with finer ticks.
            for(int pass=0;pass<2&&drawn<max;pass++){
                for(int hz:HZ){
                    boolean primary=hz==50||hz==100||hz==200||hz==500||hz==1000||hz==2000||hz==4000||hz==8000||hz==16000;
                    if(primary!=(pass==0))continue;
                    if(hz>=rate*.5)continue;
                    double position=range.fraction(rate,hz);
                    if(!Double.isFinite(position))continue;
                    int y=(int)Math.round(height*(1-position));
                    if(y<header+half||y>height-half||marked[y])continue;
                    String label=hz>=1000?(hz%1000==0?Integer.toString(hz/1000):Double.toString(hz/1000.0))+"k":(compact?Integer.toString(hz):hz+" Hz");
                    if(font.stringWidth(label)+12>width)continue;
                    g.setColor(new Color(0,0,0,184));
                    g.fillRoundRect(x+1,y-half,font.stringWidth(label)+11,2*half,5,5);
                    g.setColor(new Color(255,255,255,225));
                    g.drawLine(x+2,y,x+5,y);
                    g.drawString(label,x+8,y+(font.getAscent()-font.getDescent())/2);
                    java.util.Arrays.fill(marked,Math.max(0,y-(labelSize+7)),Math.min(height,y+labelSize+8),true);
                    if(++drawn>=max)break;
                }
            }
        }finally{g.dispose();}
    }

    static final int STRIP_WIDTH=96;

    private static int compactWidth(int labelSize){return labelSize*2+12;}

    /** All positions here are widget coordinates, independent of the graphics damage rectangle. */
    record Strip(long left,long top,int width,int height,int header,float rate,int range,int size) {
        boolean intersects(long x,long y,long right,long bottom){
            return left<right && left+width>x && top<bottom && top+height>y;
        }
    }

    /** One decoration per clip and displayed channel, independent of screen position. */
    static final class Rulers {
        private record Lane(Object clip,int channel) {}
        private final java.util.Map<Lane,Strip> strips=new java.util.LinkedHashMap<>();

        void observe(Object clip,int channel,TimelineMap.Bounds bounds,Mode mode){
            var lane=new Lane(clip,channel);
            Strip previous=strips.get(lane);
            if(previous!=null&&(mode==Mode.HIDE||bounds==null||previous.left()!=bounds.left()
                ||previous.width()!=Math.min(bounds.width(),STRIP_WIDTH)))strips.remove(lane);
        }

        void put(Object clip,int channel,Strip strip){
            strips.put(new Lane(clip,channel),strip);
        }

        void invalidate(long x,long y,long right,long bottom){
            strips.values().removeIf(strip->strip.intersects(x,y,right,bottom));
        }

        java.util.Collection<Strip> strips(){return strips.values();}
    }

    static Strip strip(TimelineMap.Bounds clip,long top,int height,int header,float rate,int range,int size,Mode mode){
        if(clip==null||mode==Mode.HIDE||height<=header||rate<=0)return null;
        if(mode==Mode.AUTO&&height-header<48)return null;
        int width=Math.min(clip.width(),STRIP_WIDTH);
        if(width<compactWidth(fontSize(height-header,size)))return null;
        return new Strip(clip.left(),top,width,height,header,rate,range,size);
    }
}
