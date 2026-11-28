package uk.co.palette.spectrogram;

import java.io.File;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Independent, bounded source/variant caches. Pending work is never an LRU victim. */
final class AnalysisCache implements AutoCloseable {
    record Audio(File file, int channel, long modified, long length) {}
    private record Input(File file,long modified,long length) {
        Input(Audio audio){this(audio.file.getAbsoluteFile().toPath().normalize().toFile(),audio.modified,audio.length);}
    }
    private record Classification(Audio audio,ClipType.Region region,int onsets) {}
    private record Key(Audio audio, FadeEnvelope envelope, Spectrum.Resolution resolution,int tile) {}
    private record Original(Audio audio, Spectrum.Resolution resolution,int tile) {}
    private record ClipSource(File file,Object event,int channel,int tile) {}
    private record Slot(Audio audio, Object event, Object mapping,int tile) {}
    private record Mapping(double slope,double intercept,double layerOffset,double eventOffset) {}
    private record Display(Key key, Spectrum spectrum) {}
    private final Map<Original,Spectrum> originals = lru();
    private final Map<Key,Spectrum> variants = lru();
    private final Map<Slot,Display> displayed = lru();
    private final Map<ClipSource,Spectrum> lastClip = lru();
    private final Map<Slot,Key> desired = lru();
    private final Set<Key> pending = new HashSet<>(), errors = new HashSet<>();
    private final Map<Input,Spectrum.Pcm> pcm = lru();
    private final Map<Key,Spectrum> previews = lru();
    private final Map<Classification,ClipType> types = lru();
    private final Set<Classification> classifying = new HashSet<>();
    private final Object[] sourceLocks = new Object[32];
    private final Object[] baseLocks = new Object[32];
    private final SpectrumDiskCache disk;
    private final boolean previewEnabled;
    private final Runnable repaint;
    private final Consumer<String> log;
    private final ForkJoinPool worker;
    private final Deque<Runnable> jobs=new ArrayDeque<>();
    private final int maxSourceJobs=Math.max(1,Math.min(4,(int)(Runtime.getRuntime().maxMemory()/(640L<<20))));
    private int running;
    private boolean closing;
    private static final long SOURCE_BUDGET=Math.min(384L<<20,Runtime.getRuntime().maxMemory()/8);
    private static final long VARIANT_BUDGET=Math.min(192L<<20,Runtime.getRuntime().maxMemory()/16);
    private static final int QUEUE_LIMIT=24;
    private long reads,analyses;
    private boolean held;

    AnalysisCache(Runnable repaint,Consumer<String> log){this(repaint,log,null,1,false);}
    AnalysisCache(Runnable repaint,Consumer<String> log,Path directory,int workers,boolean preview){
        this.repaint=repaint;
        this.log=log;
        disk=directory==null?null:new SpectrumDiskCache(directory);
        previewEnabled=preview;
        Arrays.setAll(sourceLocks,i->new Object());
        Arrays.setAll(baseLocks,i->new Object());
        worker=new ForkJoinPool(workers,pool->{
            var thread=ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
            thread.setName("Palette spectrogram "+thread.getPoolIndex());
            thread.setPriority(Thread.NORM_PRIORITY-1);
            return thread;
        },null,true);
    }
    synchronized void workers(int count){worker.setParallelism(count);startJobs();}
    private void enqueue(Runnable job){
        if(closing)throw new RejectedExecutionException();
        jobs.addLast(job);
        startJobs();
    }
    private void startJobs(){
        while(!closing&&running<Math.min(maxSourceJobs,worker.getParallelism())&&!jobs.isEmpty()){
            Runnable next=jobs.removeFirst();
            running++;
            worker.execute(()->{
                try{next.run();}
                finally{synchronized(this){running--;startJobs();}}
            });
        }
    }
    private static <K,V> Map<K,V> lru(){return new LinkedHashMap<>(16,.75f,true);}
    private static void trim(Map<?,?> map,int max){while(map.size()>max)map.remove(map.keySet().iterator().next());}
    private static <K> void trimSpectra(Map<K,Spectrum> map,int max,long budget){
        long bytes=0;for(Spectrum spectrum:map.values())bytes+=spectrum.retainedBytes();
        while(map.size()>1&&(map.size()>max||bytes>budget)){
            K key=map.keySet().iterator().next();bytes-=map.remove(key).retainedBytes();
        }
    }
    private void trimDisplays(){
        long bytes=0;for(Display d:displayed.values())bytes+=d.spectrum.retainedBytes();
        while(displayed.size()>1&&(displayed.size()>512||bytes>VARIANT_BUDGET)){
            Slot slot=displayed.keySet().iterator().next();bytes-=displayed.remove(slot).spectrum.retainedBytes();
        }
    }
    private Spectrum completed(Key key){
        Spectrum result=key.envelope==null?originals.get(new Original(key.audio,key.resolution,key.tile)):variants.get(key);
        return result==null?null:result.displayOnly();
    }
    synchronized void hold(boolean value){held=value;}
    private boolean settling(Audio audio,int tile){
        return pending.stream().anyMatch(k->k.tile==tile&&k.audio.file.equals(audio.file));
    }
    synchronized long[] counts(){return new long[]{reads,analyses,pending.size()+classifying.size()};}
    synchronized Spectrum request(Audio audio,Object event,FadeEnvelope envelope,boolean supported){
        return request(audio,event,envelope,supported,Spectrum.Resolution.DEFAULT);
    }
    synchronized Spectrum request(Audio audio,Object event,FadeEnvelope envelope,boolean supported,Spectrum.Resolution resolution){
        return request(audio,event,envelope,supported,resolution,Spectrum.WHOLE);
    }
    synchronized Spectrum request(Audio audio,Object event,FadeEnvelope envelope,boolean supported,Spectrum.Resolution resolution,int tile){
        Object mapping=envelope==null?null:new Mapping(envelope.slope(),envelope.intercept(),envelope.layerOffset(),envelope.eventOffset());
        Slot slot=new Slot(audio,event,mapping,tile);
        Display previous=displayed.get(slot);
        // Auto-height can switch a collapsed mono view to two stereo lanes.
        // Keep its completed mix visible while those lanes are first prepared.
        if(previous==null&&audio.channel>=0){
            Audio mix=new Audio(audio.file,-2,audio.modified,audio.length);
            previous=displayed.get(new Slot(mix,event,mapping,tile));
            if(previous==null)previous=displayed.get(new Slot(new Audio(audio.file,-1,audio.modified,audio.length),event,mapping,tile));
            if(previous!=null){displayed.put(slot,previous);trimDisplays();}
        }
        ClipSource clip=new ClipSource(audio.file,event,audio.channel,tile);
        Spectrum retained=previous==null?null:previous.spectrum;
        if(retained==null && event!=null){
            retained=lastClip.get(clip);
            if(retained==null)retained=lastClip.get(new ClipSource(audio.file,event,-2,tile));
            if(retained==null && audio.channel==-2)retained=lastClip.get(new ClipSource(audio.file,event,0,tile));
            if(retained==null && audio.channel==-2)retained=lastClip.get(new ClipSource(audio.file,event,1,tile));
        }
        // A source without a supported gain/fade mapping can still show its raw spectrum.
        // If this clip has already rendered, keep its last known result instead.
        if(!supported&&retained!=null)return retained;
        Key key=new Key(audio,supported?FadeEnvelope.canonical(envelope):null,resolution,tile);
        desired.put(slot,key);trim(desired,512);
        if(previous!=null&&previous.key.equals(key))return previous.spectrum;
        Spectrum ready=completed(key);
        if(held&&retained!=null)return retained;
        if(ready!=null&&retained!=null&&settling(audio,tile))return retained;
        if(ready!=null){
            displayed.put(slot,new Display(key,ready));trimDisplays();
            if(event!=null){
                lastClip.put(clip,ready);
                trimSpectra(lastClip,512,VARIANT_BUDGET);
            }
            return ready;
        }
        if(retained==null)retained=previews.get(key);
        if(retained==null&&tile>=0){
            retained=completed(new Key(audio,key.envelope,Spectrum.OVERVIEW_RESOLUTION,Spectrum.OVERVIEW));
            if(retained==null)retained=lastClip.get(new ClipSource(audio.file,event,audio.channel,Spectrum.OVERVIEW));
        }
        if(held)return retained;
        if(pending.size()+classifying.size()<QUEUE_LIMIT&&!pending.contains(key)&&!errors.contains(key)){
            pending.add(key);
            try{enqueue(()->analyse(key));}
            catch(RejectedExecutionException ex){pending.remove(key);}
        }
        return retained;
    }
    synchronized Spectrum retained(Audio audio,Object event,int tile){
        Spectrum previous=lastClip.get(new ClipSource(audio.file,event,audio.channel,tile));
        return previous!=null?previous:lastClip.get(new ClipSource(audio.file,event,audio.channel,Spectrum.OVERVIEW));
    }
    synchronized ClipType knownType(Audio audio,ClipType.Region region,int onsets){
        return types.get(new Classification(new Audio(audio.file,-2,audio.modified,audio.length),region,onsets));
    }

    synchronized ClipType classify(Audio audio,ClipType.Region region){
        return classify(audio,region,-1);
    }
    synchronized ClipType classify(Audio audio,ClipType.Region region,int onsets){
        Audio source=new Audio(audio.file,-2,audio.modified,audio.length);
        var task=new Classification(source,region,onsets);
        ClipType cached=types.get(task);
        if(cached!=null||held||pending.size()+classifying.size()>=QUEUE_LIMIT)return cached;
        if(classifying.add(task)){
            try{enqueue(()->classify(task));}
            catch(RejectedExecutionException ex){classifying.remove(task);}
        }
        return null;
    }

    private void classify(Classification task){
        ClipType type=ClipType.DEFAULT;
        long start=System.nanoTime();
        try{
            ClipType saved=disk==null?null:disk.type(task.audio,task.region,task.onsets);
            if(saved!=null)type=saved;
            else{
                type=ClipType.detect(loadPcm(task.audio),task.region,task.onsets);
                if(disk!=null&&valid(task.audio))disk.saveType(task.audio,task.region,task.onsets,type);
            }
            log.accept("Clip preset type="+type+" cached="+(saved!=null)+" ms="+millis(start));
        }catch(Exception ex){log.accept("Clip classification unavailable: "+ex.getMessage());}
        finally{
            synchronized(this){classifying.remove(task);types.put(task,type);trim(types,512);}
            repaint.run();
        }
    }

    private static long millis(long start){return (System.nanoTime()-start)/1_000_000;}
    private static boolean valid(Audio audio){
        return audio.modified==audio.file.lastModified()&&audio.length==audio.file.length();
    }
    private Spectrum.Pcm loadPcm(Audio audio)throws Exception{
        Input input=new Input(audio);
        synchronized(sourceLocks[(input.hashCode()&Integer.MAX_VALUE)%sourceLocks.length]){
            Spectrum.Pcm data;
            synchronized(this){data=pcm.get(input);}
            if(data!=null)return data;
            long start=System.nanoTime();
            data=Spectrum.decode(input.file);
            if(!valid(audio))throw new java.io.IOException("Source changed during decoding");
            long count;
            synchronized(this){
                count=++reads;
                pcm.put(input,data);
                long bytes=0;
                for(var entry:pcm.values())bytes+=entry.bytes();
                while(pcm.size()>1&&(pcm.size()>8||bytes>SOURCE_BUDGET))
                    bytes-=pcm.remove(pcm.keySet().iterator().next()).bytes();
            }
            log.accept("PCM decoded #"+count+" ms="+millis(start)+" file="+input.file.getName());
            return data;
        }
    }

    private void preview(Key key,Spectrum.Pcm data){
        if(!previewEnabled||data.left().length<8*data.rate())return;
        synchronized(this){
            if(!desired.containsValue(key)||held||previews.containsKey(key))return;
            // Retain completed detail through settings changes.
            if(desired.entrySet().stream().noneMatch(e->e.getValue().equals(key)&&!displayed.containsKey(e.getKey())))return;
        }
        long start=System.nanoTime();
        Spectrum preview=data.spectrum(key.audio.channel,new Spectrum.Resolution(0,0),true,key.envelope).displayOnly();
        synchronized(this){previews.put(key,preview);trimSpectra(previews,32,16L<<20);}
        log.accept("Spectrum preview ms="+millis(start));
        repaint.run();
    }

    private Spectrum base(Key key,Original original)throws Exception{
        synchronized(baseLocks[(original.hashCode()&Integer.MAX_VALUE)%baseLocks.length]){
            Spectrum base;
            synchronized(this){base=originals.get(original);}
            if(base!=null&&(key.envelope==null||base.hasSamples()))return base;
            Spectrum.Pcm data=loadPcm(key.audio);
            preview(key,data);
            long start=System.nanoTime();
            base=data.spectrum(key.audio.channel,key.resolution,false,null);
            synchronized(this){originals.put(original,base);trimSpectra(originals,512,SOURCE_BUDGET);}
            log.accept("Base FFT ms="+millis(start)+" channel="+key.audio.channel+" file="+key.audio.file.getName());
            return base;
        }
    }

    private void analyse(Key key){
        boolean fromDisk=false;
        Spectrum completed=null;
        try{
            synchronized(this){if(held||!desired.containsValue(key))return;}
            Original original=new Original(key.audio,key.resolution,key.tile);
            long start=System.nanoTime();
            Spectrum result=disk==null?null:disk.load(key.audio,key.envelope,key.resolution,key.tile);
            fromDisk=result!=null;
            if(fromDisk){
                log.accept("Spectrum disk hit ms="+millis(start)+" file="+key.audio.file.getName());
            }else if(key.tile!=Spectrum.WHOLE){
                Spectrum.Pcm data=loadPcm(key.audio);
                start=System.nanoTime();
                result=data.spectrum(key.audio.channel,key.resolution,key.tile==Spectrum.OVERVIEW,key.envelope,key.tile);
                log.accept("Spectrum "+(key.tile==Spectrum.OVERVIEW?"overview":"tile "+key.tile)
                    +" frames="+result.levels.length+" ms="+millis(start));
            }else{
                Spectrum base=base(key,original);
                synchronized(this){if(held||!desired.containsValue(key))return;}
                start=System.nanoTime();
                result=key.envelope==null?base:base.faded(key.envelope);
                if(key.envelope!=null)log.accept("Fade FFT ms="+millis(start)+" file="+key.audio.file.getName());
            }
            if(!valid(key.audio))throw new java.io.IOException("File changed during analysis");
            result.displayOnly().peaks();
            long readCount,fadeCount;
            synchronized(this){
                if(key.envelope==null){
                    Spectrum existing=originals.get(original);
                    if(existing==null||!existing.hasSamples()){
                        originals.put(original,result);
                        trimSpectra(originals,512,SOURCE_BUDGET);
                    }
                }else{
                    if(!fromDisk)analyses++;
                    variants.put(key,result);
                    trimSpectra(variants,512,VARIANT_BUDGET);
                }
                readCount=reads;fadeCount=analyses;
            }
            completed=result;
            log.accept("Analysis ready fade="+(key.envelope!=null)+" reads="+readCount+" fades="+fadeCount+" channel="+key.audio.channel);
        }catch(Exception ex){
            synchronized(this){errors.add(key);if(errors.size()>64)errors.clear();}
            log.accept("Spectrogram unavailable (display retained): "+ex.getMessage());
        }finally{
            boolean publish;
            synchronized(this){
                pending.remove(key);previews.remove(key);
                publish=!settling(key.audio,key.tile);
            }
            if(publish)repaint.run();
        }
        if(completed!=null&&disk!=null&&!fromDisk)disk.save(key.audio,key.envelope,completed,key.tile);
    }
    public void close(){
        synchronized(this){closing=true;jobs.clear();worker.shutdown();}
        try{if(!worker.awaitTermination(5,TimeUnit.SECONDS))worker.shutdownNow();}
        catch(InterruptedException ex){worker.shutdownNow();Thread.currentThread().interrupt();}
    }
}
