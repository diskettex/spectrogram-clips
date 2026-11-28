package uk.co.palette.spectrogram;

/** Classifies the display needs of a source region from its short-time energy envelope. */
enum ClipType {
    DEFAULT, TRANSIENT, RHYTHMIC, SUSTAINED;

    String heading(){
        return switch(this){
            case TRANSIENT -> "Transient · hits and kicks";
            case RHYTHMIC -> "Rhythmic · loops and breaks";
            case SUSTAINED -> "Sustained · pads and ambience";
            case DEFAULT -> "Default";
        };
    }

    record Region(long fromMillis,long toMillis) {
        static final Region WHOLE=new Region(0,Long.MAX_VALUE);
        static Region between(double a,double b){
            if(!Double.isFinite(a)||!Double.isFinite(b)||Math.abs(a-b)<.001)return WHOLE;
            return new Region(Math.max(0,Math.round(Math.min(a,b)*1000)),
                Math.max(1,Math.round(Math.max(a,b)*1000)));
        }
    }

    static ClipType detect(Spectrum.Pcm pcm,Region region){return detect(pcm,region,-1);}
    static ClipType detect(Spectrum.Pcm pcm,Region region,int onsets){
        int limit=pcm.left().length;
        int from=(int)Math.min(limit,region.fromMillis*(double)pcm.rate()/1000);
        int to=(int)Math.min(limit,region.toMillis*(double)pcm.rate()/1000);
        int hop=Math.max(1,Math.round(pcm.rate()*.010f));
        int frames=(to-from+hop-1)/hop;
        if(frames<3)return DEFAULT;
        double[] energy=new double[frames];
        double peak=0;
        for(int frame=0;frame<frames;frame++){
            int start=from+frame*hop,end=Math.min(to,start+hop);
            double sum=0;
            // A small stride keeps classification cheaper than decoding or FFT.
            for(int i=start;i<end;i+=4){
                double left=pcm.left()[i],right=pcm.right()==null?left:pcm.right()[i];
                sum+=(left*left+right*right)*.5;
            }
            energy[frame]=Math.sqrt(sum/((end-start+3)/4));
            peak=Math.max(peak,energy[frame]);
        }
        if(peak<.001)return DEFAULT;
        int attacks=0,last=-20,active=0,first=-1,aboveQuiet=0,longRun=0,run=0;
        for(int i=0;i<frames;i++){
            double e=energy[i],previous=i==0?0:energy[i-1];
            double baseline=i<3?0:Math.min(previous,energy[i-3]);
            if(e>=peak*.08){if(first<0)first=i;aboveQuiet++;} 
            if(e>=peak*.20){active++;longRun=Math.max(longRun,++run);}else run=0;
            if(i-last>=8&&e>=peak*.18&&e-previous>=peak*.055&&e>baseline*2.5){
                attacks++;last=i;
            }
        }
        int effective=frames-Math.max(0,first);
        if(attacks>=3&&attacks*100.0/effective>=.7)return RHYTHMIC;
        if(onsets>=3&&attacks>=2&&aboveQuiet<frames*.65&&onsets*100.0/effective>=.7)return RHYTHMIC;
        if(attacks==1&&effective<=225&&active<effective*.75&&longRun<60)return TRANSIENT;
        if(frames>=40&&aboveQuiet>=frames*.65&&attacks<=Math.max(1,frames/300))return SUSTAINED;
        return DEFAULT;
    }
}
