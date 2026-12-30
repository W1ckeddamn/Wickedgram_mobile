package com.exteragram.messenger.preferences.components.preview;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.annotation.NonNull;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackgroundGradientDrawable;

/** Current chat wallpaper. A separate view, so animations above it do not redraw it every frame. */
@SuppressLint("ViewConstructor")
final class PreviewWallpaperView extends View {

    private BackgroundGradientDrawable.Disposable gradientDisposable;

    PreviewWallpaperView(Context context) {
        super(context);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        final int width = getMeasuredWidth();
        final int height = getMeasuredHeight();
        final Drawable drawable = Theme.isCurrentThemeMonet() ? null : Theme.getCachedWallpaperNonBlocking();
        if (drawable == null) {
            canvas.drawColor(Theme.getColor(Theme.key_windowBackgroundGray));
            return;
        }
        drawable.setAlpha(255);
        canvas.save();
        canvas.clipRect(0, 0, width, height);
        if (drawable instanceof BackgroundGradientDrawable gradient) {
            drawable.setBounds(0, 0, width, height);
            dispose();
            gradientDisposable = gradient.drawExactBoundsSize(canvas, this);
        } else if (drawable instanceof BitmapDrawable bitmap) {
            if (bitmap.getTileModeX() == Shader.TileMode.REPEAT) {
                final float scale = 2.0f / AndroidUtilities.density;
                canvas.scale(scale, scale);
                drawable.setBounds(0, 0, (int) Math.ceil(width / scale), (int) Math.ceil(height / scale));
            } else {
                final float scale = Math.max(width / (float) drawable.getIntrinsicWidth(), height / (float) drawable.getIntrinsicHeight());
                final int w = (int) Math.ceil(drawable.getIntrinsicWidth() * scale);
                final int h = (int) Math.ceil(drawable.getIntrinsicHeight() * scale);
                drawable.setBounds((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2);
            }
            drawable.draw(canvas);
        } else {
            drawable.setBounds(0, 0, width, height);
            drawable.draw(canvas);
        }
        canvas.restore();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        dispose();
    }

    private void dispose() {
        if (gradientDisposable != null) {
            gradientDisposable.dispose();
            gradientDisposable = null;
        }
    }
}
