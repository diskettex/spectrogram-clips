package uk.co.palette.spectrogram;

import java.io.ByteArrayInputStream;
import java.io.FileOutputStream;
import java.io.File;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;

public final class SpectrumLongAudioTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static File writeMono(int seconds, int rate) throws Exception {
        byte[] pcm = new byte[seconds * rate * 2];
        for (int i = 0; i < seconds * rate; i++) {
            short value = (short)(16_000 * Math.sin(2 * Math.PI * 440 * i / rate));
            pcm[2 * i] = (byte)value;
            pcm[2 * i + 1] = (byte)(value >> 8);
        }
        File file = File.createTempFile("spectrogram-long-", ".wav");
        file.deleteOnExit();
        try (AudioInputStream stream = new AudioInputStream(new ByteArrayInputStream(pcm),
                new AudioFormat(rate, 16, 1, true, false), seconds * (long)rate)) {
            AudioSystem.write(stream, AudioFileFormat.Type.WAVE, file);
        }
        return file;
    }

    private static void checkStereoMix() throws Exception {
        short[][] values = {{10_000, -10_000}, {20_000, 0}, {-30_000, 10_000}, {1234, -4321}};
        byte[] pcm = new byte[values.length * 4];
        for (int i = 0; i < values.length; i++) for (int c = 0; c < 2; c++) {
            int p = i * 4 + c * 2;
            pcm[p] = (byte)values[i][c];
            pcm[p + 1] = (byte)(values[i][c] >> 8);
        }
        File file = File.createTempFile("spectrogram-stereo-", ".wav");
        file.deleteOnExit();
        try (AudioInputStream stream = new AudioInputStream(new ByteArrayInputStream(pcm),
                new AudioFormat(48_000, 16, 2, true, false), values.length)) {
            AudioSystem.write(stream, AudioFileFormat.Type.WAVE, file);
        }
        Spectrum left = Spectrum.read(file, 0), right = Spectrum.read(file, 1), mix = Spectrum.read(file, -1);
        for (int i = 0; i < values.length; i++) {
            float expectedLeft = values[i][0] / 32768.0f, expectedRight = values[i][1] / 32768.0f;
            check(left.samples[i] == expectedLeft, "Left channel conversion changed");
            check(right.samples[i] == expectedRight, "Right channel conversion changed");
            float expectedMix = (float)(((values[i][0] / 32768.0) + (values[i][1] / 32768.0)) / 2);
            check(mix.samples[i] == expectedMix, "Stereo mix changed");
        }
    }

    private static void checkDeclaredCap() throws Exception {
        int dataBytes = (Spectrum.MAX_SAMPLES + 1) * 2;
        File file = File.createTempFile("spectrogram-over-cap-", ".wav");
        file.deleteOnExit();
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(new byte[]{'R','I','F','F'}); writeLe32(out, 36 + dataBytes);
            out.write(new byte[]{'W','A','V','E','f','m','t',' '}); writeLe32(out, 16);
            writeLe16(out, 1); writeLe16(out, 1); writeLe32(out, 192_000);
            writeLe32(out, 384_000); writeLe16(out, 2); writeLe16(out, 16);
            out.write(new byte[]{'d','a','t','a'}); writeLe32(out, dataBytes);
            // Deliberately omit the declared PCM body: read() must reject the
            // header before trying to allocate or decode the oversized source.
        }
        try {
            Spectrum.read(file, 0);
            throw new AssertionError("Oversized declared WAV was accepted");
        } catch (java.io.IOException expected) {
            check(expected.getMessage().contains("Prototype limit"),
                "Oversized source was rejected only after attempting a read");
        }
    }
    private static void writeLe16(FileOutputStream out, int value) throws Exception {
        out.write(value); out.write(value >>> 8);
    }
    private static void writeLe32(FileOutputStream out, int value) throws Exception {
        out.write(value); out.write(value >>> 8); out.write(value >>> 16); out.write(value >>> 24);
    }

    public static void main(String[] args) throws Exception {
        int rate = 48_000;
        File file = writeMono(45, rate);
        Spectrum source = Spectrum.read(file, 0);
        check(source.duration == 45.0, "45-second source duration was truncated");
        check(source.levels.length == (45 * rate + Spectrum.HOP - 1) / Spectrum.HOP,
            "Long source frame count is incorrect");
        int tailPeak = 0;
        for (int band = 1; band < Spectrum.BANDS; band++)
            if (source.level(44.5, band) > source.level(44.5, tailPeak)) tailPeak = band;
        check(source.level(44.5, tailPeak) > 0, "Long source tail was not analyzed");

        Spectrum displayA = source.displayOnly(), displayB = source.displayOnly();
        check(displayA == displayB, "Display-only source view was not memoized");
        check(displayA.samples == null && displayA.levels == source.levels,
            "Display-only view retained PCM or copied its spectrum");
        check(source.retainedBytes() > displayA.retainedBytes(), "Display-only view did not release PCM accounting");
        Spectrum variant = source.faded(t -> .8);
        check(variant.samples == null && variant.displayOnly() == variant,
            "Fade result retained PCM or created an extra display wrapper");

        check(Spectrum.frameCountAllowed(28_800_000L, 48_000), "600-second cap rejected its boundary");
        check(!Spectrum.frameCountAllowed(28_800_001L, 48_000), "600-second cap exceeded without rejection");
        check(Spectrum.frameCountAllowed(Spectrum.MAX_SAMPLES, 192_000), "Sample cap rejected its boundary");
        check(!Spectrum.frameCountAllowed((long)Spectrum.MAX_SAMPLES + 1, 192_000),
            "Sample cap exceeded without rejection");
        checkDeclaredCap();
        checkStereoMix();
        System.out.println("PASS: 45-second streaming decode, tail analysis, PCM-free display views, and sample caps");
    }
}
