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
import com.exteragram.messenger.config.BottomNavigationBar;
import com.exteragram.messenger.preferences.components.CustomPreferenceCell;
import com.exteragram.messenger.preferences.components.PreviewColors;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.CubicBezierInterpolator;

import java.util.Arrays;

/** Bottom bar with the tabs that are switched on; tabs slide in and out when toggled. */
@SuppressLint("ViewConstructor")
public class MainTabsPreviewCell extends View implements CustomPreferenceCell {

    // Indexed by PreviewMath.TAB_*.
    private static final int[] ICONS = {
            R.drawable.tabs_chats_active_24, R.drawable.msg_archive, R.drawable.tabs_contacts_24, R.drawable.ic_feed,
            R.drawable.files_music, R.drawable.tabs_calls_24, R.drawable.outline_profile_settings, 0
    };
    private static final int[] TITLES = {
            R.string.MainTabsChats, R.string.ArchivedChats, R.string.MainTabsContacts, R.string.Feed,
            R.string.Music, R.string.MainTabsCalls, R.string.Settings, R.string.MainTabsProfile
    };

    private final Drawable[] icons = new Drawable[PreviewMath.TAB_COUNT];
    private final AnimatedFloat[] weights = new AnimatedFloat[PreviewMath.TAB_COUNT];
    private final boolean[] visible = new boolean[PreviewMath.TAB_COUNT];
    private final AnimatedFloat barAlpha = new AnimatedFloat(this, 220, CubicBezierInterpolator.DEFAULT);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public MainTabsPreviewCell(Context context) {
        super(context);
        textPaint.setTextSize(dp(10));
        textPaint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < PreviewMath.TAB_COUNT; i++) {
            weights[i] = new AnimatedFloat(this, 320, CubicBezierInterpolator.EASE_OUT_QUINT);
            if (ICONS[i] != 0) {
                final Drawable icon = ContextCompat.getDrawable(context, ICONS[i]);
                icons[i] = icon == null ? null : icon.mutate();
            }
        }
        setContentDescription(LocaleController.getString(R.string.WgBottomBarPreview));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(88));
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        final UserConfig userConfig = UserConfig.getInstance(UserConfig.selectedAccount);
        Arrays.fill(visible, false);
        for (int tab : PreviewMath.visibleTabs(ExteraConfig.getShowArchiveTab(), userConfig.showContactsTab,
                ExteraConfig.getShowFeedTab(), ExteraConfig.getShowMusicTab(), userConfig.showCallsTab)) {
            visible[tab] = true;
        }
        float total = 0f;
        for (int i = 0; i < weights.length; i++) {
            total += weights[i].set(visible[i]);
        }

        // The tabs still exist when the bar itself is switched off, so show them faded.
        final float alpha = barAlpha.set(BottomNavigationBar.visible() ? 1f : 0.4f);
        rect.set(dp(21), dp(14), getMeasuredWidth() - dp(21), dp(70));
        paint.setColor(Theme.multAlpha(PreviewColors.getBackgroundColor(), alpha));
        canvas.drawRoundRect(rect, dp(28), dp(28), paint);

        final float slot = (rect.width() - dp(12)) / Math.max(1f, total);
        final float barTop = rect.top;
        final float barBottom = rect.bottom;
        float x = rect.left + dp(6);
        for (int i = 0; i < weights.length; i++) {
            final float weight = weights[i].getValue();
            if (weight <= 0f) {
                continue;
            }
            drawTab(canvas, i, x, x + slot * weight, barTop, barBottom, weight * alpha);
            x += slot * weight;
        }
    }

    private void drawTab(Canvas canvas, int tab, float left, float right, float top, float bottom, float alpha) {
        final boolean selected = tab == PreviewMath.TAB_CHATS;
        final boolean labels = !ExteraConfig.getHideNavigationBarLabels();
        final float cx = (left + right) / 2f;
        final float cy = labels ? top + dp(21) : (top + bottom) / 2f;
        final int color = Theme.multAlpha(Theme.getColor(selected ? Theme.key_glass_tabSelected : Theme.key_glass_tabUnselected), alpha);
        if (selected) {
            paint.setColor(Theme.multAlpha(color, 0.12f));
            rect.set(left, top + dp(4), right, bottom - dp(4));
            canvas.drawRoundRect(rect, dp(24), dp(24), paint);
        }
        if (icons[tab] != null) {
            icons[tab].setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
            icons[tab].setBounds((int) cx - dp(12), (int) cy - dp(12), (int) cx + dp(12), (int) cy + dp(12));
            icons[tab].draw(canvas);
        } else {
            paint.setColor(color);
            final float radius = ExteraConfig.getAvatarCorners(dp(22), true);
            rect.set(cx - dp(11), cy - dp(11), cx + dp(11), cy + dp(11));
            canvas.drawRoundRect(rect, radius, radius, paint);
        }
        if (labels) {
            textPaint.setColor(color);
            final CharSequence title = TextUtils.ellipsize(LocaleController.getString(TITLES[tab]), textPaint, Math.max(0, right - left - dp(4)), TextUtils.TruncateAt.END);
            canvas.drawText(title, 0, title.length(), cx, bottom - dp(10), textPaint);
        }
    }

    @Override
    public boolean isSameCell(@Nullable Object other) {
        return this == other;
    }
}
