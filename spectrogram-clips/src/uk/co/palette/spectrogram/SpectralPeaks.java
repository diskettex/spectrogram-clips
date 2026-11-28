package uk.co.palette.spectrogram;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Compact eight-to-one maxima, preserving short attacks when many frames share one pixel. */
final class SpectralPeaks {
    private static final int BLOCK=8;
    private final List<byte[][]> tiers=new ArrayList<>();

    SpectralPeaks(byte[][] frames,int bands){
        tiers.add(frames);
        while(frames.length>=BLOCK){
            byte[][] next=new byte[frames.length/BLOCK][bands];
            for(int index=0;index<next.length;index++)
                for(int part=0;part<BLOCK;part++)merge(next[index],frames[index*BLOCK+part]);
            tiers.add(next);
            frames=next;
        }
    }

    void between(int from,int to,byte[] output){
        Arrays.fill(output,(byte)0);
        to=Math.min(to,tiers.getFirst().length);
        for(int offset=Math.max(0,from);offset<to;){
            int size=1,tier=0;
            while(tier+1<tiers.size()&&offset%(size*BLOCK)==0&&size*BLOCK<=to-offset){
                size*=BLOCK;
                tier++;
            }
            merge(output,tiers.get(tier)[offset/size]);
            offset+=size;
        }
    }

    private static void merge(byte[] target,byte[] row){
        for(int band=0;band<target.length;band++)
            if((row[band]&255)>(target[band]&255))target[band]=row[band];
    }
}
