package uk.co.palette.spectrogram;
import bml.actions.*;
import bitwig.obf.bju;
import bitwig.obf.ZSE;
import bitwig.obf.eOj;
import bitwig.obf.DyF;
import java.util.List;
public final class ClipViewActions implements ActionProvider {
    static final String TOGGLE_CLIP="spectrogram-clips-toggle-clip-view";
    private static List<?> selection(ActionContext c){
        bju view;
        if(c.selection() instanceof bju clicked)view=clicked;
        else if(c.widget() instanceof bitwig.obf.aDs window && window.dYz()!=null)
            view=window.dYz().ROS();
        else return List.of();
        if(view==null)return List.of();
        Object target=view.unz().ogS();
        if(target instanceof bitwig.obf.YyT slot && slot.wLf()!=null)target=slot.wLf();
        if(!(target instanceof ZSE selected))return List.of();
        List<?> items=selected.bJ_();
        return items==null?List.of():items;
    }
    private static Object event(ActionContext c){
        List<?> items=selection(c);
        if(items.size()!=1)return null;
        Object item=items.get(0);
        if(item instanceof eOj clip)item=clip.qVz();
        return item instanceof DyF?item:null;
    }
    private static List<Object> rulerTargets(ActionContext c){
        return selection(c).stream().map(item->item instanceof eOj clip?clip.qVz():item)
            .filter(item->item instanceof bitwig.obf.MiQ||item instanceof bitwig.obf.NWt||item instanceof bitwig.obf.OHU)
            .map(item->(Object)item).distinct().toList();
    }
    public void declare(Actions a){
        a.category("spectrogram-clips", "Spectrogram");
        a.action("spectrogram-clips-toggle-default", "Toggle Waveform/Spectrogram (Default View)")
            .category("spectrogram-clips").onRun(c->ViewOptions.setDefaultMode(1-ViewOptions.defaultMode()));
        a.action("spectrogram-clips-reset-appearance", "Reset Spectrogram Appearance")
            .category("spectrogram-clips").onRun(c->ViewOptions.resetAppearance());
        Menu[] menus={Menu.selection("arranger_clip"),Menu.selection("launcher_clip"),Menu.selection("arranger_audio_note"),
            Menu.selection("arranger_clip_audio_note"),Menu.selection("launcher_clip_audio_note")};
        var menu=a.submenu("spectrogram_clip","Spectrogram").in(menus);
        a.action(TOGGLE_CLIP,"Switch Waveform / Spectrogram").in(menus).category("spectrogram-clips")
            .visibleWhen(c->event(c)!=null).onRun(c->{
                Object clip=event(c);
                if(clip!=null)ViewOptions.setClipView(clip,!ViewOptions.spectrum(clip));
            });
        menu.action("spectrogram_reset_clip","Use project defaults").menuOnly()
            .visibleWhen(c->ViewOptions.hasOverrides(event(c),rulerTargets(c)))
            .onRun(c->ViewOptions.resetOverrides(event(c),rulerTargets(c)));
        var presets=menu.submenu("spectrogram_clip_presets","Preset");
        String[] labels={"Auto by audio","Global settings",ClipType.TRANSIENT.heading(),ClipType.RHYTHMIC.heading(),ClipType.SUSTAINED.heading(),"Use assignment setting"};
        for(int i=0;i<labels.length;i++){
            int preset=i==5?-2:i-1;
            presets.action("spectrogram_clip_preset_"+i,labels[i]).menuOnly()
                .visibleWhen(c->event(c)!=null).onRun(c->ViewOptions.setClipPreset(event(c),preset));
        }
        var rulers=menu.submenu("spectrogram_clip_frequency","Hz readout");
        rulers.action("spectrogram_hz_default","Inherit").menuOnly()
            .visibleWhen(c->!rulerTargets(c).isEmpty()).onRun(c->ViewOptions.setLabelMode(rulerTargets(c),null));
        rulers.action("spectrogram_hz_show","Show").menuOnly()
            .visibleWhen(c->!rulerTargets(c).isEmpty()).onRun(c->ViewOptions.setLabelMode(rulerTargets(c),FrequencyScale.Mode.SHOW));
        rulers.action("spectrogram_hz_hide","Hide").menuOnly()
            .visibleWhen(c->!rulerTargets(c).isEmpty()).onRun(c->ViewOptions.setLabelMode(rulerTargets(c),FrequencyScale.Mode.HIDE));
        var colours=menu.submenu("spectrogram_clip_colours","Colour");
        String[] palettes=HeatPalette.names();
        colours.action("spectrogram_clip_colour_0","Follow Preset").menuOnly()
            .visibleWhen(c->event(c)!=null).onRun(c->ViewOptions.setClipPalette(event(c),-1));
        palettes[HeatPalette.TRACK]="Follow Track Colour";
        for(int i=0;i<palettes.length;i++){
            int palette=i;
            colours.action("spectrogram_clip_colour_"+(i+1),palettes[i]).menuOnly()
                .visibleWhen(c->event(c)!=null).onRun(c->ViewOptions.setClipPalette(event(c),palette));
        }
    }
}
