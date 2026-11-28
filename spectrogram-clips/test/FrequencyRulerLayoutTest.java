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
            if(ruler==null)return;
            var bounds=new TimelineMap.Bounds(ruler.left(),ruler.width());
            var gutter=FrequencyScale.gutter(bounds,viewport+left,viewport+right);
            if(gutter==null)return;
            var overlay=new BufferedImage(ruler.width(),HEIGHT,BufferedImage.TYPE_INT_ARGB);
            FrequencyScale.draw(overlay,0,overlay.getWidth(),HEIGHT,ruler.header(),ruler.rate(),ruler.range(),ruler.size());
            int from=(int)(gutter.left()-ruler.left());
            int to=(int)(gutter.right()-ruler.left());
            g.drawImage(overlay,(int)(gutter.left()-viewport),0,(int)(gutter.right()-viewport),HEIGHT,
                from,0,to,HEIGHT,null);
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
        var arrangementClip=new TimelineMap.Bounds(ORIGIN,4000);
        check(FrequencyScale.gutter(arrangementClip,ORIGIN+150,ORIGIN+600)==null,
            "Visible loop or source event created a gutter after the clip start scrolled past");
        for(int x=0;x<640;x+=13){
            var gutter=FrequencyScale.gutter(arrangementClip,ORIGIN+x,ORIGIN+x+13);
            if(x>=FrequencyScale.STRIP_WIDTH){
                check(gutter==null,"A dirty tile created an interior ruler");
            }else{
                check(gutter!=null&&gutter.left()==ORIGIN+x
                    &&gutter.right()==ORIGIN+Math.min(x+13,FrequencyScale.STRIP_WIDTH),
                    "Ruler was not cropped to this repaint tile");
            }
        }
        var split=new TimelineMap.Bounds(ORIGIN+400,110);
        check(FrequencyScale.gutter(split,ORIGIN+380,ORIGIN+480).left()==split.left(),
            "A real split clip lost its own left edge");
        check(FrequencyScale.gutter(new TimelineMap.Bounds(0,85),32,100).right()==85,
            "Launcher ruler overran the slot");
        // Detail view projects the native event header in local time, which
        // can differ from the same clip's Arranger position.
        var detail=TimelineMap.Bounds.projected(ORIGIN+25.2,ORIGIN+275.2,new TimelineMap.Projection(ORIGIN,ORIGIN+64));
        check(detail!=null&&detail.left()==ORIGIN+25&&detail.width()==250,"Lost the native Detail Editor edge");
        check(FrequencyScale.gutter(detail,ORIGIN+150,ORIGIN+300)==null,"Detail Editor gutter followed the viewport");
        double firstPosition=TimelineMap.audioEventOrigin(4,0,1,-.25);
        double repaintPosition=TimelineMap.audioEventOrigin(9,5,1,-.25);
        check(firstPosition==5.25&&firstPosition==repaintPosition,
            "Clipping the Detail Editor repaint changed the event anchor");
        System.out.println("PASS: clip-edge gutter, scrolled-off start, tiled damage, zoom cleanup, clean audio bitmap and overrides");
    }
}
