package uk.co.palette.spectrogram;

enum FrequencyRange {
    FULL(20,Double.POSITIVE_INFINITY), BASS(20,250), LOW_MID(20,2000),
    MID(250,4000), HIGH(2000,Double.POSITIVE_INFINITY);

    private final double low,high;
    FrequencyRange(double low,double high){this.low=low;this.high=high;}

    int firstBand(Spectrum spectrum){
        return Math.min(spectrum.bands-1,Math.max(0,(int)Math.floor(index(spectrum,low))));
    }
    int lastBand(Spectrum spectrum){
        return Math.max(firstBand(spectrum)+1,Math.min(spectrum.bands,(int)Math.ceil(index(spectrum,high))));
    }
    double fraction(float rate,double hz){
        double top=Math.min(rate*.5,high);
        if(hz<low||hz>top)return Double.NaN;
        return Math.log(hz/low)/Math.log(top/low);
    }

    static double index(Spectrum spectrum,double hz){
        return spectrum.bands*Math.log(Math.min(spectrum.rate*.5,hz)/Spectrum.MIN_HZ)/Math.log(spectrum.rate/(2.0*Spectrum.MIN_HZ));
    }
}
