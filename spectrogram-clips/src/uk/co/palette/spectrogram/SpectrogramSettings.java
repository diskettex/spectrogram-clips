package uk.co.palette.spectrogram;

import bml.preferences.*;

public final class SpectrogramSettings implements PreferenceProvider {
    static final String DISPLAY_PAGE="Spectrogram";
    private static final String[] TIMES={"512 samples","256 samples","128 samples","64 samples","32 samples"};
    private static final String[] FFTS={"2,048","4,096","8,192","16,384","32,768"};
    private static final String[] PALETTES=HeatPalette.names();
    private static final String[] RANGES={"Full","Bass","Low / mid","Mid","High"};

    public void declare(Preferences p){
        Page page=p.page("spectrogram-clips-display",DISPLAY_PAGE);
        Section display=p.section(page,"display","Display");
        p.dropdown("default_view","Clip view","Spectrogram","Waveform").in(display).value(ViewOptions::defaultMode,ViewOptions::setDefaultMode);
        Section appearance=p.section(page,"advanced-display","Tuning · appearance");
        p.dropdown("summary_detail","Detail","Fast","Balanced","Fine","Custom").in(display).value(ViewOptions::detail,ViewOptions::setDetail);
        p.dropdown("clip_top_bar","Top bar","Full size","Standard").in(appearance).value(ViewOptions::topBar,ViewOptions::setTopBar);
        p.dropdown("hz_visibility","Hz labels","Show","Hide").in(display)
            .value(()->ViewOptions.frequencyLabels()?0:1,index->ViewOptions.setFrequencyLabels(index==0));
        p.dropdown("label_size","Label size","Auto","Normal","Large").in(appearance).value(ViewOptions::labelSize,ViewOptions::setLabelSize);
        p.dropdown("palette","Colour",PALETTES).in(display).value(ViewOptions::paletteIndex,ViewOptions::setPalette);
        p.dropdown("frequency_range","Range",RANGES).in(appearance).value(ViewOptions::range,ViewOptions::setRange);
        p.dropdown("background_darkness","Background","0%","25%","50%","75%","100%").in(appearance).value(ViewOptions::darknessIndex,ViewOptions::setDarkness);
        p.dropdown("sensitivity","Sensitivity","-12 dB","-6 dB","0 dB","+6 dB","+12 dB").in(appearance).value(ViewOptions::sensitivityIndex,ViewOptions::setSensitivity);
        p.dropdown("stereo_mode","Channels","Combined","Left","Right","Follow Bitwig").in(appearance).value(ViewOptions::stereoMode,ViewOptions::setStereoMode);

        Section detail=p.section(page,"analysis","Tuning · analysis");
        p.dropdown("time_detail","Time step",TIMES).in(detail).value(ViewOptions::timeDetail,ViewOptions::setTimeDetail);
        p.dropdown("frequency_detail","FFT size",FFTS).in(detail).value(ViewOptions::frequencyDetail,ViewOptions::setFrequencyDetail);
        p.checkbox("bass_detail","Extra bass detail").in(detail).value(ViewOptions::bassDetail,ViewOptions::setBassDetail);
        p.dropdown("analysis_workers","Workers","1","2","4","All cores").in(detail).value(ViewOptions::workerSetting,ViewOptions::setWorkers);

        Section assignment=p.section(page,"assignment","Preset assignment");
        p.dropdown("auto_preset","Clip assignment","Manual","Auto by audio").in(assignment).value(ViewOptions::autoMode,ViewOptions::setAutoMode);
        for(ClipType type:ClipType.values()){
            if(type==ClipType.DEFAULT)continue;
            String id=type.name().toLowerCase(java.util.Locale.ROOT);
            String title=type.heading();
            Section preset=p.section(page,id,title);
            choice(p,preset,type,"time","Time step",adaptive(TIMES));
            choice(p,preset,type,"frequency","FFT size",adaptive(FFTS));
            choice(p,preset,type,"bass","Bass detail","Inherit","Off","On");
            choice(p,preset,type,"range","Range",inherit(RANGES));
            choice(p,preset,type,"palette","Colour",inherit(PALETTES));
        }
    }

    private static void choice(Preferences p,Section section,ClipType type,String field,String label,String... options){
        p.dropdown("preset-"+type.name().toLowerCase(java.util.Locale.ROOT)+"-"+field,label,options).in(section)
            .value(()->ViewOptions.presetValue(type,field),value->ViewOptions.setPresetValue(type,field,value));
    }
    private static String[] adaptive(String[] options){
        String[] values=java.util.Arrays.copyOf(inherit(options),options.length+2);
        values[values.length-1]="Adapt to detail";
        return values;
    }
    private static String[] inherit(String[] options){
        String[] values=new String[options.length+1];
        values[0]="Inherit";
        System.arraycopy(options,0,values,1,options.length);
        return values;
    }
}
