package uk.co.palette.spectrogram;

public final class HeatPaletteTest {
    private static final int[] OLD_WARM = {0x202023,0x242038,0x351451,0x751838,
        0xc52b15,0xf77112,0xffcd27,0xffffbd};

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static int originalWarm(int value) {
        double level = Math.max(0, Math.min(255, value)) / 255.0;
        double p = level * level * (OLD_WARM.length - 1);
        int i = Math.min(OLD_WARM.length - 2, (int)p);
        double f = p - i;
        int result = 0;
        for (int shift = 0; shift <= 16; shift += 8)
            result |= (int)Math.round(((OLD_WARM[i] >> shift) & 255) * (1 - f)
                + ((OLD_WARM[i + 1] >> shift) & 255) * f) << shift;
        return result;
    }

    public static void main(String[] args) {
        for (int value = -16; value <= 271; value++) {
            int expected = originalWarm(value);
            check(HeatPalette.rgb(value) == expected, "Default warm output changed at " + value);
            check(HeatPalette.rgb(value, HeatPalette.DEFAULT_STYLE) == expected,
                "Default style output changed at " + value);
        }
        check(HeatPalette.clampIndex(-4, 4) == 0 && HeatPalette.clampIndex(99, 4) == 3,
            "Palette persistence index was not clamped");
        check(HeatPalette.clampIndex(-4, 5) == 0 && HeatPalette.clampIndex(99, 5) == 4,
            "Appearance choice index was not clamped");
        check(new HeatPalette.Style(-1, -50, -20).equals(new HeatPalette.Style(0, 0, -12)),
            "Style lower bounds were not normalized");
        check(new HeatPalette.Style(99, 150, 20).equals(new HeatPalette.Style(HeatPalette.YELLOW, 100, 12)),
            "Style upper bounds were not normalized");

        for (int palette = 0; palette < HeatPalette.COUNT; palette++) {
            int background = HeatPalette.rgb(0, new HeatPalette.Style(palette, 25, 0));
            check(background == HeatPalette.rgb(0, new HeatPalette.Style(palette, 25, 12)),
                "Sensitivity changed the zero-level background");
            for (int value = -8; value <= 263; value++) {
                int rgb = HeatPalette.rgb(value, new HeatPalette.Style(palette, 75, -6));
                check(rgb >= 0 && rgb <= 0xffffff, "Palette emitted a value outside RGB bounds");
            }
        }
        check(HeatPalette.rgb(0, new HeatPalette.Style(HeatPalette.WARM, 100, 0)) == 0,
            "Full background darkness was not black");
        check(HeatPalette.rgb(128, new HeatPalette.Style(HeatPalette.WARM, 0, -12))
                != HeatPalette.rgb(128, HeatPalette.DEFAULT_STYLE),
            "Sensitivity did not remap stored level brightness");
        System.out.println("PASS: exact warm default, palette bounds, zero-level background, and preference clamping");
    }
}
