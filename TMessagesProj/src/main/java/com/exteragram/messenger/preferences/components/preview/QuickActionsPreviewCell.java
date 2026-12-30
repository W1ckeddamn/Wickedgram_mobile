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

import com.exteragram.messenger.preferences.components.CustomPreferenceCell;
import com.exteragram.messenger.preferences.components.PreviewColors;
import com.exteragram.messenger.utils.QuickActions;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;

import java.util.List;

/** The menu a launcher shows when the app icon is held, with the chosen actions. */
@SuppressLint("ViewConstructor")
public class QuickActionsPreviewCell extends View implements CustomPreferenceCell {

    private static final int ROW_DP = 40;
    private static final int ICON_DP = 48;
    private static final int GAP_DP = 8;
    private static final int PADDING_DP = 16;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Drawable appIcon;
    private List<QuickActions.Action> actions;

    public QuickActionsPreviewCell(Context context) {
        super(context);
        textPaint.setTextSize(dp(14));
        appIcon = context.getApplicationInfo().loadIcon(context.getPackageManager());
        actions = QuickActions.inMenu(context);
        setContentDescription(LocaleController.getString(R.string.WgQuickActionsMenu));
    }

    public void update() {
        actions = QuickActions.inMenu(getContext());
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final int rows = actions.size() + 1;
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(PADDING_DP * 2 + ROW_DP * rows + GAP_DP + ICON_DP));
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        final float left = dp(21);
        final float width = Math.min(getMeasuredWidth() - dp(42), dp(260));
        float top = dp(PADDING_DP);
        rect.set(left, top, left + width, top + dp(ROW_DP) * (actions.size() + 1));
        paint.setColor(PreviewColors.getBackgroundColor());
        canvas.drawRoundRect(rect, dp(18), dp(18), paint);

        for (int i = actions.size() - 1; i >= 0; i--) {
            drawRow(canvas, actions.get(i).icon, actions.get(i).description, left, top, width);
            top += dp(ROW_DP);
        }
        drawRow(canvas, R.drawable.floating_pencil, R.string.NewConversationShortcut, left, top, width);
        top += dp(ROW_DP + GAP_DP);

        if (appIcon != null) {
            appIcon.setBounds((int) left, (int) top, (int) left + dp(ICON_DP), (int) top + dp(ICON_DP));
            appIcon.draw(canvas);
        }
    }

    private void drawRow(Canvas canvas, int iconRes, int titleRes, float left, float top, float width) {
        final float cy = top + dp(ROW_DP) / 2f;
        final float cx = left + dp(24);
        paint.setColor(0xFF58A3DD);
        canvas.drawCircle(cx, cy, dp(13), paint);
        final Drawable icon = ContextCompat.getDrawable(getContext(), iconRes);
        if (icon != null) {
            final Drawable drawable = icon.mutate();
            drawable.setColorFilter(new PorterDuffColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN));
            drawable.setBounds((int) cx - dp(8), (int) cy - dp(8), (int) cx + dp(8), (int) cy + dp(8));
            drawable.draw(canvas);
        }
        textPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        final CharSequence title = TextUtils.ellipsize(LocaleController.getString(titleRes), textPaint, width - dp(60), TextUtils.TruncateAt.END);
        canvas.drawText(title, 0, title.length(), left + dp(48), cy + dp(5), textPaint);
    }

    @Override
    public boolean isSameCell(@Nullable Object other) {
        return this == other;
    }
}
