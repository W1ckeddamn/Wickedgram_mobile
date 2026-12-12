package com.exteragram.messenger.utils.network;

import java.util.Arrays;

/** Input is observed Telegram traffic. A short RPC cannot measure link capacity. */
public final class NetworkDiagnosticsPolicy {
    private NetworkDiagnosticsPolicy() {}

    public static final int SAMPLES = 3;

    public static long bytesPerSecond(long previous, long current, long elapsedMs) {
        if (previous < 0 || current <= previous || elapsedMs <= 0) return 0;
        return (long) ((current - previous) * 1000.0 / elapsedMs);
    }

    public record Recommendation(long medianMs, int downloadMode, boolean uploadBoost) {}

    public static Recommendation recommend(long[] samples, boolean slowOrRoaming, boolean unmeteredWifi,
                                           long receivedPerSecond, long sentPerSecond, boolean currentUpload) {
        if (samples.length != SAMPLES) throw new IllegalArgumentException("Incomplete test");
        long[] sorted = samples.clone();
        Arrays.sort(sorted);
        if (sorted[0] < 0) throw new IllegalArgumentException("Invalid response time");
        long median = sorted[1];
        if (slowOrRoaming || median >= 350 || sorted[2] - sorted[0] >= 500) {
            return new Recommendation(median, 0, false);
        }
        // Avoid recommending twelve simultaneous 1 MiB requests based on a quick ping alone.
        boolean stableWifi = unmeteredWifi && sorted[2] < 150;
        int mode = stableWifi && receivedPerSecond >= (4L << 20) ? 2 : 1;
        boolean upload = currentUpload || (stableWifi && sentPerSecond >= (1L << 20));
        return new Recommendation(median, mode, upload);
    }
}
