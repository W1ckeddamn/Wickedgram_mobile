package com.exteragram.messenger.utils;

import android.animation.AnimatorSet;
import android.animation.TimeInterpolator;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewOutlineProvider;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;

import java.util.WeakHashMap;

/**
 * Shrinks a dialogs page with rounded corners while it is swiped between folders and,
 * optionally, replaces the default snap animation with a spring.
 */
public final class FolderSwipe {

    private static final WeakHashMap<View, PageOutline> outlines = new WeakHashMap<>();
    private static Spring cachedSpring;
    private static int cachedSpringMode = -1;

    private static final class PageOutline extends ViewOutlineProvider {
        final ColorDrawable background = new ColorDrawable();
        boolean active;
        boolean backgroundAdded;
        float top;
        float radius;
        int color;

        @Override
        public void getOutline(View view, Outline outline) {
            outline.setRoundRect(0, Math.round(top), view.getWidth(), view.getHeight(), radius);
        }
    }

    private FolderSwipe() {
    }

    public static boolean isSpringEnabled() {
        return ExteraConfig.getFolderSwipe() && ExteraConfig.getFolderSwipeSpring() != 0;
    }

    public static void apply(View page, float translationX, View tabsView, int color) {
        PageOutline outline = outlines.get(page);
        final int width = page.getMeasuredWidth();
        final float shrink = ExteraConfig.getFolderSwipe() ? ExteraConfig.getFolderSwipeShrink() / 100f : 0f;
        final float sin = (float) Math.sin((width > 0 ? Math.min(1f, Math.abs(translationX) / width) : 0f) * Math.PI);
        final float scale = 1f - shrink * sin;
        if (shrink <= 0f || scale >= 0.9995f) {
            if (outline == null || !outline.active) {
                return;
            }
            outline.active = false;
            if (outline.backgroundAdded) {
                outline.backgroundAdded = false;
                page.setBackground(null);
            }
            page.setClipToOutline(false);
            page.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
            page.setScaleX(1f);
            page.setScaleY(1f);
            if (Build.VERSION.SDK_INT >= 28) {
                page.resetPivot();
            } else {
                page.setPivotX(page.getWidth() / 2f);
                page.setPivotY(page.getHeight() / 2f);
            }
            invalidateParent(page);
            return;
        }
        if (outline == null) {
            outline = new PageOutline();
            outlines.put(page, outline);
        }
        final float tabsBottom = (tabsView == null || tabsView.getVisibility() != View.VISIBLE) ? 0f : tabsView.getY() + tabsView.getHeight();
        outline.top = Math.max(0f, (tabsBottom - page.getTop()) - page.getTranslationY());
        outline.radius = AndroidUtilities.dp(28f) * sin;
        boolean invalidate = false;
        if (outline.color != color) {
            outline.color = color;
            outline.background.setColor(color);
            invalidate = true;
        }
        if (!outline.active) {
            outline.active = true;
            if (page.getBackground() == null) {
                page.setBackground(outline.background);
                outline.backgroundAdded = true;
            }
            page.setOutlineProvider(outline);
            page.setClipToOutline(true);
            invalidate = true;
        }
        if (invalidate) {
            invalidateParent(page);
        }
        page.setPivotX(width / 2f);
        page.setPivotY((outline.top + page.getMeasuredHeight()) / 2f);
        page.setScaleX(scale);
        page.setScaleY(scale);
        page.invalidateOutline();
    }

    private static void invalidateParent(View view) {
        if (view.getParent() instanceof View) {
            ((View) view.getParent()).invalidate();
        }
    }

    public static Spring spring() {
        final int mode = ExteraConfig.getFolderSwipeSpring();
        if (cachedSpring == null || cachedSpringMode != mode) {
            cachedSpring = mode == 1 ? new Spring(300f, 0.9f, 0f) : new Spring(200f, 0.8f, 0f);
            cachedSpringMode = mode;
        }
        return cachedSpring;
    }

    /** Replaces the default snap duration and interpolator with the selected spring. */
    public static void applySpring(AnimatorSet animator, float velocity) {
        final float clamped = Math.max(-40f, Math.min(40f, velocity));
        final Spring s = ExteraConfig.getFolderSwipeSpring() == 1
                ? new Spring(300f, 0.9f, clamped)
                : new Spring(200f, 0.8f, clamped);
        animator.setDuration(Math.round(s.durationSeconds * 1000f));
        animator.setInterpolator(s);
    }

    public static final class Spring implements TimeInterpolator {
        public final float durationSeconds;
        private final float damping;
        private final float frequency;
        private final float offset;

        Spring(float stiffness, float dampingRatio, float velocity) {
            final float sqrt = (float) Math.sqrt(Math.max(1.0E-4f, stiffness));
            final float ratio = Math.max(0.0f, Math.min(0.999f, dampingRatio));
            this.damping = ratio * sqrt;
            this.frequency = sqrt * (float) Math.sqrt(1.0f - ratio * ratio);
            this.offset = (velocity - this.damping) / this.frequency;
            this.durationSeconds = Math.max(0.12f, Math.min(1.2f, this.damping > 0f
                    ? (float) Math.log((float) Math.sqrt(offset * offset + 1f) / 0.001f) / this.damping
                    : 1.2f));
        }

        @Override
        public float getInterpolation(float t) {
            if (t >= 1f) {
                return 1f;
            }
            final double x = t * durationSeconds;
            final double decay = Math.exp(-damping * x);
            final float value = (float) (((Math.sin(frequency * x) * offset) - Math.cos(frequency * x)) * decay) + 1f;
            return value == 1f ? 0.99999f : value;
        }
    }
}
