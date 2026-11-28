package uk.co.palette.spectrogram;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/** Bounded, optional store of completed analysis. PCM is never written. */
final class SpectrumDiskCache {
    private static final int MAGIC=0x53504336;
    private static final long MAX_BYTES=512L<<20;
    private final Path directory;
    private long remainingBytes;
    private int remainingFiles;
    private long lastScanNanos;
    SpectrumDiskCache(Path directory){this.directory=directory;}

    private Path path(AnalysisCache.Audio audio,Object settings){
        try{
            String identity=audio.file().getAbsoluteFile().toPath().normalize()+"\n"
                +audio.modified()+":"+audio.length()+":"+audio.channel()+"\n"+settings;
            var hash=MessageDigest.getInstance("SHA-256");
            return directory.resolve(HexFormat.of().formatHex(hash.digest(identity.getBytes(StandardCharsets.UTF_8)))+".spec");
        }catch(NoSuchAlgorithmException ex){throw new AssertionError(ex);}
    }
    Spectrum load(AnalysisCache.Audio audio,FadeEnvelope envelope,Spectrum.Resolution resolution,int tile){
        Path path=path(audio,new AnalysisKey(envelope,resolution,tile));
        try(var in=new DataInputStream(new InflaterInputStream(new BufferedInputStream(Files.newInputStream(path))))){
            if(in.readInt()!=MAGIC)return null;
            float rate=in.readFloat();
            int count=in.readInt(),hop=in.readInt(),samples=in.readInt();
            if(!Float.isFinite(rate)||rate<8000||rate>192000||!Spectrum.frameCountAllowed(samples,rate)
                ||hop!=(tile==Spectrum.OVERVIEW?Spectrum.overviewHop(samples):resolution.hop(samples)))return null;
            int first=in.readInt();
            int total=(samples+hop-1)/hop;
            if(tile==Spectrum.OVERVIEW&&samples>0)total++;
            int expectedFirst=tile<0?0:Math.min(total,Spectrum.firstTileFrame(tile,rate,hop));
            int expectedLast=tile<0?total:Spectrum.lastTileFrame(tile,rate,hop,total);
            if(first!=expectedFirst||count!=expectedLast-first||count<0)return null;
            byte[][] levels=new byte[count][resolution.bands()];
            for(byte[] row:levels)in.readFully(row);
            if(in.read()!=-1)return null;
            touch(path);
            return new Spectrum(rate,levels,samples/(double)rate,null,resolution,hop,first);
        }catch(IOException|SecurityException ex){return null;}
    }
    void save(AnalysisCache.Audio audio,FadeEnvelope envelope,Spectrum spectrum,int tile){
        write(path(audio,new AnalysisKey(envelope,spectrum.resolution,tile)),out->{
            out.writeInt(MAGIC);
            out.writeFloat(spectrum.rate);
            out.writeInt(spectrum.levels.length);
            out.writeInt(spectrum.hop);
            out.writeInt((int)Math.round(spectrum.rate*spectrum.duration));
            out.writeInt(spectrum.firstFrame);
            for(byte[] row:spectrum.levels)out.write(row);
        });
    }
    ClipType type(AnalysisCache.Audio audio,ClipType.Region region,int onsets){
        Path path=path(audio,new ClipKey(region,onsets));
        try(var in=new DataInputStream(new InflaterInputStream(new BufferedInputStream(Files.newInputStream(path))))){
            int type=in.readUnsignedByte();
            if(type>=ClipType.values().length||in.read()!=-1)return null;
            touch(path);
            return ClipType.values()[type];
        }catch(IOException|SecurityException ex){return null;}
    }
    void saveType(AnalysisCache.Audio audio,ClipType.Region region,int onsets,ClipType type){
        write(path(audio,new ClipKey(region,onsets)),out->out.writeByte(type.ordinal()));
    }
    private record ClipKey(ClipType.Region region,int onsets) {}
    private record AnalysisKey(FadeEnvelope envelope,Spectrum.Resolution resolution,int tile) {}
    private interface Writer {void write(DataOutputStream out)throws IOException;}
    private void write(Path path,Writer writer){
        Path temp=null;
        try{
            Files.createDirectories(directory);
            temp=Files.createTempFile(directory,"pending-",".tmp");
            var deflater=new java.util.zip.Deflater(java.util.zip.Deflater.BEST_SPEED);
            try(var out=new DataOutputStream(new DeflaterOutputStream(new BufferedOutputStream(Files.newOutputStream(temp)),deflater))){
                writer.write(out);
            }finally{deflater.end();}
            publish(temp,path);
        }catch(IOException|SecurityException ignored){
            // A missing or unwritable cache never blocks a visible render.
        }finally{
            if(temp!=null)try{Files.deleteIfExists(temp);}catch(IOException|SecurityException ignored){}
        }
    }
    private static void touch(Path path){
        try{Files.setLastModifiedTime(path,java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));}
        catch(IOException|SecurityException ignored){}
    }
    private synchronized void publish(Path temp,Path path)throws IOException{
        long size=Files.size(temp);
        Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        // Charge replacements as new entries. This can trigger an early scan, never a late one.
        remainingBytes-=size;
        remainingFiles--;
        long now=System.nanoTime();
        if(remainingBytes>=0 && remainingFiles>=0 && now-lastScanNanos<60_000_000_000L)return;
        trim();
        lastScanNanos=now;
    }
    private void trim()throws IOException{
        record Entry(Path path,long time,long size){}
        List<Entry> entries=new ArrayList<>();
        long bytes=0;
        try(var files=Files.newDirectoryStream(directory,"*.spec")){
            for(Path path:files){
                try{
                    var a=Files.readAttributes(path,java.nio.file.attribute.BasicFileAttributes.class);
                    if(a.isRegularFile()){entries.add(new Entry(path,a.lastModifiedTime().toMillis(),a.size()));bytes+=a.size();}
                }catch(NoSuchFileException ignored){}
            }
        }
        if(bytes>MAX_BYTES||entries.size()>4096)entries.sort(Comparator.comparingLong(Entry::time));
        int count=entries.size();
        for(Entry entry:entries){
            if(bytes<=MAX_BYTES&&count<=4096)break;
            Files.deleteIfExists(entry.path);
            bytes-=entry.size;
            count--;
        }
        remainingBytes=MAX_BYTES-bytes;
        remainingFiles=4096-count;
    }
}
