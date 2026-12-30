package com.exteragram.messenger.preferences.components.preview;

import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;

import androidx.core.content.ContextCompat;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;

/** Miniature of the chat input box with the same proportions as ChatActivityEnterView. */
final class InputBoxPainter {

    static final int STYLE_CLASSIC = 0;
    static final int STYLE_PILL = 1;
    static final int STYLE_SEPARATED = 2;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint hintPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Drawable smile;
    private final Drawable attach;
    private final Drawable mic;

    InputBoxPainter(Context context) {
        smile = icon(context, R.drawable.input_smile);
        attach = icon(context, R.drawable.input_attach);
        mic = icon(context, R.drawable.input_mic);
    }

    private static Drawable icon(Context context, int resId) {
        final Drawable drawable = ContextCompat.getDrawable(context, resId);
        return drawable == null ? null : drawable.mutate();
    }

    /**
     * @param floating  0 for the classic full-width panel, 1 for a floating box
     * @param separated 0 for a single box, 1 for a detached send button
     * @param scale     1 for the real size
     * @param showHint  whether the "Message" hint fits
     */
    void draw(Canvas canvas, float left, float right, float bottom, float floating, float separated, float scale, boolean showHint) {
        final float unit = dpf2(1f) * scale;
        final float height = 48 * unit;
        final float margin = 8 * unit * floating;
        final float boxBottom = bottom - 6 * unit * floating;
        final float boxTop = boxBottom - height;
        final float radius = 22 * unit * floating;
        final float buttonRight = right - margin;
        final float boxRight = lerp(buttonRight, right - 62 * unit, separated);

        paint.setColor(Theme.getColor(Theme.key_chat_messagePanelBackground));
        rect.set(left + margin, boxTop, boxRight, boxBottom);
        canvas.drawRoundRect(rect, radius, radius, paint);
        if (separated > 0f) {
            rect.set(buttonRight - height, boxTop, buttonRight, boxBottom);
            paint.setAlpha((int) (paint.getAlpha() * separated));
            canvas.drawRoundRect(rect, radius, radius, paint);
        }

        final float centerY = (boxTop + boxBottom) / 2f;
        final int iconColor = Theme.getColor(Theme.key_chat_messagePanelIcons);
        final float smileX = left + margin + 24 * unit;
        final float micX = buttonRight - 24 * unit;
        final float attachX = lerp(micX - 44 * unit, boxRight - 24 * unit, separated);
        drawIcon(canvas, smile, smileX, centerY, 24 * unit, iconColor);
        drawIcon(canvas, attach, attachX, centerY, 24 * unit, iconColor);
        drawIcon(canvas, mic, micX, centerY, 24 * unit, iconColor);

        final float textX = smileX + 24 * unit;
        final float textRight = attachX - 20 * unit;
        if (textRight <= textX) {
            return;
        }
        if (showHint) {
            hintPaint.setTextSize(17 * unit);
            hintPaint.setColor(Theme.getColor(Theme.key_chat_messagePanelHint));
            final CharSequence hint = TextUtils.ellipsize(LocaleController.getString(R.string.TypeMessage), hintPaint, textRight - textX, TextUtils.TruncateAt.END);
            canvas.drawText(hint, 0, hint.length(), textX, centerY - (hintPaint.ascent() + hintPaint.descent()) / 2f, hintPaint);
        } else {
            paint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_chat_messagePanelHint), 0.5f));
            rect.set(textX, centerY - 3 * unit, textRight, centerY + 3 * unit);
            canvas.drawRoundRect(rect, 3 * unit, 3 * unit, paint);
        }
    }

    private static void drawIcon(Canvas canvas, Drawable icon, float cx, float cy, float size, int color) {
        if (icon == null) {
            return;
        }
        icon.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
        final float half = size / 2f;
        icon.setBounds((int) (cx - half), (int) (cy - half), (int) (cx + half), (int) (cy + half));
        icon.draw(canvas);
    }
}
