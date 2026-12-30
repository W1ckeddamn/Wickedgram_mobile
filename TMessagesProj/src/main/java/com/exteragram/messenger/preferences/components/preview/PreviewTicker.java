package com.exteragram.messenger.preferences.components.preview;

import android.animation.ValueAnimator;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;

/** Drives looping previews at about 30 fps, only while they are on screen and system animations are on. */
final class PreviewTicker {

    private static final long FRAME_MS = 32L;

    private final View view;
    private final long startedAt = SystemClock.elapsedRealtime();

    PreviewTicker(View view) {
        this.view = view;
    }

    static boolean animationsEnabled() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
    }

    long elapsed() {
        return SystemClock.elapsedRealtime() - startedAt;
    }

    /** Call from onDraw; a detached or hidden view is no longer drawn, so the loop stops by itself. */
    void scheduleNext() {
        if (animationsEnabled() && view.isAttachedToWindow() && view.isShown()) {
            view.postInvalidateDelayed(FRAME_MS);
        }
    }
}
