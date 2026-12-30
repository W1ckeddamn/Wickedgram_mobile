package com.exteragram.messenger.preferences.components.preview;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.exteragram.messenger.preferences.components.CustomPreferenceCell;
import com.exteragram.messenger.preferences.components.PreviewBackgroundDrawable;
import com.exteragram.messenger.utils.ActionHaptics;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;

/** Grid of haptic effects drawn as pulses; tapping one plays it with the chosen strength. */
@SuppressLint("ViewConstructor")
public class HapticsTryCell extends LinearLayout implements CustomPreferenceCell {

    private static final int COLUMNS = 6;

    public HapticsTryCell(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setPadding(dp(17), dp(8), dp(17), dp(12));
        LinearLayout row = null;
        // Effect 0 means "off", so there is nothing to try.
        for (int effect = 1; effect < ActionHaptics.getEffectCount(); effect++) {
            if ((effect - 1) % COLUMNS == 0) {
                row = new LinearLayout(context);
                row.setOrientation(HORIZONTAL);
                row.setWeightSum(COLUMNS);
                addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            }
            row.addView(new EffectView(context, effect), LayoutHelper.createLinear(0, 52, 1f, 4, 4, 4, 4));
        }
    }

    @Override
    public boolean isSameCell(@Nullable Object other) {
        return this == other;
    }

    private static final class EffectView extends View {

        private final long[] timings;
        private final int[] amplitudes;
        private final PreviewBackgroundDrawable background = new PreviewBackgroundDrawable(12);
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final AnimatedFloat flash = new AnimatedFloat(this, 450, CubicBezierInterpolator.EASE_OUT);

        EffectView(Context context, int effect) {
            super(context);
            timings = ActionHaptics.getTimings(effect);
            amplitudes = ActionHaptics.getAmplitudes(effect);
            setBackground(background);
            setContentDescription(LocaleController.formatString(R.string.WgHapticEffect, effect));
            ScaleStateListAnimator.apply(this, 0.05f, 1.5f);
            setOnClickListener(v -> {
                ActionHaptics.playEffect(v, effect);
                flash.force(1f);
                invalidate();
            });
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            super.onDraw(canvas);
            final float progress = flash.set(0f);
            background.setSelectionProgress(progress);

            int bars = 0;
            for (int amplitude : amplitudes) {
                bars += amplitude > 0 ? 1 : 0;
            }
            final float gap = dpf2(3);
            float width = (bars - 1) * gap;
            for (int i = 0; i < amplitudes.length; i++) {
                width += amplitudes[i] > 0 ? barWidth(i) : 0;
            }
            paint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteValueText));
            paint.setAlpha((int) (255 * (0.55f + 0.45f * progress)));
            float x = (getMeasuredWidth() - width) / 2f;
            final float cy = getMeasuredHeight() / 2f;
            for (int i = 0; i < amplitudes.length; i++) {
                if (amplitudes[i] <= 0) {
                    continue;
                }
                final float half = dpf2(3) + dpf2(12) * amplitudes[i] / 255f * (1f + 0.25f * progress);
                rect.set(x, cy - half, x + barWidth(i), cy + half);
                canvas.drawRoundRect(rect, dpf2(2), dpf2(2), paint);
                x += barWidth(i) + gap;
            }
        }

        private float barWidth(int index) {
            return dpf2(3) + dpf2(3) * Math.min(1f, timings[index] / 20f);
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.Button");
        }
    }
}
