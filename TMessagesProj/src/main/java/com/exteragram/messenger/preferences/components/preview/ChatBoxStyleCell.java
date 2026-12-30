package com.exteragram.messenger.preferences.components.preview;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.preferences.components.CustomPreferenceCell;
import com.exteragram.messenger.preferences.components.PreviewBackgroundDrawable;
import com.exteragram.messenger.preferences.components.PreviewColors;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.ScaleStateListAnimator;

/** Picture cards for choosing the input box style. */
@SuppressLint("ViewConstructor")
public class ChatBoxStyleCell extends LinearLayout implements CustomPreferenceCell {

    private static final int[] TITLES = {
            R.string.WgChatBoxStyleClassicShort, R.string.WgChatBoxStylePillShort, R.string.WgChatBoxStyleSeparatedShort
    };
    private static final int[] DESCRIPTIONS = {
            R.string.WgChatBoxStyleClassic, R.string.WgChatBoxStylePill, R.string.WgChatBoxStyleSeparated
    };

    private final Card[] cards = new Card[TITLES.length];
    private final TextView[] labels = new TextView[TITLES.length];

    public ChatBoxStyleCell(Context context, Utilities.Callback<Integer> onSelected) {
        super(context);
        setOrientation(HORIZONTAL);
        setPadding(dp(13), dp(8), dp(13), dp(14));
        for (int i = 0; i < cards.length; i++) {
            final int style = i;
            final LinearLayout column = new LinearLayout(context) {
                @Override
                public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(info);
                    info.setClassName("android.widget.RadioButton");
                    info.setCheckable(true);
                    info.setChecked(ExteraConfig.getChatBoxStyle() == style);
                }
            };
            column.setOrientation(VERTICAL);
            column.setContentDescription(LocaleController.getString(DESCRIPTIONS[i]));

            cards[i] = new Card(context, style);
            column.addView(cards[i], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 84));

            labels[i] = new TextView(context);
            labels[i].setText(LocaleController.getString(TITLES[i]));
            labels[i].setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            labels[i].setGravity(Gravity.CENTER);
            labels[i].setSingleLine(true);
            labels[i].setEllipsize(TextUtils.TruncateAt.END);
            labels[i].setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            column.addView(labels[i], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));

            ScaleStateListAnimator.apply(column, 0.03f, 1.5f);
            column.setOnClickListener(v -> {
                if (ExteraConfig.getChatBoxStyle() == style) {
                    return;
                }
                ExteraConfig.setChatBoxStyle(style);
                invalidate();
                onSelected.run(style);
            });
            addView(column, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 6, 0, 6, 0));
        }
        updateLabels();
    }

    private void updateLabels() {
        for (int i = 0; i < labels.length; i++) {
            if (labels[i] != null) {
                labels[i].setTextColor(Theme.getColor(ExteraConfig.getChatBoxStyle() == i
                        ? Theme.key_windowBackgroundWhiteValueText : Theme.key_windowBackgroundWhiteGrayText));
            }
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (cards == null) {
            return;
        }
        updateLabels();
        for (Card card : cards) {
            if (card != null) {
                card.invalidate();
            }
        }
    }

    @Override
    public boolean isSameCell(@Nullable Object other) {
        return this == other;
    }

    private static final class Card extends View {

        private final int style;
        private final InputBoxPainter painter;
        private final PreviewBackgroundDrawable background = new PreviewBackgroundDrawable(12);
        private final AnimatedFloat selected = new AnimatedFloat(this, 250, CubicBezierInterpolator.EASE_OUT_QUINT);
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF rect = new RectF();

        Card(Context context, int style) {
            super(context);
            this.style = style;
            painter = new InputBoxPainter(context);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            background.setBounds(0, 0, w, h);
            rect.set(0, 0, w, h);
            clip.rewind();
            clip.addRoundRect(rect, dp(12), dp(12), Path.Direction.CW);
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            super.onDraw(canvas);
            final int width = getMeasuredWidth();
            canvas.save();
            canvas.clipPath(clip);
            paint.setColor(PreviewColors.getMockColor(false));
            rect.set(dp(10), dp(12), width * 0.62f, dp(24));
            canvas.drawRoundRect(rect, dp(6), dp(6), paint);
            paint.setColor(PreviewColors.getMockColor(true));
            rect.set(width * 0.42f, dp(30), width - dp(10), dp(42));
            canvas.drawRoundRect(rect, dp(6), dp(6), paint);
            painter.draw(canvas, 0, width, getMeasuredHeight(),
                    style == InputBoxPainter.STYLE_CLASSIC ? 0f : 1f,
                    style == InputBoxPainter.STYLE_SEPARATED ? 1f : 0f, 0.5f, false);
            canvas.restore();
            background.setSelectionProgress(selected.set(ExteraConfig.getChatBoxStyle() == style));
            background.draw(canvas);
        }
    }
}
