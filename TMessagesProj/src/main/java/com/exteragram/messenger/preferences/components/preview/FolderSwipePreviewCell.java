package com.exteragram.messenger.preferences.components.preview;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.preferences.components.CustomPreferenceCell;
import com.exteragram.messenger.preferences.components.PreviewBackgroundDrawable;
import com.exteragram.messenger.preferences.components.PreviewColors;
import com.exteragram.messenger.utils.FolderSwipe;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;

/** Loops a swipe between two folders with the chosen shrink and spring, slowed down to be readable. */
@SuppressLint("ViewConstructor")
public class FolderSwipePreviewCell extends View implements CustomPreferenceCell {

    private static final float SLOWDOWN = 1.6f;
    private static final long STOCK_DURATION_MS = 320L;
    private static final long REST_MS = 700L;

    private final PreviewTicker ticker = new PreviewTicker(this);
    private final PreviewBackgroundDrawable frame = new PreviewBackgroundDrawable(12);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF bounds = new RectF();
    private final Path clip = new Path();

    public FolderSwipePreviewCell(Context context) {
        super(context);
        setContentDescription(LocaleController.getString(R.string.WgFolderSwipePreview));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(150));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        bounds.set(dp(21), dp(10), w - dp(21), h - dp(14));
        frame.setBounds((int) bounds.left, (int) bounds.top, (int) bounds.right, (int) bounds.bottom);
        clip.rewind();
        clip.addRoundRect(bounds, dp(12), dp(12), Path.Direction.CW);
    }

    /** Position between the folders: 0 shows the first one, 1 the second; a spring may overshoot. */
    private float position() {
        final boolean enabled = ExteraConfig.getFolderSwipe();
        if (!PreviewTicker.animationsEnabled()) {
            return enabled ? 0.5f : 0f;
        }
        final boolean spring = FolderSwipe.isSpringEnabled();
        final FolderSwipe.Spring curve = spring ? FolderSwipe.spring() : null;
        final float duration = spring ? curve.durationSeconds * 1000f : STOCK_DURATION_MS;
        final float cycle = PreviewMath.swipeCycle(ticker.elapsed(), (long) (duration * SLOWDOWN), REST_MS);
        final float step = cycle > 1f ? cycle - 1f : cycle;
        final float eased = spring ? curve.getInterpolation(step) : CubicBezierInterpolator.EASE_OUT_QUINT.getInterpolation(step);
        return cycle > 1f ? 1f - eased : eased;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        final float position = position();
        canvas.save();
        canvas.clipPath(clip);
        canvas.drawColor(Theme.getColor(Theme.key_windowBackgroundGray));
        drawPage(canvas, -position, 0);
        drawPage(canvas, 1f - position, 1);
        canvas.restore();
        frame.draw(canvas);
        ticker.scheduleNext();
    }

    private void drawPage(Canvas canvas, float offset, int page) {
        final float width = bounds.width();
        final int shrink = ExteraConfig.getFolderSwipe() ? ExteraConfig.getFolderSwipeShrink() : 0;
        final float scale = PreviewMath.pageScale(offset, shrink);
        final float radius = shrink > 0 ? dp(16) * (float) Math.sin(Math.min(1f, Math.abs(offset)) * Math.PI) : 0f;
        canvas.save();
        canvas.translate(bounds.left + offset * width, bounds.top);
        canvas.scale(scale, scale, width / 2f, bounds.height() / 2f);
        paint.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        rect.set(0, 0, width, bounds.height());
        canvas.drawRoundRect(rect, radius, radius, paint);
        for (int row = 0; row < 3; row++) {
            final float cy = dp(22) + row * dp(40);
            paint.setColor(PreviewColors.getMockColor((row + page) % 2 == 0));
            final float avatarRadius = ExteraConfig.getAvatarCorners(dp(28), true);
            rect.set(dp(12), cy - dp(14), dp(40), cy + dp(14));
            canvas.drawRoundRect(rect, avatarRadius, avatarRadius, paint);
            paint.setColor(PreviewColors.getMockColor(true));
            rect.set(dp(52), cy - dp(9), dp(52) + width * (page == 0 ? 0.32f : 0.42f), cy - dp(4));
            canvas.drawRoundRect(rect, dp(3), dp(3), paint);
            paint.setColor(PreviewColors.getMockColor(false));
            rect.set(dp(52), cy + dp(3), dp(52) + width * (page == 0 ? 0.55f : 0.48f), cy + dp(8));
            canvas.drawRoundRect(rect, dp(3), dp(3), paint);
        }
        canvas.restore();
    }

    @Override
    public boolean isSameCell(@Nullable Object other) {
        return this == other;
    }
}
