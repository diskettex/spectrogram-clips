package uk.co.palette.spectrogram;

import java.awt.image.BufferedImage;
import java.util.Arrays;

public final class FrequencyRulerLayoutTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static final int WIDTH=640,HEIGHT=300;
    private static final long ORIGIN=1_000_000;
    private static FrequencyScale.Strip strip(long left,int width){
        return FrequencyScale.strip(new TimelineMap.Bounds(left,width),0,HEIGHT,18,48000,0,1,FrequencyScale.Mode.AUTO);
    }

    // Present the reusable audio bitmap, then the same clipped decoration used by the native compositor.
    private static void present(BufferedImage screen,BufferedImage audio,FrequencyScale.Strip ruler,long viewport,int left,int right){
        var g=screen.createGraphics();
        try{
            g.clipRect(left,0,right-left,HEIGHT);
            g.drawImage(audio,0,0,null);
            if(ruler==null||!ruler.intersects(viewport+left,0,viewport+right,HEIGHT))return;
            var overlay=new BufferedImage(ruler.width(),HEIGHT,BufferedImage.TYPE_INT_ARGB);
            FrequencyScale.draw(overlay,0,overlay.getWidth(),HEIGHT,ruler.header(),ruler.rate(),ruler.range(),ruler.size());
            g.drawImage(overlay,(int)(ruler.left()-viewport),0,null);
        }finally{g.dispose();}
    }
    private static int[] pixels(BufferedImage bitmap){
        return bitmap.getRGB(0,0,bitmap.getWidth(),bitmap.getHeight(),null,0,bitmap.getWidth());
    }
    public static void main(String[] args){
        var audio=new BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_INT_RGB);
        var screen=new BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_INT_RGB);
        var full=new BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_INT_RGB);
        var initial=pixels(audio);
        var clip=strip(ORIGIN,4000);
        check(clip!=null&&clip.left()==ORIGIN,"Lost actual clip start");
        for(int shift:new int[]{-80,0,17,120,310,83,-47,0}){
            long viewport=ORIGIN+shift;
            present(full,audio,clip,viewport,0,WIDTH);
            for(int x=WIDTH;x>0;x-=13)present(screen,audio,clip,viewport,Math.max(0,x-13),x);
            check(Arrays.equals(pixels(full),pixels(screen)),"Repaint strips disagreed after pan "+shift);
            boolean visible=false;
            for(int x=0;x<WIDTH;x++)for(int y=0;y<HEIGHT;y++){
                if(screen.getRGB(x,y)==audio.getRGB(x,y))continue;
                visible=true;
                check(x+viewport>=ORIGIN&&x+viewport<ORIGIN+clip.width(),"A label escaped the true clip gutter");
            }
            if(shift==0)check(visible,"No labels at the clip start");
            if(shift>=clip.width())check(!visible,"Offscreen start jumped to the viewport");
        }
        // A zoom moves the projected clip start. Repainting the old and new locations must remove the old ruler.
        var zoomed=strip(ORIGIN+250,2400);
        present(screen,audio,zoomed,ORIGIN,0,96);
        present(screen,audio,zoomed,ORIGIN,250,346);
        present(full,audio,zoomed,ORIGIN,0,WIDTH);
        check(Arrays.equals(pixels(full),pixels(screen)),"Old ruler survived a zoom");
        check(Arrays.equals(initial,pixels(audio)),"Hz labels entered reusable audio pixels");
        check(FrequencyScale.strip(null,0,HEIGHT,0,48000,0,1,FrequencyScale.Mode.SHOW)==null,"Missing bounds invented an anchor");
        var narrow=new TimelineMap.Bounds(300,100);
        check(strip(300,100)!=null && strip(300,100).left()==300,"Split clip lost its automatic left ruler");
        var compact=strip(300,48);
        check(compact!=null && compact.width()==48,"Narrow split clip should have a compact ruler");
        var labels=new BufferedImage(compact.width(),HEIGHT,BufferedImage.TYPE_INT_ARGB);
        FrequencyScale.draw(labels,0,compact.width(),HEIGHT,18,48000,0,1);
        check(Arrays.stream(pixels(labels)).anyMatch(pixel->pixel!=0),"Compact ruler drew no labels");
        check(strip(300,20)==null,"Tiny slice has no room for readable labels");
        check(FrequencyScale.strip(narrow,0,HEIGHT,0,48000,0,1,FrequencyScale.Mode.SHOW)!=null,"Explicit show failed");
        check(FrequencyScale.strip(narrow,0,HEIGHT,0,48000,0,1,FrequencyScale.Mode.HIDE)==null,"Explicit hide failed");
        check(FrequencyScale.strip(new TimelineMap.Bounds(0,800),0,32,0,48000,0,0,FrequencyScale.Mode.AUTO)==null,"Thin overview gained labels");
        // A move can repaint only the new region. The old strip must disappear from the
        // compositor's layout even when that region did not intersect the previous ruler.
        var rulers=new FrequencyScale.Rulers();
        var originalClip=new Object();
        var splitClip=new Object();
        rulers.put(originalClip,0,clip);
        rulers.invalidate(ORIGIN+250,0,ORIGIN+346,HEIGHT);
        rulers.observe(originalClip,0,new TimelineMap.Bounds(zoomed.left(),2400),FrequencyScale.Mode.AUTO);
        check(rulers.strips().isEmpty(),"Partial redraw left an old ruler at the previous clip position");
        rulers.put(originalClip,0,zoomed);
        rulers.put(originalClip,0,zoomed);
        check(rulers.strips().size()==1,"Repeated source paint added a second ruler for one lane");
        rulers.put(originalClip,1,zoomed);
        rulers.put(splitClip,0,strip(ORIGIN+390,110));
        check(rulers.strips().size()==3,"Stereo lane or neighbouring split clip lost its own ruler");
        rulers.observe(originalClip,0,null,FrequencyScale.Mode.HIDE);
        rulers.observe(originalClip,1,null,FrequencyScale.Mode.HIDE);
        check(rulers.strips().size()==1&&rulers.strips().iterator().next().left()==ORIGIN+390,
            "Hiding one clip affected another clip or left old channel labels");
        System.out.println("PASS: clip-edge gutter, scrolled-off start, tiled damage, zoom cleanup, clean audio bitmap and overrides");
    }
}
