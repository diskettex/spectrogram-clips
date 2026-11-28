package uk.co.palette.spectrogram;
import java.io.File;
import java.util.function.IntToDoubleFunction;
/** Visible screen columns can belong to different clips/loop segments of one source lane. */
final class TimelineMap {
    // Position in the same timeline coordinate system as the native painter.
    static double audioEventOrigin(double start,double offset,double eventStart,double layerOffset){
        return start-offset+eventStart+Math.max(0,-layerOffset);
    }

    record Projection(double zero,double one) {}
    record Bounds(long left,int width,Projection projection) {
        Bounds(long left,int width){this(left,width,null);}
        static Bounds projected(double start,double end,Projection projection){
            if(!Double.isFinite(start)||!Double.isFinite(end)||end<=start)return null;
            long left=Math.round(start);
            int width=(int)Math.clamp(Math.round(end)-left,0,Integer.MAX_VALUE);
            return width>0?new Bounds(left,width,projection):null;
        }
    }
    record Source(File file,int channel,Object event,FadeEnvelope envelope,boolean supported,int tint,ClipType.Region region,int onsets,AnalysisCache.Audio audio,Object layer,Object audioEvent,Bounds bounds) {
        Source(File file,int channel,Object event,FadeEnvelope envelope,boolean supported){this(file,channel,event,envelope,supported,-1);}
        Source(File file,int channel,Object event,FadeEnvelope envelope,boolean supported,int tint){this(file,channel,event,envelope,supported,tint,ClipType.Region.WHOLE);}
        Source(File file,int channel,Object event,FadeEnvelope envelope,boolean supported,int tint,ClipType.Region region){this(file,channel,event,envelope,supported,tint,region,-1);}
        Source(File file,int channel,Object event,FadeEnvelope envelope,boolean supported,int tint,ClipType.Region region,int onsets){this(file,channel,event,envelope,supported,tint,region,onsets,null,null,null);}
        Source(File file,int channel,Object event,FadeEnvelope envelope,boolean supported,int tint,ClipType.Region region,int onsets,Object layer,Object audioEvent,Bounds bounds){this(file,channel,event,envelope,supported,tint,region,onsets,new AnalysisCache.Audio(file,channel,file.lastModified(),file.length()),layer,audioEvent,bounds);}
        Source(File file,int channel,Object event){this(file,channel,event,null,true);}
    }
    final Source[] sources;
    final double[] times, spans;
    TimelineMap(int width){sources=new Source[width];times=new double[width];spans=new double[width];}
    TimelineMap slice(int from,int to){
        var slice=new TimelineMap(to-from);
        System.arraycopy(sources,from,slice.sources,0,to-from);
        System.arraycopy(times,from,slice.times,0,to-from);
        System.arraycopy(spans,from,slice.spans,0,to-from);
        return slice;
    }
    boolean sameAudioAt(TimelineMap previous,int column){
        Source current=sources[column],old=previous.sources[column];
        if(current==null||old==null||!current.audio().equals(old.audio()))return false;
        // A native edit preview can substitute a temporary clip object. Its
        // file, displayed clip bounds and source coordinates still identify it.
        if(current.bounds()!=null){
            if(!current.bounds().equals(old.bounds()))return false;
        }else if(old.bounds()!=null||current.event()!=old.event())return false;
        return Math.abs(times[column]-previous.times[column])<=1e-9
            &&Math.abs(spans[column]-previous.spans[column])<=1e-9;
    }
    void add(long origin,long left,long columns,int steps,double start,IntToDoubleFunction offsets,Source source){
        long first=Math.max(0,origin-left),last=Math.min(columns,origin+sources.length-left);
        for(long col=first;col<last;col++){
            long index=col*steps+steps/2;
            if(index<0||index>=Integer.MAX_VALUE)continue;
            double a=offsets.applyAsDouble((int)(col*steps)),b=offsets.applyAsDouble((int)((col+1)*steps));
            double t=start+(offsets.applyAsDouble((int)index)+offsets.applyAsDouble((int)index+1))*.5;
            int dest=(int)(left-origin+col);
            if(Double.isFinite(t)){sources[dest]=source;times[dest]=t;spans[dest]=Math.abs(b-a);}
        }
    }
}
