package uk.co.palette.spectrogram;

import bitwig.obf.bdJ;
import bitwig.obf.dXL;
import bitwig.obf.dwF;
import com.bitwig.base.geom.mLC;
import com.bitwig.graphics.ijY;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/** Keep the native launcher title and controls above a full-height audio preview. */
final class LauncherSlot extends dXL {
    private static final Set<LauncherSlot> SLOTS=Collections.newSetFromMap(new WeakHashMap<>());
    private final bdJ preview;
    private final dwF title;
    private boolean spectral;

    LauncherSlot(int gap,dwF title,bdJ preview){
        this.preview=preview;
        this.title=title;
        spectral=ViewOptions.fullSize()&&ViewOptions.spectrum(preview.QDQ());
        MgQ(mLC.Gef);
        H_();
        byf(gap);
        IvP(preview);
        IvP(title);
        SLOTS.add(this);
    }

    @Override public void iK_(){
        super.iK_();
        // Use the native header measurement, including the compact slot variant.
        long height=cBV(),header=Math.min(height,title.cBV());
        title.beI(0,0,rtK(),header);
        long top=spectral?0:header;
        preview.beI(0,top,rtK(),height-top);
    }

    long headerHeight(){return spectral?title.cBV():0;}

    @Override public int a_(double x,double y,int last){
        // Hit-test the overlapping native children in front-to-back order.
        for(int i=last;i>=0;i--){
            dwF child=n_(i);
            double localX=x-child.um(),localY=y-child.KLw();
            if(child.KrW()&&child.Heb(localX,localY)&&child.h_(localX,localY))return i;
        }
        return -1;
    }

    @Override public void b_(ijY graphics){
        // The native column painter skips nonintersecting rows using ordered bounds.
        // These two children overlap, so use its standard clipped child draw directly.
        var dirty=graphics.ny_();
        beI(graphics,preview,dirty);
        boolean previous=SpectrogramHooks.launcherTitle;
        SpectrogramHooks.launcherTitle=spectral;
        try{beI(graphics,title,dirty);}finally{SpectrogramHooks.launcherTitle=previous;}
    }

    static void refreshModes(){
        for(var slot:List.copyOf(SLOTS)){
            boolean next=ViewOptions.fullSize()&&ViewOptions.spectrum(slot.preview.QDQ());
            if(next!=slot.spectral){
                slot.spectral=next;
                slot.eAJ();
                slot.OCx();
            }
        }
    }
}
