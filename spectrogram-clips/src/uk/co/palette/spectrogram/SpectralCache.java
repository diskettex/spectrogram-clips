package uk.co.palette.spectrogram;

import java.nio.file.Path;

/** UI adapter. Only scalar analysis parameters are passed to workers. */
final class SpectralCache {
    private static final AnalysisCache CACHE=new AnalysisCache(SpectrogramHooks::analysisReady,SpectrogramHooks::log,
        Path.of(System.getProperty("user.home"),"Library","Caches","Palette","BitwigSpectrogram","v5"),
        ViewOptions.workerCount(),true);

    static Spectrum request(TimelineMap.Source source,int tile){
        ClipType type=type(source,true);
        // Overview resolution is independent of the detected type. Queue it on the first paint.
        if(type==null && tile!=Spectrum.OVERVIEW)return CACHE.retained(source.audio(),source.event(),tile);
        Spectrum.Resolution resolution=tile==Spectrum.OVERVIEW?Spectrum.OVERVIEW_RESOLUTION:ViewOptions.resolution(type);
        return CACHE.request(source.audio(),source.event(),source.envelope(),source.supported(),resolution,tile);
    }
    static Spectrum retained(TimelineMap.Source source,int tile){
        return CACHE.retained(source.audio(),source.event(),tile);
    }
    private static ClipType type(TimelineMap.Source source,boolean request){
        int preset=ViewOptions.clipPreset(source.event());
        if(preset>=0)return ClipType.values()[preset];
        return request?CACHE.classify(source.audio(),source.region(),source.onsets())
            :CACHE.knownType(source.audio(),source.region(),source.onsets());
    }
    static int palette(TimelineMap.Source source){
        ClipType type=type(source,false);
        return ViewOptions.clipPalette(source.event(),type==null?ClipType.DEFAULT:type);
    }
    static int range(TimelineMap.Source source){
        ClipType type=type(source,false);
        return ViewOptions.range(type==null?ClipType.DEFAULT:type);
    }
    static void workers(int count){CACHE.workers(count);}
    static void hold(boolean value){CACHE.hold(value);}
    static long[] counts(){return CACHE.counts();}
}
