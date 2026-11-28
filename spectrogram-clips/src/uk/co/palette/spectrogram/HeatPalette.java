package uk.co.palette.spectrogram;

/** Pure display palette and appearance mapping for stored spectrogram levels. */
public final class HeatPalette {
    public static final int WARM = 0, COOL = 1, PURPLE = 2, GRAYSCALE = 3, TRACK = 4, GOLD = 5, GREEN = 6, YELLOW = 7;
    private static final String[] NAMES = {"Warm","Cool","Purple","Grayscale","Track colour","Gold","Green","Yellow"};
    static final int COUNT = NAMES.length;
    static String[] names(){return NAMES.clone();}
    private static final int[][] STOPS = {
        {0x202023,0x242038,0x351451,0x751838,0xc52b15,0xf77112,0xffcd27,0xffffbd},
        {0x111720,0x193563,0x22579b,0x237cc0,0x2aa2d6,0x48c4e6,0x98e0ef,0xe8f9ff},
        {0x181222,0x321d50,0x532778,0x7839a5,0xa050c5,0xc675e1,0xe4a5f4,0xffe6ff},
        {0x101010,0x252525,0x3a3a3a,0x555555,0x777777,0xa0a0a0,0xcdcdcd,0xffffff},
        {}, // Track colour is generated from the current track tint.
        {0x1b170f,0x382c10,0x624710,0x946810,0xc39214,0xe6b727,0xf6d75b,0xfff4bb},
        {0x111c15,0x193d27,0x245b35,0x307943,0x439a51,0x67be66,0x9fdd92,0xe4f8be},
        {0x18190e,0x333512,0x55591a,0x7b8120,0xa8ad23,0xd6dd28,0xf3fa46,0xfdffbf}
    };
    public static final Style DEFAULT_STYLE = new Style(WARM, 0, 0);

    /** Palette index, background darkness percent, and sensitivity offset in dB. */
    public record Style(int palette, int darkness, int sensitivity) {
        public Style {
            palette = clampIndex(palette, COUNT);
            darkness = Math.max(0, Math.min(100, darkness));
            sensitivity = Math.max(-12, Math.min(12, sensitivity));
        }
    }

    static int clampIndex(int value, int optionCount) {
        return Math.max(0, Math.min(Math.max(0, optionCount - 1), value));
    }

    /** Retains the original warm palette and mapping exactly. */
    public static int rgb(int value) { return rgb(value, DEFAULT_STYLE); }

    public static int rgb(int value, Style style) { return rgb(value,style,-1); }

    static int rgb(int value, Style style, int trackRgb) {
        Style selected = style == null ? DEFAULT_STYLE : style;
        if(selected.palette==TRACK && trackRgb>=0){
            int sample=Math.max(0,Math.min(255,value));
            int background=darken(0x19191d,selected.darkness);
            if(sample==0)return background;
            double level=Math.max(0,Math.min(1,sample/255.0+selected.sensitivity/80.0));
            // Lift dark track colours enough to make mid-level energy readable.
            double luminance=.2126*((trackRgb>>16)&255)+.7152*((trackRgb>>8)&255)+.0722*(trackRgb&255);
            int tint=mix(trackRgb,0xffffff,Math.max(0,(105-luminance)/(255-luminance+1)));
            return level<.72?mix(background,tint,Math.pow(level/.72,1.35))
                :mix(tint,0xf5faff,(level-.72)/.28);
        }
        int[] stops = STOPS[selected.palette==TRACK?WARM:selected.palette];
        int sample = Math.max(0, Math.min(255, value));
        if (sample == 0) return darken(stops[0], selected.darkness);
        double level = sample / 255.0;
        if (selected.sensitivity != 0) level = Math.max(0, Math.min(1, level + selected.sensitivity / 80.0));
        double p = level * level * (stops.length - 1);
        int i = Math.min(stops.length - 2, (int)p);
        double f = p - i;
        int low = i == 0 ? darken(stops[0], selected.darkness) : stops[i];
        return mix(low,stops[i + 1],f);
    }

    private static int mix(int low,int high,double f){
        int result = 0;
        for (int shift = 0; shift <= 16; shift += 8)
            result |= (int)Math.round(((low >> shift) & 255) * (1 - f) + ((high >> shift) & 255) * f) << shift;
        return result;
    }

    private static int darken(int color, int percent) {
        if (percent == 0) return color;
        double scale = (100 - percent) / 100.0;
        int result = 0;
        for (int shift = 0; shift <= 16; shift += 8)
            result |= (int)Math.round(((color >> shift) & 255) * scale) << shift;
        return result;
    }

    private HeatPalette() {}
}
