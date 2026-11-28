package uk.co.palette.spectrogram;

import bitwig.obf.bsy; // Timeline waveform renderer, macOS 6.1.7.
import bitwig.obf.bsB; // Channel group for one audio source.
import bitwig.obf.bsA; // One channel waveform buffer.
import com.bitwig.flt.document.core.iface.blr; // Source-audio resource.
import bitwig.obf.eGp; // Source-time offset for each displayed sample step.
import bitwig.obf.btq; // Shared waveform painter.
import bitwig.obf.SZB; // Drawing colour.
import com.bitwig.samplefile.Mlq; // Audio source file reference.
import com.bitwig.graphics.ijY; // Bitwig graphics context.
import bml.api.*;
import java.io.File;
import java.util.*;

/** Display-only spectrogram renderer. Spectral mode never draws a pending waveform. */
public final class SpectrogramHooks {
    private static final SZB WHITE=new SZB(1.,1.,1.,1.);
    private static boolean mouseHeld;
    private static boolean dragPoll;
    private static boolean interactionHeld;
    static void syncInteraction(){
        if(mouseHeld&&interactionHeld)return;
        boolean active=false;
        for(Object window:bitwig.obf.drf.EO().JVj())if(((bitwig.obf.dou)window).wGt()!=null){active=true;break;}
        boolean next=mouseHeld||active;
        if(interactionHeld!=next){interactionHeld=next;SpectralCache.hold(next);}
        if(active&&!dragPoll){
            dragPoll=true;
            bitwig.obf.drf.EO().beI(()->bitwig.obf.drf.EO().asyncExec(()->{
                dragPoll=false;syncInteraction();if(!dragPoll)refresh();
            }),30L);
        }
    }

    @Hook(target=bitwig.obf.drf.class,method="Gef(Leqg;)V",at=At.ENTRY,id="observe-mouse-buttons")
    public static void input(@Arg(0) bitwig.obf.eqg event){
        if(!(event instanceof bitwig.obf.eql input))return;
        boolean down=input.ymo().beI();
        if(event instanceof bitwig.obf.eqz)down=true;
        if(event instanceof bitwig.obf.eqA)down=false;
        if(down==mouseHeld)return;
        mouseHeld=down;syncInteraction();
        log("Mouse held="+down+" analysis="+Arrays.toString(SpectralCache.counts()));
        if(!down)analysisReady();
    }
    @Hook(target=bitwig.obf.brS.class,method="beI(DDLSia;LFav;)V",at=At.REPLACE_CALL,
        callOwner=bitwig.obf.brN.class,call="beI(LSia;LoxD;LdwF;ZZZZZZ)LSZB;",occurrence=1,id="white-fade-curve-a")
    public static SZB curveA(bitwig.obf.Sia item,bitwig.obf.oxD colour,bitwig.obf.dwF widget,
        boolean a,boolean b,boolean c,boolean d,boolean e,boolean f){
        return ViewOptions.spectrum(item)?WHITE:bitwig.obf.brN.beI(item,colour,widget,a,b,c,d,e,f);
    }
    @Hook(target=bitwig.obf.brS.class,method="beI(DDLSia;LFav;)V",at=At.REPLACE_CALL,
        callOwner=bitwig.obf.brN.class,call="beI(LSia;LoxD;LdwF;ZZZZZZ)LSZB;",occurrence=2,id="white-fade-curve-b")
    public static SZB curveB(bitwig.obf.Sia item,bitwig.obf.oxD colour,bitwig.obf.dwF widget,
        boolean a,boolean b,boolean c,boolean d,boolean e,boolean f){return curveA(item,colour,widget,a,b,c,d,e,f);}
    @Hook(target=bitwig.obf.brr.class,method="beI(Lcom/bitwig/graphics/ijY;DDDDLSZB;ZZLMiQ;)V",at=At.REPLACE_CALL,
        callOwner=bitwig.obf.brN.class,call="beI(LSia;LBVS;LdwF;ZZZZZZ)LSZB;",occurrence=1,id="white-fade-handle")
    public static SZB handle(bitwig.obf.Sia item,bitwig.obf.BVS colour,bitwig.obf.dwF widget,
        boolean a,boolean b,boolean c,boolean d,boolean e,boolean f){
        return ViewOptions.spectrum(item)?WHITE:bitwig.obf.brN.beI(item,colour,widget,a,b,c,d,e,f);
    }
    @Hook(target=bitwig.obf.bsD.class,method="beI(Lcom/bitwig/graphics/ijY;Lgum;Ljava/lang/String;JZZZLcom/bitwig/base/geom/DoubleRectangle;FLSZB;D)V",at=At.ENTRY,id="capture-title")
    public static void title(@This bitwig.obf.bsD owner,@Arg(1) bitwig.obf.gum item,@Arg(2) String name,@Arg(3) long height,@Arg(4) boolean selected,
       @Arg(5) boolean left,@Arg(6) boolean right,@Arg(7) com.bitwig.base.geom.DoubleRectangle rect,@Arg(8) float opacity,@Arg(9) SZB colour,@Arg(10) double align){
        audioTitle=ViewOptions.fullSize()&&item instanceof bitwig.obf.NWt;
        HeaderOverlay.title(owner,item,name,height,selected,left,right,rect,opacity,colour,align);
    }
    private static boolean audioTitle;
    static boolean launcherTitle;
    private static final SZB OUTLINE=new SZB(0.,0.,0.,.94);

    @Hook(target=bitwig.obf.bsD.class,method="beI(Lcom/bitwig/graphics/ijY;Lgum;Ljava/lang/String;JZZZLcom/bitwig/base/geom/DoubleRectangle;FLSZB;D)V",at=At.BEFORE_RETURN,id="end-clip-title")
    public static void endTitle(){audioTitle=false;}

    @Hook(target=bitwig.obf.bsD.class,method="beI(Lcom/bitwig/graphics/ijY;Ljava/lang/String;Lcom/bitwig/base/geom/DoubleRectangle;DDDLSZB;D)D",at=At.REPLACE_CALL,
        callOwner=ijY.class,call="beI(DDLjava/lang/String;LSZB;)V",occurrence=1,id="readable-timeline-title")
    public static void timelineText(ijY g,double x,double y,String text,SZB colour){
        drawName(g,x,y,text,colour,audioTitle);
    }

    @Hook(target=bitwig.obf.dwy.class,method="beI(Lcom/bitwig/graphics/ijY;)V",at=At.REPLACE_CALL,
        callOwner=ijY.class,call="beI(DDLjava/lang/String;LSZB;)V",occurrence=1,id="readable-launcher-title")
    public static void launcherText(ijY g,double x,double y,String text,SZB colour){
        drawName(g,x,y,text,colour,launcherTitle);
    }

    private static void drawName(ijY g,double x,double y,String text,SZB colour,boolean outlined){
        if(!outlined){g.beI(x,y,text,colour);return;}
        double edge=Math.max(1,g.beI(1L));
        SZB ink=OUTLINE.beI(colour.Anf());
        g.beI(x-edge,y,text,ink);
        g.beI(x+edge,y,text,ink);
        g.beI(x,y-edge,text,ink);
        g.beI(x,y+edge,text,ink);
        g.beI(x,y,text,WHITE.beI(colour.Anf()));
    }

    private static final Bml.Mod MOD = Bml.mod("spectrogram-clips");
    private static final ThreadLocal<bitwig.obf.dwF> PAINT_WIDGET=new ThreadLocal<>();
    private static final ThreadLocal<TimelineMap> PAINTING = new ThreadLocal<>();
    private static final Map<float[], TimelineMap> PREVIOUS_VIEWS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<float[], TimelineMap> VIEWS = Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile boolean failed;
    private static boolean loggedDraw;
    private static int envelopeChecks;
    private static int trackTint(Object event){
        if(!(event instanceof bitwig.obf.MiQ clip))return -1;
        bitwig.obf.YCD track=clip.JrT();
        SZB colour=track==null?null:track.Gak();
        return colour==null?-1:(Math.round(colour.MgQ()*255)<<16)
            |(Math.round(colour.BBg()*255)<<8)|Math.round(colour.unz()*255);
    }
    private static final Map<bsy,Object> EVENTS=Collections.synchronizedMap(new WeakHashMap<>());
    private static final Set<bitwig.obf.dwF> WIDGETS=Collections.newSetFromMap(new WeakHashMap<>());
    static void refresh(){
        for(bitwig.obf.dwF widget:List.copyOf(WIDGETS))widget.OCx();
        SettingsPreview.refresh();
        LauncherSlot.refreshModes();
    }
    @Hook(target=bitwig.obf.cIM.class,method="beI(Ljava/lang/String;LdwF;LlIU;)V",at=At.ENTRY,id="settings-preview")
    public static void settingsPreview(@Arg(0) String label,@Arg(1) bitwig.obf.dwF page){
        if(!SpectrogramSettings.DISPLAY_PAGE.equals(label)||!(page instanceof bitwig.obf.dXL column))return;
        try{
            for(Object child:column.jm_()){
                if(!(child instanceof bitwig.obf.dXL section)||section.jm_().size()!=2
                    ||!(section.jm_().get(1) instanceof bitwig.obf.dXL controls))continue;
                var heading=section.n_(0);
                if(heading instanceof bitwig.obf.dXL left
                    &&left.jm_().stream().anyMatch(SettingsPreview.class::isInstance))continue;
                ClipType type=presetHeading(heading);
                SettingsHelp.attach(controls,type!=null);
                if(type==null)continue;

                // The native section already has a left heading and a right control column.
                var left=bitwig.obf.dXL.unz(8);
                var preview=new SettingsPreview(type);
                section.neH(heading);
                left.IvP(heading);
                left.IvP(preview);
                section.BBg(left,0);
            }
        }catch(RuntimeException|LinkageError ex){log("Could not attach settings preview: "+ex);}
    }
    private static ClipType presetHeading(bitwig.obf.dwF widget){
        if(widget instanceof bitwig.obf.dvR text){
            for(ClipType type:ClipType.values())
                if(type!=ClipType.DEFAULT && type.heading().equals(text.YfP()))return type;
        }
        for(Object child:widget.jm_())if(child instanceof bitwig.obf.dwF nested){
            ClipType type=presetHeading(nested);
            if(type!=null)return type;
        }
        return null;
    }
    private static final Map<bsy,bitwig.obf.NWt> AUDIO_LAYERS=new WeakHashMap<>();
    private static final Map<bsy,bitwig.obf.OHU> AUDIO_EVENTS=new WeakHashMap<>();
    private static final Map<bsy,TimelineMap.Bounds> CLIP_BOUNDS=new WeakHashMap<>();
    @Hook(target=bitwig.obf.bef.class,method="Gef(LBVS;Z)LdwF;",at=At.REPLACE_CALL,
        callOwner=bitwig.obf.dXL.class,call="Gef(I[LdwF;)LdXL;",occurrence=1,id="launcher-slot-layout")
    public static bitwig.obf.dXL slotLayout(int gap,bitwig.obf.dwF[] children){
        if(children.length==2&&children[1] instanceof bitwig.obf.bdJ preview)
            return new LauncherSlot(gap,children[0],preview);
        return bitwig.obf.dXL.Gef(gap,children);
    }

    private static final Map<bitwig.obf.bsD,TimelineMap.Bounds> DETAIL_BOUNDS=new WeakHashMap<>();

    // The base audio-event call still has the full event range. Its lower-level
    // waveform calls can each be clipped to a loop fragment or a repaint tile.
    @Hook(target=bitwig.obf.bsD.class,method="beI(LOHU;LNWt;LMiQ;LYCD;DDDDDDIZZZZZZ)V",
        at=At.ENTRY,id="detail-audio-event-bounds")
    public static void detailAudioBounds(@This bitwig.obf.bsD painter,@Arg(1) bitwig.obf.NWt layer,
        @Arg(2) bitwig.obf.MiQ clip,@Arg(4) double start,@Arg(6) double offset,
        @Arg(7) double eventStart,@Arg(8) double eventEnd){
        var widget=painter.tWW();
        if(!(widget instanceof com.bitwig.flt.widget.core.timeline.Vyh
            ||widget instanceof com.bitwig.flt.widget.core.timeline.KSR&&!painter.Gef()))return;
        if(layer==null||clip==null){
            DETAIL_BOUNDS.remove(painter);
            return;
        }
        double origin=TimelineMap.audioEventOrigin(start,offset,eventStart,layer.dL_());
        double end=start-offset+eventEnd;
        if(painter.Gef()){
            origin=Math.max(origin,clip.ie());
            end=Math.min(end,clip.oiY());
        }
        DETAIL_BOUNDS.put(painter,TimelineMap.Bounds.projected(painter.Gef(origin),painter.Gef(end),
            RulerOverlay.projection(widget)));
    }

    // This call encloses all the loop and source segments emitted for one clip.
    @Hook(target=bitwig.obf.bsD.class,method="beI(Lcom/bitwig/graphics/ijY;LOHU;LNWt;LMiQ;IDDDDLcom/bitwig/base/geom/DoubleRectangle;LSZB;ZLSZB;D)V",at=At.ENTRY,id="clip-ruler-bounds")
    public static void rulerBounds(@This bitwig.obf.bsD painter,@Arg(3) bitwig.obf.MiQ clip){
        bsy renderer=painter.Anf;
        if(renderer==null)return;
        var widget=painter.tWW();
        TimelineMap.Bounds bounds=null;
        if(widget instanceof bitwig.obf.bdJ && widget.oRH() instanceof LauncherSlot){
            bounds=new TimelineMap.Bounds(0,(int)Math.clamp(widget.rtK(),0,Integer.MAX_VALUE));
        }else if(widget instanceof com.bitwig.flt.widget.core.timeline.Vyh
            ||widget instanceof com.bitwig.flt.widget.core.timeline.KSR&&!painter.Gef()){
            bounds=DETAIL_BOUNDS.get(painter);
        }else if(widget instanceof com.bitwig.flt.widget.core.timeline.zsx&&clip!=null){
            bounds=TimelineMap.Bounds.projected(painter.Gef(clip.ie()),painter.Gef(clip.oiY()),
                RulerOverlay.projection(widget));
        }
        CLIP_BOUNDS.put(renderer,bounds);
    }

    @Hook(target=bsy.class,method="beI(Lcom/bitwig/flt/document/core/iface/bMt;LAut;Lcom/bitwig/graphics/ijY;LOHU;LNWt;LMiQ;DDLCaY;JILSZB;ID)V",at=At.ENTRY,id="capture-clip")
    public static void clip(@This bsy renderer,@Arg(3) bitwig.obf.OHU audio,@Arg(4) bitwig.obf.NWt layer,@Arg(5) bitwig.obf.MiQ event){
        EVENTS.put(renderer,event);
        AUDIO_EVENTS.put(renderer,audio);
        AUDIO_LAYERS.put(renderer,layer);
    }
    private static int onsetCount(bsy renderer,ClipType.Region range){
        try{
            bitwig.obf.OHU audio=AUDIO_EVENTS.get(renderer);
            if(audio==null||audio.beI()==null)return -1;
            List<?> onsets=audio.beI().beI();
            if(onsets==null||onsets.isEmpty())return -1;
            return onsetIndex(onsets,range.toMillis()/1000.0)-onsetIndex(onsets,range.fromMillis()/1000.0);
        }catch(RuntimeException|LinkageError ex){return -1;}
    }
    private static int onsetIndex(List<?> onsets,double seconds){
        int lo=0,hi=onsets.size();
        while(lo<hi){
            int mid=(lo+hi)>>>1;
            if(((bitwig.obf.Css)onsets.get(mid)).ie()<seconds)lo=mid+1;
            else hi=mid;
        }
        return lo;
    }
    @Hook(target=bitwig.obf.brm.class,method="beI(LOHU;LNWt;LMiQ;LYCD;DDDDDDIZZZZZZ)V",at=At.ENTRY,id="retain-editing-clip-image")
    public static void editingImage(@This bitwig.obf.brm painter,@Arg(0) bitwig.obf.OHU audio,
        @Arg(1) bitwig.obf.NWt layer,@Arg(2) bitwig.obf.MiQ event,@Arg(3) bitwig.obf.YCD clip,
        @Arg(4) double a,@Arg(5) double b,@Arg(6) double c,@Arg(7) double d,@Arg(8) double e,@Arg(9) double f,
        @Arg(10) int channel,@Arg(11) boolean h,@Arg(12) boolean i,@Arg(13) boolean j,@Arg(14) boolean k,
        @Arg(15) boolean suppressed,@Arg(16) boolean m){
        retainEditingImage(painter,audio,layer,event,clip,a,b,c,d,e,f,channel,h,i,j,k,suppressed,m);
    }

    @Hook(target=bitwig.obf.bsT.class,method="beI(LOHU;LNWt;LMiQ;LYCD;DDDDDDIZZZZZZ)V",at=At.ENTRY,id="retain-editing-track-image")
    public static void editingTrackImage(@This bitwig.obf.bsT painter,@Arg(0) bitwig.obf.OHU audio,
        @Arg(1) bitwig.obf.NWt layer,@Arg(2) bitwig.obf.MiQ event,@Arg(3) bitwig.obf.YCD clip,
        @Arg(4) double a,@Arg(5) double b,@Arg(6) double c,@Arg(7) double d,@Arg(8) double e,@Arg(9) double f,
        @Arg(10) int channel,@Arg(11) boolean h,@Arg(12) boolean i,@Arg(13) boolean j,@Arg(14) boolean k,
        @Arg(15) boolean suppressed,@Arg(16) boolean m){
        retainEditingImage(painter,audio,layer,event,clip,a,b,c,d,e,f,channel,h,i,j,k,suppressed,m);
    }

    private static void retainEditingImage(bitwig.obf.bsD painter,bitwig.obf.OHU audio,bitwig.obf.NWt layer,
        bitwig.obf.MiQ event,bitwig.obf.YCD clip,double a,double b,double c,double d,double e,double f,
        int channel,boolean h,boolean i,boolean j,boolean k,boolean suppressed,boolean m){
        if(!failed&&suppressed&&ViewOptions.spectrum(event)){
            syncInteraction();
            // The native painter skips this call during edits. Draw with the skip flag cleared.
            painter.beI(audio,layer,event,clip,a,b,c,d,e,f,channel,h,i,j,k,false,m);
        }
    }
    private static final Map<bsy,bsy> SINGLE_RENDERERS=Collections.synchronizedMap(new WeakHashMap<>());
    private static void routeStereo(bsy renderer,com.bitwig.flt.document.core.iface.bMt document,bitwig.obf.Aut context,ijY graphics,bitwig.obf.OHU audio,bitwig.obf.NWt layer,bitwig.obf.MiQ event,double start,double end,bitwig.obf.CaY loop,long left,int width,SZB colour,int channel,double gain){
        if(!failed&&ViewOptions.stereoMode()!=3&&ViewOptions.spectrum(event)&&!renderer.ymo){
            bsy original=renderer;
            renderer=SINGLE_RENDERERS.computeIfAbsent(renderer,r->new bsy(r.unz,r.byf,r.Anf,r.Bqk,true,r.Gef,r.sCA,r.MgQ,r.BBg,r.PJ3,r.scr));
            CLIP_BOUNDS.put(renderer,CLIP_BOUNDS.get(original));
        }
        renderer.beI(document,context,graphics,audio,layer,event,start,end,loop,left,width,colour,channel,gain);
    }
    @Hook(target=bsy.class,method="beI()V",at=At.ENTRY,id="flush-single-spectrum")
    public static void flushSingle(@This bsy renderer){
        bsy single=SINGLE_RENDERERS.remove(renderer);
        if(single!=null)single.beI();
    }
    @Hook(target=bitwig.obf.bsD.class,method="beI(LCaY;LMiQ;Lcom/bitwig/flt/document/core/iface/bMt;Lcom/bitwig/graphics/ijY;LOHU;DDDLcom/bitwig/base/geom/DoubleRectangle;LSZB;ZLSZB;ID)V",at=At.REPLACE_CALL,
        callOwner=bsy.class,call="beI(Lcom/bitwig/flt/document/core/iface/bMt;LAut;Lcom/bitwig/graphics/ijY;LOHU;LNWt;LMiQ;DDLCaY;JILSZB;ID)V",occurrence=1,id="single-spectrum-1")
    public static void single1(bsy renderer,com.bitwig.flt.document.core.iface.bMt document,bitwig.obf.Aut context,ijY graphics,bitwig.obf.OHU audio,bitwig.obf.NWt layer,bitwig.obf.MiQ event,double start,double end,bitwig.obf.CaY loop,long left,int width,SZB colour,int channel,double gain){routeStereo(renderer,document,context,graphics,audio,layer,event,start,end,loop,left,width,colour,channel,gain);}
    @Hook(target=bitwig.obf.bsD.class,method="beI(LCaY;LMiQ;Lcom/bitwig/flt/document/core/iface/bMt;Lcom/bitwig/graphics/ijY;LOHU;DDDLcom/bitwig/base/geom/DoubleRectangle;LSZB;ZLSZB;ID)V",at=At.REPLACE_CALL,
        callOwner=bsy.class,call="beI(Lcom/bitwig/flt/document/core/iface/bMt;LAut;Lcom/bitwig/graphics/ijY;LOHU;LNWt;LMiQ;DDLCaY;JILSZB;ID)V",occurrence=2,id="single-spectrum-2")
    public static void single2(bsy renderer,com.bitwig.flt.document.core.iface.bMt document,bitwig.obf.Aut context,ijY graphics,bitwig.obf.OHU audio,bitwig.obf.NWt layer,bitwig.obf.MiQ event,double start,double end,bitwig.obf.CaY loop,long left,int width,SZB colour,int channel,double gain){routeStereo(renderer,document,context,graphics,audio,layer,event,start,end,loop,left,width,colour,channel,gain);}
    @Hook(target=bitwig.obf.bsD.class,method="beI(LCaY;LMiQ;Lcom/bitwig/flt/document/core/iface/bMt;Lcom/bitwig/graphics/ijY;LOHU;DDDLcom/bitwig/base/geom/DoubleRectangle;LSZB;ZLSZB;ID)V",at=At.REPLACE_CALL,
        callOwner=bsy.class,call="beI(Lcom/bitwig/flt/document/core/iface/bMt;LAut;Lcom/bitwig/graphics/ijY;LOHU;LNWt;LMiQ;DDLCaY;JILSZB;ID)V",occurrence=3,id="single-spectrum-3")
    public static void single3(bsy renderer,com.bitwig.flt.document.core.iface.bMt document,bitwig.obf.Aut context,ijY graphics,bitwig.obf.OHU audio,bitwig.obf.NWt layer,bitwig.obf.MiQ event,double start,double end,bitwig.obf.CaY loop,long left,int width,SZB colour,int channel,double gain){routeStereo(renderer,document,context,graphics,audio,layer,event,start,end,loop,left,width,colour,channel,gain);}
    @Hook(target=bitwig.obf.bsD.class,method="beI(LCaY;LMiQ;Lcom/bitwig/flt/document/core/iface/bMt;Lcom/bitwig/graphics/ijY;LOHU;DDDLcom/bitwig/base/geom/DoubleRectangle;LSZB;ZLSZB;ID)V",at=At.REPLACE_CALL,
        callOwner=bsy.class,call="beI(Lcom/bitwig/flt/document/core/iface/bMt;LAut;Lcom/bitwig/graphics/ijY;LOHU;LNWt;LMiQ;DDLCaY;JILSZB;ID)V",occurrence=4,id="single-spectrum-4")
    public static void single4(bsy renderer,com.bitwig.flt.document.core.iface.bMt document,bitwig.obf.Aut context,ijY graphics,bitwig.obf.OHU audio,bitwig.obf.NWt layer,bitwig.obf.MiQ event,double start,double end,bitwig.obf.CaY loop,long left,int width,SZB colour,int channel,double gain){routeStereo(renderer,document,context,graphics,audio,layer,event,start,end,loop,left,width,colour,channel,gain);}
    private record Segment(double localStart,double localEnd,double sourceStart,double sourceEnd) {}
    private static final Map<bsy,List<Segment>> SEGMENTS=Collections.synchronizedMap(new WeakHashMap<>());
    @Hook(target=bsy.class,method="beI(LOHU;LNWt;LMiQ;ILCaY;DJILjava/util/ArrayList;Ljava/util/ArrayList;LSZB;D)V",at=At.ENTRY,id="capture-source-segments")
    public static void segments(@This bsy renderer,@Arg(4) bitwig.obf.CaY loop,
        @Arg(8) ArrayList<?> local,@Arg(9) ArrayList<?> source){
        List<Segment> result=new ArrayList<>();
        for(int i=0;i+1<Math.min(local.size(),source.size());i++){
            result.add(new Segment(((Number)local.get(i)).doubleValue()-loop.gNZ(),
                ((Number)local.get(i+1)).doubleValue()-loop.gNZ(),
                ((Number)source.get(i)).doubleValue(),((Number)source.get(i+1)).doubleValue()));
        }
        SEGMENTS.put(renderer,result);
    }
    private static Segment stableSegment(bsy renderer,FadeCapture.State state){
        if(state==null)return null;
        double middle=(state.localStart()+state.localEnd())*.5;
        Segment best=null;double distance=Double.POSITIVE_INFINITY;
        for(Segment s:SEGMENTS.getOrDefault(renderer,List.of())){
            double d=Math.max(Math.min(s.localStart,s.localEnd)-middle,Math.max(0,middle-Math.max(s.localStart,s.localEnd)));
            if(d<distance){best=s;distance=d;}
        }
        return best;
    }
    private static final Map<bsy,FadeCapture.State> FADES=Collections.synchronizedMap(new WeakHashMap<>());
    @Hook(target=bsy.class,method="beI(LOHU;LCaY;LNWt;LMiQ;IDJJDDDDLeGp;LSZB;D)V",at=At.ENTRY,id="capture-fades")
    public static void fades(@This bsy renderer,@Arg(0) bitwig.obf.OHU audio,@Arg(1) bitwig.obf.CaY loop,@Arg(2) bitwig.obf.NWt layer,
        @Arg(3) bitwig.obf.MiQ event,@Arg(5) double shift,@Arg(8) double start,@Arg(9) double end,@Arg(14) double gain){
        bitwig.obf.VNE expression=audio.wLf();
        if(expression!=null&&expression.Hqm()==1){
            bitwig.obf.VPu mapping=expression.MgQ();
            float value=(float)mapping.Gef(expression.beI(start+shift-event.ie()+layer.qJX(),false,mapping));
            gain*=value*value*value;
        }
        FADES.put(renderer,FadeCapture.snapshot(layer,event,loop,renderer.PJ3,shift,start,end,gain));
    }
    private static final java.util.concurrent.atomic.AtomicBoolean REPAINT_QUEUED=new java.util.concurrent.atomic.AtomicBoolean();
    static void analysisReady(){
        if(!REPAINT_QUEUED.compareAndSet(false,true))return;
        bitwig.obf.drf.EO().asyncExec(()->{
            REPAINT_QUEUED.set(false);
            refresh();
        });
    }
    @Hook(target=com.bitwig.flt.document.core.master.rMD.class,method="beI(LSZB;)V",at=At.BEFORE_RETURN,id="refresh-track-colour")
    public static void trackColourChanged(){
        // Bitwig applied the colour. Repaint even when its waveform buffer stayed valid.
        analysisReady();
    }
    static void log(String text) { MOD.log(text); }

    @Hook(target=bsy.class, method="beI(LbsB;Lcom/bitwig/flt/document/core/iface/blr;IJJDD[FLeGp;ID)V", at=At.ENTRY, id="capture-timeline")
    public static void capture(@This bsy renderer, @Arg(0) bsB group, @Arg(1) blr resource,
        @Arg(2) int channel, @Arg(3) long left, @Arg(4) long columns, @Arg(5) double start,
        @Arg(6) double end, @Arg(7) float[] nativeEnvelope, @Arg(8) eGp offsets,@Arg(10) double nativeGain) {
        if (failed) return;
        try {
            syncInteraction();
            int selected = Math.max(0, Math.min(channel, resource.ymo()-1)); // Destination channel.
            bsA lane = (bsA)group.Gef().get(selected);
            float[] values = lane.Gef(); // Actual array used later by timeline paint.
            Mlq source = resource.scr(); // File reference.
            if (source == null || source.sCA() != 0 || columns < 1) return;
            File file = source.Gef();
            if (file == null) return;
            int steps = renderer.Bqk; // Sampling steps per screen column.
            int width = renderer.MgQ; // Total visible width.
            long origin = renderer.Gef; // Visible left edge.
            if (width < 1 || width > 32768 || steps < 1 || steps > 16) return;
            TimelineMap view;
            synchronized(VIEWS){
                view=VIEWS.get(values);
                if(view==null||view.sources.length!=width){view=new TimelineMap(width);VIEWS.put(values,view);}
            }
            FadeCapture.State state=FADES.get(renderer);
            double first=offsets.applyAsDouble(0),last=offsets.applyAsDouble((int)Math.min(Integer.MAX_VALUE,columns*steps));
            FadeEnvelope displayEnvelope=state==null?null:state.map(start+first,start+last);
            Segment stable=stableSegment(renderer,state);
            FadeEnvelope envelope=stable==null?null:state.map(stable.sourceStart,stable.sourceEnd,stable.localStart,stable.localEnd);
            ClipType.Region region=ClipType.Region.WHOLE;
            if(stable!=null){
                double from=Double.POSITIVE_INFINITY,to=Double.NEGATIVE_INFINITY;
                for(Segment segment:SEGMENTS.getOrDefault(renderer,List.of())){
                    from=Math.min(from,Math.min(segment.sourceStart,segment.sourceEnd));
                    to=Math.max(to,Math.max(segment.sourceStart,segment.sourceEnd));
                }
                region=ClipType.Region.between(from,to);
            }
            // Reject nonlinear source-time maps for envelope analysis rather than imply processed-audio accuracy.
            boolean supported=state==null||envelope!=null;
            for(int part=1;part<4;part++){
                int at=(int)Math.min(Integer.MAX_VALUE,columns*steps*part/4);
                double expected=first+(last-first)*at/(columns*steps);
                if(Math.abs(offsets.applyAsDouble(at)-expected)>1e-6){supported=false;break;}
            }
            if(displayEnvelope!=null&&nativeEnvelope!=null){
                double error=0;
                for(int fraction=1;fraction<=3;fraction++){
                    int c=(int)Math.min(nativeEnvelope.length-1,columns*fraction/4);
                    if(c<0)continue;
                    double sec=start+offsets.applyAsDouble(c*steps);
                    error=Math.max(error,Math.abs(displayEnvelope.applyAsDouble(sec)-nativeEnvelope[c]*nativeGain));
                }
                if(error>1e-4)supported=false;
                if(envelopeChecks++<16)log("Sample envelope vs native display envelope error="+error+" supported="+supported);
            }
            Object event=EVENTS.get(renderer);
            int onsets=ViewOptions.clipPreset(event)<0?onsetCount(renderer,region):-1;
            TimelineMap.Source mapped=new TimelineMap.Source(file,ViewOptions.analysisChannel(channel),event,envelope,supported,-1,region,onsets,AUDIO_LAYERS.get(renderer),AUDIO_EVENTS.get(renderer),CLIP_BOUNDS.get(renderer));
            view.add(origin,left,columns,steps,start,i->offsets.applyAsDouble(i),mapped);
        } catch (Throwable ex) { fail(ex); }
    }

    @Hook(target=btq.class, method="beI(LdwF;Lcom/bitwig/graphics/ijY;[Z[FI[IJJJIDZZZ)V", at=At.ENTRY, id="select-view")
    public static void prepare(@Arg(0) bitwig.obf.dwF widget, @Arg(3) float[] values) {
        syncInteraction();
        WIDGETS.add(widget);
        PAINT_WIDGET.set(widget);
        PAINTING.remove();
        TimelineMap v = VIEWS.remove(values);
        if(v!=null)PREVIOUS_VIEWS.put(values,v);else v=PREVIOUS_VIEWS.get(values);
        if (v != null) PAINTING.set(v);
    }

    private record Lane(long x,long y,int width,int height) {}
    private record TileRequest(TimelineMap.Source source,int tile) {}
    private record Frame(TimelineMap view,Spectrum[] spectra,boolean[] shown,boolean[] expected,long stamp) {}
    private static long frameStamp;
    private static final Map<bitwig.obf.dwF,Map<Lane,Frame>> FRAMES=new WeakHashMap<>();

    private static Frame retainedFrame(Map<Lane,Frame> frames,Lane lane){
        Frame exact=frames.get(lane);
        if(exact!=null||!interactionHeld)return exact;
        for(var entry:frames.entrySet()){
            Lane saved=entry.getKey();
            long offset=lane.x-saved.x;
            if(saved.y!=lane.y||saved.height!=lane.height||offset<0||offset+lane.width>saved.width)continue;
            Frame frame=entry.getValue();
            int from=(int)offset,to=from+lane.width;
            return new Frame(frame.view.slice(from,to),Arrays.copyOfRange(frame.spectra,from,to),
                frame.shown==null?null:Arrays.copyOfRange(frame.shown,from,to),
                Arrays.copyOfRange(frame.expected,from,to),frame.stamp);
        }
        return null;
    }

    private static void trimFrames(){
        for(;;){
            Set<Spectrum> unique=Collections.newSetFromMap(new IdentityHashMap<>());
            Map<Lane,Frame> oldestMap=null;Lane oldestLane=null;long oldest=Long.MAX_VALUE,bytes=0;
            for(Map<Lane,Frame> map:FRAMES.values())for(var entry:map.entrySet()){
                Frame frame=entry.getValue();
                for(Spectrum spectrum:frame.spectra)if(spectrum!=null&&unique.add(spectrum))bytes+=spectrum.retainedBytes();
                if(frame.stamp<oldest){oldest=frame.stamp;oldestMap=map;oldestLane=entry.getKey();}
            }
            if(bytes<=(128L<<20)||oldestMap==null)return;
            oldestMap.remove(oldestLane);
        }
    }

    @Hook(target=btq.class, method="beI(LdwF;Lcom/bitwig/graphics/ijY;[Z[FI[IJJJIDZZZ)V", at=At.REPLACE_CALL,
        callOwner=ijY.class, call="beI(JJII[Z[F[IIZ)V", occurrence=1, id="draw-spectrum")
    public static void draw(ijY g, long x, long y, int width, int height, boolean[] shown,
                            float[] values, int[] colours, int steps, boolean fromZero) {
        TimelineMap view = PAINTING.get(); PAINTING.remove();
        Map<Lane,Frame> frames=FRAMES.computeIfAbsent(PAINT_WIDGET.get(),ignored->new LinkedHashMap<>());
        Lane lane=new Lane(x,y,width,height);
        Frame previous=retainedFrame(frames,lane);
        // Native editing can replace or suppress the waveform buffers at mouse-down.
        // Retain the completed spectral composition independently of those buffers.
        if(!failed&&interactionHeld&&(view==null||Arrays.stream(view.sources).allMatch(Objects::isNull))
            &&previous!=null&&previous.view.sources.length==width
            &&Arrays.stream(previous.view.sources).filter(Objects::nonNull).allMatch(source->ViewOptions.spectrum(source.event()))){
            paint(g,x,y,width,height,previous.shown,previous.view,previous.spectra,previous.expected);
            return;
        }
        if(!failed && view!=null && width>0 && height>=1 && view.sources.length>=width){
            try {
                // Only explicitly selected waveform mode may draw a waveform. Pending spectra retain their last result.
                boolean[] fallback=new boolean[width];
                boolean[] spectralShown=shown;
                Spectrum[] spectra=new Spectrum[width];
                boolean[] expected=new boolean[width];
                boolean any=false,pending=false,needsFallback=false;
                Map<TileRequest,Spectrum> ready=new HashMap<>(),retained=new HashMap<>();
                TimelineMap.Source lastSource=null;
                int lastTile=-1,lastDetail=-1;
                Spectrum lastPicture=null;
                for(int c=0;c<width;c++){
                    TimelineMap.Source source=view.sources[c];
                    boolean spectral=ViewOptions.spectrum(source==null?null:source.event());
                    boolean nativeHidden=shown!=null&&!shown[c];
                    if(interactionHeld&&previous!=null&&spectral&&previous.spectra[c]!=null
                        &&view.sameAudioAt(previous.view,c)){
                        if(nativeHidden){
                            if(spectralShown==shown)spectralShown=shown.clone();
                            spectralShown[c]=true;
                        }
                        spectra[c]=previous.spectra[c];
                        expected[c]=true;
                        any=true;
                        pending=true;
                        continue;
                    }
                    if(nativeHidden)continue;
                    if(source!=null && spectral){
                        expected[c]=true;
                        double time=view.times[c];
                        int detail=Spectrum.tile(time);
                        int tile=view.spans[c]>=Spectrum.OVERVIEW_THRESHOLD?Spectrum.OVERVIEW:detail;
                        // Adjacent columns usually resolve to the same source tile.
                        if(source!=lastSource||tile!=lastTile||detail!=lastDetail){
                            boolean longClip=source.region()!=ClipType.Region.WHOLE
                                &&source.region().toMillis()-source.region().fromMillis()>24_000;
                            Spectrum overview=longClip||tile==Spectrum.OVERVIEW?lookup(ready,source,Spectrum.OVERVIEW):null;
                            Spectrum picture=tile==Spectrum.OVERVIEW?overview:lookup(ready,source,detail);
                            if(picture==null){
                                if(tile==Spectrum.OVERVIEW){
                                    var old=new TileRequest(source,detail);
                                    if(!retained.containsKey(old))retained.put(old,SpectralCache.retained(source,detail));
                                    picture=retained.get(old);
                                }else picture=overview;
                            }
                            lastSource=source;
                            lastTile=tile;
                            lastDetail=detail;
                            lastPicture=picture;
                        }
                        spectra[c]=lastPicture;
                        pending=true;
                    }
                    fallback[c]=!spectral;
                    needsFallback|=fallback[c]; any|=spectra[c]!=null;
                }
                if(needsFallback) g.beI(x,y,width,height,fallback,values,colours,steps,fromZero);
                if(pending){
                    paint(g,x,y,width,height,spectralShown,view,spectra,expected);
                    if(any&&!needsFallback&&!interactionHeld){
                        frames.put(lane,new Frame(view,spectra,shown==null?null:shown.clone(),expected,++frameStamp));
                        while(frames.size()>2)frames.remove(frames.keySet().iterator().next());
                        trimFrames();
                    }
                    if(!loggedDraw){loggedDraw=true;log("Segment-aware spectrogram drawn; cached bitmap renderer");}
                }
                return;
            }catch(Throwable ex){fail(ex);}
        }
        if(ViewOptions.defaultMode()==1)g.beI(x,y,width,height,shown,values,colours,steps,fromZero);
    }

    private static Spectrum lookup(Map<TileRequest,Spectrum> ready,TimelineMap.Source source,int tile){
        TileRequest request=new TileRequest(source,tile);
        if(!ready.containsKey(request))ready.put(request,SpectralCache.request(source,tile));
        return ready.get(request);
    }

    private record Raster(com.bitwig.graphics.ZtI backend,int width,int height,HeatPalette.Style style,
        TimelineMap.Source[] sources,double[] times,double[] spans,boolean[] shown,Spectrum[] spectra,boolean[] expected,int[] palettes,int[] tints,int[] ranges,boolean interactive,boolean[] headerColumns,int extra,
        com.bitwig.graphics.pQW image) {}
    private static final Deque<Raster> RASTERS=new ArrayDeque<>();
    private static long rasterPixels;
    private static void paint(ijY g,long x,long y,int width,int height,boolean[] shown,TimelineMap view,Spectrum[] spectra,boolean[] expected){
        var widget=PAINT_WIDGET.get();
        if(ViewOptions.fullSize()&&widget instanceof bitwig.obf.bdJ&&widget.oRH() instanceof LauncherSlot&&y==4&&height==widget.cBV()-6){
            y=0;
            height=(int)widget.cBV();
        }
        HeaderOverlay.Match header=HeaderOverlay.find(PAINT_WIDGET.get(),x,y,width,expected);
        int extra=header.extra();
        int title=widget instanceof bitwig.obf.bdJ && widget.oRH() instanceof LauncherSlot slot
            ?(int)Math.clamp(slot.headerHeight()-y,0,height):0;
        paint(g,x,y,width,height,shown,view,spectra,expected,header);
        RulerOverlay.draw(g,widget,x,y,width,height,extra,title,header.columns(),view,spectra,expected);
    }
    private static void paint(ijY g,long x,long y,int width,int height,boolean[] shown,TimelineMap view,Spectrum[] spectra,
        boolean[] expected,HeaderOverlay.Match header){
        HeatPalette.Style style=ViewOptions.style();
        int[] palettes=new int[width],tints=new int[width],ranges=new int[width];
        Map<TimelineMap.Source,Integer> paletteBySource=new HashMap<>();
        Map<TimelineMap.Source,Integer> rangeBySource=new HashMap<>();
        Map<Object,Integer> colourByEvent=new IdentityHashMap<>();
        for(int i=0;i<width;i++){
            TimelineMap.Source source=view.sources[i];
            palettes[i]=source==null?style.palette():paletteBySource.computeIfAbsent(source,SpectralCache::palette);
            ranges[i]=source==null?0:rangeBySource.computeIfAbsent(source,SpectralCache::range);
            tints[i]=source!=null&&palettes[i]==HeatPalette.TRACK
                ?colourByEvent.computeIfAbsent(source.event(),SpectrogramHooks::trackTint):-1;
        }
        int extra=header.extra();y-=extra;height+=extra;
        com.bitwig.graphics.ZtI backend=g.beI();
        for(Raster r:RASTERS){
            if(r.backend==backend&&r.width==width&&r.height==height&&r.style.equals(style)
                &&Arrays.equals(r.sources,view.sources)&&Arrays.equals(r.times,view.times)&&Arrays.equals(r.spans,view.spans)
                &&Arrays.equals(r.shown,shown)&&Arrays.equals(r.spectra,spectra)&&Arrays.equals(r.expected,expected)&&Arrays.equals(r.palettes,palettes)&&Arrays.equals(r.tints,tints)&&Arrays.equals(r.ranges,ranges)&&r.interactive==interactionHeld&&r.extra==extra&&Arrays.equals(r.headerColumns,header.columns())){
                g.beI(r.image,(double)x,(double)y,com.bitwig.graphics.Hvv.MgQ);
                header.labels(g);return;
            }
        }
        if((long)width*height>8_000_000){
            // Tile oversized views rather than disabling the mod for the whole session.
            if(height>8_000_000)return;
            int columns=8_000_000/height;
            for(int left=0;left<width;left+=columns){
                int end=Math.min(width,left+columns);
                TimelineMap tile=new TimelineMap(end-left);
                System.arraycopy(view.sources,left,tile.sources,0,end-left);
                System.arraycopy(view.times,left,tile.times,0,end-left);
                System.arraycopy(view.spans,left,tile.spans,0,end-left);
                paint(g,x+left,y+extra,end-left,height-extra,
                    shown==null?null:Arrays.copyOfRange(shown,left,end),tile,
                    Arrays.copyOfRange(spectra,left,end),Arrays.copyOfRange(expected,left,end),
                    header.tile(left,end));
            }
            header.labels(g);
            return;
        }
        // Upload one bitmap, rather than thousands of native rectangle commands per channel.
        java.awt.image.BufferedImage pixels=SpectralRaster.render(width,height,shown,view.times,spectra,extra,header.columns(),style,tints,expected,palettes,view.spans,ranges,interactionHeld);
        com.bitwig.graphics.pQW image=backend.beI(pixels,false);
        RASTERS.addLast(new Raster(backend,width,height,style,view.sources.clone(),view.times.clone(),view.spans.clone(),
            shown==null?null:shown.clone(),spectra.clone(),expected.clone(),palettes,tints,ranges,interactionHeld,header.columns().clone(),extra,image));
        rasterPixels+=(long)width*height;
        while(RASTERS.size()>12||rasterPixels>16_000_000){
            Raster old=RASTERS.removeFirst();rasterPixels-=(long)old.width*old.height;old.image.iy_();
        }
        g.beI(image,(double)x,(double)y,com.bitwig.graphics.Hvv.MgQ);
        header.labels(g);
    }
    // Bitwig indexes the factory keymap immediately after this call. Custom maps enter
    // through the setter below. Seed a missing action once without changing an existing row.
    @Hook(target=bitwig.obf.drf.class,method="nQH()LdSY;",at=At.REPLACE_CALL,
        callOwner=bitwig.obf.dSY.class,call="beI(Z)V",occurrence=1,id="default-clip-shortcut")
    public static void finishFactoryKeymap(bitwig.obf.dSY map,boolean factory){
        installClipShortcut(map);
        map.beI(factory);
    }

    @Hook(target=bitwig.obf.drf.class,method="Gef(LdSY;)V",at=At.ENTRY,id="custom-map-clip-shortcut")
    public static void installClipShortcut(@Arg(0) bitwig.obf.dSY map){
        if(map==null)return;
        var app=bitwig.obf.drf.EO();
        var action=app.mEL(ClipViewActions.TOGGLE_CLIP);
        if(action==null)return;
        var platform=com.bitwig.windowing_system.Pb1.beI();
        var binding=map.MgQ(action);
        if(binding!=null){
            // Extend the original factory binding. Leave customised shortcuts as chosen.
            if(binding.Bqk().size()!=1)return;
            var existing=binding.beI(0);
            if(existing.unz()!=bitwig.obf.eqv.BCC || !existing.beI(platform).equals(bitwig.obf.eqw.MgQ)
                || !Arrays.equals(existing.jTT(),new bitwig.obf.dva[]{bitwig.obf.blT.sCA}))return;
        }
        for(Object item:map.tWW())if(item!=binding)for(Object entry:((bitwig.obf.dSV)item).Bqk()){
            var key=(bitwig.obf.dSM)entry;
            if(key.unz()==bitwig.obf.eqv.BCC && key.beI(platform).equals(bitwig.obf.eqw.MgQ))return;
        }
        if(binding==null)map.beI(action,bitwig.obf.eqw.MgQ,bitwig.obf.eqv.BCC,bitwig.obf.blT.sCA);
        map.beI(action,bitwig.obf.eqw.MgQ,bitwig.obf.eqv.BCC,bitwig.obf.bnv.beI);
    }
    private static void fail(Throwable ex) { failed = true; MOD.log("Spectrogram disabled for this session; switch to Waveform in display settings", ex); }
}
