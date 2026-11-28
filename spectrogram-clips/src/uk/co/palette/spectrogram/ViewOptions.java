package uk.co.palette.spectrogram;
import bml.api.*;
import java.util.*;
final class ViewOptions {
    private static final Settings STORE=Bml.mod("spectrogram-clips").settings();
    private static volatile boolean defaultSpectrum=STORE.getBoolean("default_spectrogram",true);
    private static volatile int topBar=HeatPalette.clampIndex(STORE.getInt("clip_top_bar",0),2);
    static int topBar(){return topBar;}
    static boolean fullSize(){return topBar==0;}
    static void setTopBar(int value){
        topBar=HeatPalette.clampIndex(value,2);
        STORE.putInt("clip_top_bar",topBar);
        SpectrogramHooks.refresh();
    }
    private static final int quality=Math.max(0,Math.min(2,STORE.getInt("spectrogram_quality",1)));
    private static volatile int timeDetail=HeatPalette.clampIndex(STORE.getInt("spectrogram_time_detail",quality),5);
    private static volatile int frequencyDetail=HeatPalette.clampIndex(STORE.getInt("spectrogram_frequency_detail",quality),5);
    static Spectrum.Resolution resolution(){return new Spectrum.Resolution(timeDetail,frequencyDetail,bassDetail);}
    static int timeDetail(){return timeDetail;}
    static int frequencyDetail(){return frequencyDetail;}
    static void setTimeDetail(int value){timeDetail=HeatPalette.clampIndex(value,5);STORE.putInt("spectrogram_time_detail",timeDetail);SpectrogramHooks.refresh();}
    static void setFrequencyDetail(int value){frequencyDetail=HeatPalette.clampIndex(value,5);STORE.putInt("spectrogram_frequency_detail",frequencyDetail);SpectrogramHooks.refresh();}
    static int detail(){
        if(timeDetail==frequencyDetail && timeDetail<=2 && bassDetail==(timeDetail==2))return timeDetail;
        return 3;
    }
    static void setDetail(int choice){
        if(choice<0||choice>3)return;
        if(detail()==3 && choice!=3){
            STORE.putInt("custom_time",timeDetail);
            STORE.putInt("custom_frequency",frequencyDetail);
            STORE.putBoolean("custom_bass",bassDetail);
        }
        timeDetail=choice==3?HeatPalette.clampIndex(STORE.getInt("custom_time",2),5):choice;
        frequencyDetail=choice==3?HeatPalette.clampIndex(STORE.getInt("custom_frequency",1),5):choice;
        bassDetail=choice==3?STORE.getBoolean("custom_bass",false):choice==2;
        STORE.putInt("spectrogram_time_detail",timeDetail);
        STORE.putInt("spectrogram_frequency_detail",frequencyDetail);
        STORE.putBoolean("bass_detail",bassDetail);
        SpectrogramHooks.refresh();
    }
    private static volatile boolean auto=STORE.getBoolean("auto_clip_preset",true);
    private static volatile int workers=HeatPalette.clampIndex(STORE.getInt("analysis_workers",1),4);
    private static final Map<Object,Integer> PRESET_OVERRIDES=Collections.synchronizedMap(new WeakHashMap<>());
    static int workerSetting(){return workers;}
    static int workerCount(){
        int target=switch(workers){case 0->1;case 1->2;case 2->4;default->Runtime.getRuntime().availableProcessors();};
        return Math.max(1,Math.min(target,Runtime.getRuntime().availableProcessors()));
    }
    static void setWorkers(int value){
        workers=HeatPalette.clampIndex(value,4);
        STORE.putInt("analysis_workers",workers);
        SpectralCache.workers(workerCount());
    }
    static int autoMode(){return auto?1:0;}
    static void setAutoMode(int value){
        auto=value==1;
        STORE.putBoolean("auto_clip_preset",auto);
        SpectrogramHooks.refresh();
    }
    static int clipPreset(Object event){
        Integer override=event==null?null:PRESET_OVERRIDES.get(event);
        return override==null?(auto?-1:0):override;
    }
    static void setClipPreset(Object event,int preset){
        if(event==null)return;
        if(preset==-2)PRESET_OVERRIDES.remove(event);
        else PRESET_OVERRIDES.put(event,preset);
        SpectrogramHooks.refresh();
    }
    private static final Map<Object,Integer> PALETTE_OVERRIDES=Collections.synchronizedMap(new WeakHashMap<>());
    static int clipPalette(Object event,ClipType type){
        Integer override=event==null?null:PALETTE_OVERRIDES.get(event);
        return override==null?palette(type):override;
    }
    static void setClipPalette(Object event,int palette){
        if(event==null)return;
        if(palette<0)PALETTE_OVERRIDES.remove(event);
        else PALETTE_OVERRIDES.put(event,palette);
        SpectrogramHooks.refresh();
    }
    private static final Map<String,Integer> PRESET_VALUES=new HashMap<>();
    static synchronized int presetValue(ClipType type,String field){
        return PRESET_VALUES.computeIfAbsent(presetKey(type,field),key->loadPresetValue(type,field,key));
    }
    private static int loadPresetValue(ClipType type,String field,String key){
        int initial=switch(field){
            case "time","frequency"->6; // Factory timing and pitch offsets follow Detail.
            default->0;
        };
        return HeatPalette.clampIndex(STORE.getInt(key,initial),
            switch(field){case "bass"->3;case "time","frequency"->7;case "palette"->HeatPalette.COUNT+1;default->6;});
    }
    static void setPresetValue(ClipType type,String field,int value){
        synchronized(ViewOptions.class){
            String key=presetKey(type,field);
            PRESET_VALUES.put(key,value);
            STORE.putInt(key,value);
        }
        SpectrogramHooks.refresh();
    }
    private static String presetKey(ClipType type,String field){
        return "preset_"+type.name().toLowerCase(Locale.ROOT)+"_"+field;
    }
    static Spectrum.Resolution resolution(ClipType type){
        if(type==ClipType.DEFAULT)return resolution();
        int time=presetValue(type,"time"),frequency=presetValue(type,"frequency");
        int bass=presetValue(type,"bass");
        int timeOffset=switch(type){case TRANSIENT->2;case RHYTHMIC->1;default->0;};
        int frequencyOffset=switch(type){case TRANSIENT->-1;case SUSTAINED->1;default->0;};
        return new Spectrum.Resolution(axis(time,timeDetail,timeOffset),axis(frequency,frequencyDetail,frequencyOffset),
            bass==0?bassDetail:bass==2);
    }
    private static int axis(int setting,int global,int offset){
        if(setting==6)return Math.clamp(global+offset,0,4);
        return setting==0?global:setting-1;
    }
    static int palette(ClipType type){
        if(type==ClipType.DEFAULT)return paletteIndex;
        int palette=presetValue(type,"palette");
        return palette==0?paletteIndex:palette-1;
    }
    private static volatile int frequencyRange=HeatPalette.clampIndex(STORE.getInt("frequency_range",0),5);
    private static volatile boolean frequencyLabels=STORE.getBoolean("frequency_labels",true);
    private static volatile boolean bassDetail=STORE.getBoolean("bass_detail",false);
    private static volatile int labelSize=HeatPalette.clampIndex(STORE.getInt("frequency_label_size",0),3);
    static int labelSize(){return labelSize;}
    static void setLabelSize(int size){labelSize=HeatPalette.clampIndex(size,3);STORE.putInt("frequency_label_size",labelSize);SpectrogramHooks.refresh();}
    static int range(){return frequencyRange;}
    static int range(ClipType type){
        int local=type==ClipType.DEFAULT?0:presetValue(type,"range");
        return local==0?frequencyRange:local-1;
    }
    static void setRange(int value){
        frequencyRange=HeatPalette.clampIndex(value,5);
        STORE.putInt("frequency_range",frequencyRange);
        SpectrogramHooks.refresh();
    }
    private static final Map<Object,FrequencyScale.Mode> LABEL_OVERRIDES=Collections.synchronizedMap(new WeakHashMap<>());
    static FrequencyScale.Mode labelMode(TimelineMap.Source source){
        FrequencyScale.Mode mode=LABEL_OVERRIDES.get(source.audioEvent());
        if(mode!=null)return mode;
        mode=LABEL_OVERRIDES.get(source.layer());
        if(mode!=null)return mode;
        mode=LABEL_OVERRIDES.get(source.event());
        if(mode==null)mode=frequencyLabels?FrequencyScale.Mode.AUTO:FrequencyScale.Mode.HIDE;
        return mode;
    }
    static void setLabelMode(Collection<?> targets,FrequencyScale.Mode mode){
        for(Object target:targets){
            if(mode==null)LABEL_OVERRIDES.remove(target);
            else LABEL_OVERRIDES.put(target,mode);
        }
        SpectrogramHooks.refresh();
    }
    static boolean frequencyLabels(){return frequencyLabels;}
    static void setFrequencyLabels(boolean value){
        frequencyLabels=value;STORE.putBoolean("frequency_labels",value);SpectrogramHooks.refresh();
    }
    static boolean bassDetail(){return bassDetail;}
    static void setBassDetail(boolean value){
        bassDetail=value;STORE.putBoolean("bass_detail",value);SpectrogramHooks.refresh();
    }
    private static final int[] DARKNESS={0,25,50,75,100};
    private static final int[] SENSITIVITY={-12,-6,0,6,12};
    private static volatile int paletteIndex=HeatPalette.clampIndex(STORE.getInt("spectrogram_palette",0),HeatPalette.COUNT);
    private static volatile int darknessIndex=HeatPalette.clampIndex(STORE.getInt("spectrogram_background_darkness",0),DARKNESS.length);
    private static volatile int sensitivityIndex=HeatPalette.clampIndex(STORE.getInt("spectrogram_sensitivity",2),SENSITIVITY.length);
    private static volatile int stereoMode=HeatPalette.clampIndex(STORE.getInt("spectrogram_stereo_mode",0),4);
    private static volatile HeatPalette.Style STYLE=makeStyle();
    static int paletteIndex(){return paletteIndex;}
    static int darknessIndex(){return darknessIndex;}
    static int sensitivityIndex(){return sensitivityIndex;}
    static int stereoMode(){return stereoMode;}
    static int analysisChannel(int nativeChannel){
        return switch(stereoMode){case 0->-2;case 1->0;case 2->1;default->nativeChannel<0?-2:nativeChannel;};
    }
    static HeatPalette.Style style(){return STYLE;}
    private static HeatPalette.Style makeStyle(){return new HeatPalette.Style(paletteIndex,DARKNESS[darknessIndex],SENSITIVITY[sensitivityIndex]);}
    static void setPalette(int value){
        synchronized(ViewOptions.class){paletteIndex=HeatPalette.clampIndex(value,HeatPalette.COUNT);STORE.putInt("spectrogram_palette",paletteIndex);STYLE=makeStyle();}
        SpectrogramHooks.refresh();
    }
    static void setDarkness(int value){
        synchronized(ViewOptions.class){darknessIndex=HeatPalette.clampIndex(value,DARKNESS.length);STORE.putInt("spectrogram_background_darkness",darknessIndex);STYLE=makeStyle();}
        SpectrogramHooks.refresh();
    }
    static void setSensitivity(int value){
        synchronized(ViewOptions.class){sensitivityIndex=HeatPalette.clampIndex(value,SENSITIVITY.length);STORE.putInt("spectrogram_sensitivity",sensitivityIndex);STYLE=makeStyle();}
        SpectrogramHooks.refresh();
    }
    static void setStereoMode(int value){
        stereoMode=HeatPalette.clampIndex(value,4);STORE.putInt("spectrogram_stereo_mode",stereoMode);SpectrogramHooks.refresh();
    }
    static void resetAppearance(){
        synchronized(ViewOptions.class){
            topBar=0;
            STORE.putInt("clip_top_bar",topBar);
            paletteIndex=0;darknessIndex=0;sensitivityIndex=2;stereoMode=0;timeDetail=1;frequencyDetail=1;
            STORE.putInt("spectrogram_palette",paletteIndex);
            STORE.putInt("spectrogram_background_darkness",darknessIndex);
            STORE.putInt("spectrogram_sensitivity",sensitivityIndex);
            STORE.putInt("spectrogram_stereo_mode",stereoMode);
            STORE.putInt("spectrogram_time_detail",timeDetail);
            STORE.putInt("spectrogram_frequency_detail",frequencyDetail);
            frequencyRange=0;frequencyLabels=true;bassDetail=false;
            STORE.putInt("frequency_range",0);
            STORE.putBoolean("frequency_labels",true);
            STORE.putBoolean("bass_detail",false);
            STYLE=makeStyle();
        }
        SpectrogramHooks.refresh();
    }
    // Display-only overrides: no project or audio data changes.
    private static final Map<Object,Boolean> OVERRIDES=Collections.synchronizedMap(new WeakHashMap<>());
    static int defaultMode(){return defaultSpectrum?0:1;}
    static void setDefaultMode(int mode){defaultSpectrum=mode==0;STORE.putBoolean("default_spectrogram",defaultSpectrum);SpectrogramHooks.refresh();}
    static boolean spectrum(Object event){Boolean v=event==null?null:OVERRIDES.get(event);return v==null?defaultSpectrum:v;}
    static void setClipView(Object event,boolean spectrum){if(event!=null)OVERRIDES.put(event,spectrum);SpectrogramHooks.refresh();}
    static boolean hasOverrides(Object event,Collection<?> rulerTargets){
        return OVERRIDES.containsKey(event)||PRESET_OVERRIDES.containsKey(event)||PALETTE_OVERRIDES.containsKey(event)
            ||rulerTargets.stream().anyMatch(LABEL_OVERRIDES::containsKey);
    }
    static void resetOverrides(Object event,Collection<?> rulerTargets){
        OVERRIDES.remove(event);
        PRESET_OVERRIDES.remove(event);
        PALETTE_OVERRIDES.remove(event);
        rulerTargets.forEach(LABEL_OVERRIDES::remove);
        SpectrogramHooks.refresh();
    }
}
