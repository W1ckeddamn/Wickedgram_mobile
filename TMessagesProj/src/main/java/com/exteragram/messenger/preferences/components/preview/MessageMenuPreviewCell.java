package com.exteragram.messenger.preferences.components.preview;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.preferences.components.CustomPreferenceCell;
import com.exteragram.messenger.preferences.components.PreviewColors;
import com.exteragram.messenger.utils.chats.MessageMenuItem;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/** The menu of an own text message in the chosen order, with the row of main buttons when grouping is on. */
@SuppressLint("ViewConstructor")
public class MessageMenuPreviewCell extends View implements CustomPreferenceCell {

    private static final int ROW_DP = 40;
    private static final int PADDING_DP = 16;
    private static final int MAX_ROWS = 7;
    private static final MessageMenuItem[] BUTTONS = {MessageMenuItem.REPLY, MessageMenuItem.DELETE, MessageMenuItem.COPY, MessageMenuItem.EDIT};
    private static final EnumSet<MessageMenuItem> SAMPLE = EnumSet.of(MessageMenuItem.REPLY, MessageMenuItem.COPY, MessageMenuItem.COPY_LINK,
            MessageMenuItem.FORWARD, MessageMenuItem.SAVE, MessageMenuItem.REPEAT, MessageMenuItem.PIN, MessageMenuItem.TRANSLATE,
            MessageMenuItem.EDIT, MessageMenuItem.DELETE, MessageMenuItem.GENERATE, MessageMenuItem.DETAILS, MessageMenuItem.COPY_MARKDOWN);

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final List<MessageMenuItem> rows = new ArrayList<>();
    private boolean grouped;

    public MessageMenuPreviewCell(Context context) {
        super(context);
        textPaint.setTextSize(dp(15));
        setContentDescription(LocaleController.getString(R.string.MessageMenu));
        update();
    }

    public void update() {
        grouped = ExteraConfig.getGroupMessageMenu();
        rows.clear();
        for (MessageMenuItem item : MessageMenuItem.ordered()) {
            if (rows.size() < MAX_ROWS && SAMPLE.contains(item) && item.isShown() && !(grouped && isButton(item))) {
                rows.add(item);
            }
        }
        requestLayout();
        invalidate();
    }

    private static boolean isButton(MessageMenuItem item) {
        for (MessageMenuItem button : BUTTONS) {
            if (button == item) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(PADDING_DP * 2 + ROW_DP * (rows.size() + (grouped ? 1 : 0))));
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        final float width = Math.min(getMeasuredWidth() - dp(42), dp(260));
        final float left = (getMeasuredWidth() - width) / 2f;
        float top = dp(PADDING_DP);
        rect.set(left, top, left + width, getMeasuredHeight() - dp(PADDING_DP));
        paint.setColor(PreviewColors.getBackgroundColor());
        canvas.drawRoundRect(rect, dp(14), dp(14), paint);

        textPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        for (MessageMenuItem item : rows) {
            final float cy = top + dp(ROW_DP) / 2f;
            final boolean rtl = LocaleController.isRTL;
            drawIcon(canvas, item.icon, rtl ? left + width - dp(28) : left + dp(28), cy);
            final CharSequence title = TextUtils.ellipsize(LocaleController.getString(item.title), textPaint, width - dp(72), TextUtils.TruncateAt.END);
            final float x = rtl ? left + width - dp(56) - textPaint.measureText(title, 0, title.length()) : left + dp(56);
            canvas.drawText(title, 0, title.length(), x, cy + dp(5), textPaint);
            top += dp(ROW_DP);
        }
        if (grouped) {
            if (!rows.isEmpty()) {
                paint.setColor(PreviewColors.getOutlineColor());
                canvas.drawRect(left, top, left + width, top + dp(1), paint);
            }
            for (int i = 0; i < BUTTONS.length; i++) {
                drawIcon(canvas, BUTTONS[i].icon, left + width * (i + 0.5f) / BUTTONS.length, top + dp(ROW_DP) / 2f);
            }
        }
    }

    private void drawIcon(Canvas canvas, int iconRes, float cx, float cy) {
        final Drawable icon = ContextCompat.getDrawable(getContext(), iconRes);
        if (icon == null) {
            return;
        }
        final Drawable drawable = icon.mutate();
        drawable.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon), PorterDuff.Mode.SRC_IN));
        drawable.setBounds((int) cx - dp(12), (int) cy - dp(12), (int) cx + dp(12), (int) cy + dp(12));
        drawable.draw(canvas);
    }

    @Override
    public boolean isSameCell(@Nullable Object other) {
        return this == other;
    }
}
