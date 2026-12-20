package com.campus.rollrun.jumprope;

import java.util.Random;

/** Deterministic, locally generated cadence with small smooth rhythm variations. */
public final class JumpRopeCurve {
    private final long durationMillis;
    private final int total;
    private final long[] cumulativeAtSecond;

    public JumpRopeCurve(long seed, long durationMillis) {
        this(seed, durationMillis, defaultTotal(seed, durationMillis));
    }

    /** A fixed-target curve: the requested count is reached exactly at durationMillis. */
    public JumpRopeCurve(long seed, long durationMillis, int total) {
        if (durationMillis < 1_000L) throw new IllegalArgumentException("duration >= 1000ms");
        if (total < 0) throw new IllegalArgumentException("total >= 0");
        this.durationMillis = durationMillis;
        this.total = total;
        long seconds = durationMillis / 1_000L;
        cumulativeAtSecond = new long[(int) seconds + 1];
        for (int second = 1; second <= seconds; second++) {
            double phase = second / (double) seconds;
            double modulation = 1.0 + 0.10 * Math.sin(phase * Math.PI * 4.0 + seed % 17)
                    + 0.04 * Math.sin(phase * Math.PI * 10.0);
            long target = Math.round(total * phase * modulation);
            cumulativeAtSecond[second] = Math.max(cumulativeAtSecond[second - 1],
                    Math.min(total, target));
        }
        cumulativeAtSecond[(int) seconds] = total;
    }

    private static int defaultTotal(long seed, long durationMillis) {
        if (durationMillis < 1_000L) throw new IllegalArgumentException("duration >= 1000ms");
        Random random = new Random(seed);
        double cadence = 90.0 + random.nextDouble() * 90.0;
        return (int) Math.round(cadence * (durationMillis / 1_000L) / 60.0);
    }

    public long countAt(long elapsedMillis) {
        if (elapsedMillis <= 0L) return 0L;
        if (elapsedMillis >= durationMillis) return total;
        long seconds = elapsedMillis / 1_000L;
        int fraction = (int) (elapsedMillis % 1_000L);
        long base = cumulativeAtSecond[(int) seconds];
        long next = cumulativeAtSecond[(int) seconds + 1];
        return base + (next - base) * fraction / 1_000L;
    }

    public int total() { return total; }
}
