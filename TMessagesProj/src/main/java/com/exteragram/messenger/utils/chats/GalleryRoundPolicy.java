package com.exteragram.messenger.utils.chats;

/** The renderer operates before rotation and the encoder consumes the cropped square. */
public final class GalleryRoundPolicy {
    private GalleryRoundPolicy() {}

    public static long durationMs(long startUs, long endUs, long sourceUs) {
        long start = Math.max(0, startUs);
        long end = endUs > 0 ? endUs : sourceUs;
        if (end > sourceUs || end <= start || end - start > 60_000_000L) return 0;
        return (end - start + 999) / 1000;
    }

    public record Size(int width, int height, int side) {}

    public static Size size(int requested, float pw, float ph, int rotation) {
        if (!(pw > 0 && pw <= 1 && ph > 0 && ph <= 1) || rotation % 90 != 0) return null;
        int side = requested >= 128 && requested <= 1280 ? requested / 16 * 16 : 384;
        int width = (int) Math.ceil(side / (double) pw);
        int height = (int) Math.ceil(side / (double) ph);
        if (width > 8192 || height > 8192) return null;
        return rotation % 180 == 0 ? new Size(width, height, side) : new Size(height, width, side);
    }
}
