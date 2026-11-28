package uk.co.palette.spectrogram;

/** Standalone checks for source-time to loop-local fade mapping. */
public final class FadeMappingTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static double[] pixelApproximation(double x0, double x1, double s0, double s1,
                                                double origin, double pixelsPerSecond,
                                                double leftClip, double rightClip) {
        long first = (long)Math.floor((x0 - origin) * pixelsPerSecond);
        long last = Math.max(first + 1, (long)Math.floor((x1 - origin) * pixelsPerSecond));
        long left = Math.max(first, (long)Math.floor((leftClip - origin) * pixelsPerSecond));
        long right = Math.min(last, (long)Math.floor((rightClip - origin) * pixelsPerSecond));
        if (right <= left) throw new AssertionError("Test clip does not intersect segment");
        double localStart = origin + left / pixelsPerSecond;
        double localEnd = origin + right / pixelsPerSecond;
        double sourceStart = s0 + (s1 - s0) * (left - first) / (double)(last - first);
        double sourceEnd = s0 + (s1 - s0) * (right - first) / (double)(last - first);
        double slope = (localEnd - localStart) / (sourceEnd - sourceStart);
        double intercept = localStart - sourceStart * slope;
        return new double[]{slope, intercept};
    }

    public static void main(String[] args) {
        // One original timeline/source pair. The source coordinate is audio time;
        // the local coordinate uses Bitwig's native loop timeline units (not
        // necessarily seconds).
        double local0 = 3.14159, local1 = 8.9222;
        double source0 = 20.17, source1 = 23.86;
        FadeEnvelope.Curve curve = new FadeEnvelope.Curve(10, 6, 2, false, false, 1, 1, 1, 1);
        FadeCapture.State state = new FadeCapture.State(curve, null, 0, 1,
            0, 0, 0, 0, 0, 1);

        FadeEnvelope stable = state.map(source0, source1, local0, local1);
        double expectedSlope = (local1 - local0) / (source1 - source0);
        for (int i = 0; i <= 1000; i++) {
            double sourceTime = source0 + (source1 - source0) * i / 1000.0;
            double localTime = local0 + (sourceTime - source0) * expectedSlope;
            check(Math.abs(stable.applyAsDouble(sourceTime) - curve.at(localTime)) < 1e-8,
                "Original-pair affine does not preserve local fade time");
        }

        // Different zooms and visible clips produce different pixel-derived
        // approximations, while the original-pair mapping remains identical.
        double[] firstView = pixelApproximation(local0, local1, source0, source1,
            .137, 17.31, 4.0, 7.5);
        double[] secondView = pixelApproximation(local0, local1, source0, source1,
            .137, 72.41, 3.5, 8.7);
        check(Math.abs(firstView[0] - secondView[0]) > 1e-4,
            "Test setup failed to expose zoom-dependent pixel approximation");
        FadeEnvelope shifted = new FadeEnvelope(curve, null, firstView[0], firstView[1],
            0, 0, 0, 0, 0, 1);
        double largestDifference = 0;
        for (int i = 0; i <= 1000; i++) {
            double sourceTime = source0 + (source1 - source0) * i / 1000.0;
            largestDifference = Math.max(largestDifference,
                Math.abs(stable.applyAsDouble(sourceTime) - shifted.applyAsDouble(sourceTime)));
        }
        check(largestDifference > 1e-4,
            "Active fade did not expose the shifted pixel-derived mapping");
        FadeEnvelope repeated = state.map(source0, source1, local0, local1);
        check(Double.doubleToLongBits(stable.slope()) == Double.doubleToLongBits(repeated.slope())
                && Double.doubleToLongBits(stable.intercept()) == Double.doubleToLongBits(repeated.intercept()),
            "Stable coefficients changed with view bounds");
        check(state.map(source0, source0, local0, local1) == null,
            "Zero source span should be rejected");
        check(state.map(source0, source1, local0, local0) == null,
            "Zero local span should be rejected");
        check(state.map(0, Double.MIN_VALUE, local0, local1) == null,
            "Non-finite affine slope should be rejected");
        check(state.map(source0, source1, Double.NaN, local1) == null,
            "Non-finite local coordinate should be rejected");
        System.out.println("PASS: original source/local pair stays zoom- and clip-independent");
    }
}
