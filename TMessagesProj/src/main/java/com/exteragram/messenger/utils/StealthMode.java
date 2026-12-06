package com.exteragram.messenger.utils;

import android.os.SystemClock;

import org.telegram.messenger.BuildConfig;

/** Coordinates disguise behavior and session-scoped secret unlock for stealth APK builds. */
public final class StealthMode {
    private static final long TAP_RESET_WINDOW_MS = 2000L;
    private static final int UNLOCK_TAPS = 5;

    private static volatile boolean sessionUnlocked = false;
    private static int tapCount = 0;
    private static long lastTapMs = 0L;

    private StealthMode() {
    }

    public static boolean isStealthBuild() {
        return BuildConfig.STEALTH_BUILD;
    }

    public static boolean isUnlocked() {
        return !isStealthBuild() || sessionUnlocked;
    }

    public static void unlock() {
        sessionUnlocked = true;
    }

    public static void lock() {
        sessionUnlocked = false;
        tapCount = 0;
    }

    /** Tracks rapid taps on the Settings version footer to unlock extended preferences in stealth builds. */
    public static boolean onVersionTap() {
        if (!isStealthBuild() || sessionUnlocked) {
            return false;
        }
        long now = SystemClock.elapsedRealtime();
        if (now - lastTapMs > TAP_RESET_WINDOW_MS) {
            tapCount = 0;
        }
        lastTapMs = now;
        tapCount++;
        if (tapCount >= UNLOCK_TAPS) {
            tapCount = 0;
            sessionUnlocked = true;
            return true;
        }
        return false;
    }
}
