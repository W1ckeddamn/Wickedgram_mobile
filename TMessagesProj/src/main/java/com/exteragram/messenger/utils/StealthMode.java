package com.exteragram.messenger.utils;

import android.os.SystemClock;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;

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

    /** Browser-like User-Agent for outgoing HTTP on disguised builds; fork-branded agent elsewhere. */
    public static String userAgent(String forkAgent) {
        return isStealthBuild()
                ? "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Mobile Safari/537.36"
                : forkAgent;
    }

    /** Public folder / gallery album base name: stock "Telegram" on disguised builds. */
    public static String storageName() {
        return isStealthBuild() ? "Telegram" : "exteraGram";
    }

    public static boolean isUnlocked() {
        return !isStealthBuild() || sessionUnlocked;
    }

    public static boolean isMasked() {
        return isStealthBuild() && !sessionUnlocked;
    }

    public static void unlock() {
        if (!isStealthBuild() || sessionUnlocked) {
            return;
        }
        sessionUnlocked = true;
        tapCount = 0;
        notifyStateChanged();
    }

    public static void lock() {
        tapCount = 0;
        if (!isStealthBuild() || !sessionUnlocked) {
            sessionUnlocked = false;
            return;
        }
        sessionUnlocked = false;
        notifyStateChanged();
    }

    /** Tracks rapid taps on the Settings version footer; true means the secret gesture is complete, the PIN prompt follows. */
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
            return true;
        }
        return false;
    }

    private static void notifyStateChanged() {
        AndroidUtilities.runOnUIThread(() -> {
            for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
                NotificationCenter nc = NotificationCenter.getInstance(i);
                nc.postNotificationName(NotificationCenter.wgStealthModeChanged);
                nc.postNotificationName(NotificationCenter.dialogsNeedReload);
            }
        });
    }
}
