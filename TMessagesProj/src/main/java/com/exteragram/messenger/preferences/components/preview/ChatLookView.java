package com.exteragram.messenger.preferences.components.preview;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import androidx.annotation.NonNull;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.MessageDrawable;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedFloat;
import org.telegram.ui.Components.CubicBezierInterpolator;

/** Contents of the small live chat, drawn above the wallpaper. */
@SuppressLint("ViewConstructor")
final class ChatLookView extends View {

    private static final int MEDIA_DP = 88;
    private static final float ROUND_SQUARE_RADIUS_DP = 16f;

    private final PreviewTicker ticker = new PreviewTicker(this);
    private final InputBoxPainter inputBox;
    private final MessageDrawable inBubble = new MessageDrawable(MessageDrawable.TYPE_TEXT, false, false);
    private final MessageDrawable outBubble = new MessageDrawable(MessageDrawable.TYPE_TEXT, true, false);

    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mediaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path playPath = new Path();

    private final AnimatedFloat square = new AnimatedFloat(this, 320, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final AnimatedFloat ringWidth = new AnimatedFloat(this, 220, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final AnimatedFloat floating = new AnimatedFloat(this, 320, CubicBezierInterpolator.EASE_OUT_QUINT);
    private final AnimatedFloat separated = new AnimatedFloat(this, 320, CubicBezierInterpolator.EASE_OUT_QUINT);

    ChatLookView(Context context) {
        super(context);
        inputBox = new InputBoxPainter(context);
        // Keeps the preview away from the gradient shared with real chats.
        outBubble.themePreview = true;
        textPaint.setTextSize(dp(15));
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        mediaPaint.setShader(new LinearGradient(0, 0, dp(MEDIA_DP), dp(MEDIA_DP), 0xff6bb8f2, 0xff8a6fe0, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        final int width = getMeasuredWidth();
        drawBubble(canvas, inBubble, false, LocaleController.getString(R.string.WgChatLookIncoming), dp(12));
        final float mediaTop = dp(60);
        drawPhoto(canvas, dp(16), mediaTop);
        drawRoundVideo(canvas, width - dp(16) - dp(MEDIA_DP), mediaTop);
        drawBubble(canvas, outBubble, true, LocaleController.getString(R.string.WgChatLookOutgoing), dp(156));

        final int style = ExteraConfig.getChatBoxStyle();
        inputBox.draw(canvas, 0, width, getMeasuredHeight(),
                floating.set(style != InputBoxPainter.STYLE_CLASSIC),
                separated.set(style == InputBoxPainter.STYLE_SEPARATED), 1f, true);

        ticker.scheduleNext();
    }

    private void drawBubble(Canvas canvas, MessageDrawable bubble, boolean out, String text, int top) {
        final int width = getMeasuredWidth();
        final int height = dp(40);
        final CharSequence fitted = TextUtils.ellipsize(text, textPaint, width * 0.72f - dp(36), TextUtils.TruncateAt.END);
        final int bubbleWidth = (int) Math.ceil(textPaint.measureText(fitted, 0, fitted.length())) + dp(36);
        final int left = out ? width - bubbleWidth - dp(4) : dp(4);
        bubble.setTop(top, width, getMeasuredHeight(), false, false);
        bubble.setBounds(left, top, left + bubbleWidth, top + height);
        bubble.draw(canvas);

        textPaint.setColor(Theme.getColor(out ? Theme.key_chat_messageTextOut : Theme.key_chat_messageTextIn));
        final float textX = left + dp(out ? 14 : 20);
        final float baseline = top + height / 2f - (textPaint.ascent() + textPaint.descent()) / 2f;
        canvas.drawText(fitted, 0, fitted.length(), textX, baseline, textPaint);
    }

    private void drawMediaTile(Canvas canvas, float left, float top, float radius) {
        canvas.save();
        canvas.translate(left, top);
        rect.set(0, 0, dp(MEDIA_DP), dp(MEDIA_DP));
        canvas.drawRoundRect(rect, radius, radius, mediaPaint);
        canvas.restore();
    }

    private void drawPhoto(Canvas canvas, float left, float top) {
        drawMediaTile(canvas, left, top, dp(14));
        final float cx = left + dp(MEDIA_DP) / 2f;
        final float cy = top + dp(MEDIA_DP) / 2f;
        paint.setColor(0x66000000);
        canvas.drawCircle(cx, cy, dp(24), paint);

        final boolean custom = ExteraConfig.getCustomLoaderRing();
        final long time = ticker.elapsed();
        final boolean animated = PreviewTicker.animationsEnabled();
        final float progress = animated ? PreviewMath.ringProgress(time) : 0.64f;
        final float wave = animated && custom && ExteraConfig.getLoaderRingWave() ? PreviewMath.ringWaveDegrees(time) : 0f;
        ringPaint.setColor(0xffffffff);
        ringPaint.setStrokeWidth(dpf2(ringWidth.set(PreviewMath.ringStrokeDp(custom, ExteraConfig.getLoaderRingThickness()))));
        rect.set(cx - dp(20), cy - dp(20), cx + dp(20), cy + dp(20));
        canvas.drawArc(rect, -90 + wave + (animated ? time % 3600 / 10f : 0f), Math.max(4, 360 * progress), false, ringPaint);

        paint.setColor(0xffffffff);
        paint.setStrokeWidth(dp(2));
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(cx - dp(5), cy - dp(5), cx + dp(5), cy + dp(5), paint);
        canvas.drawLine(cx + dp(5), cy - dp(5), cx - dp(5), cy + dp(5), paint);
    }

    private void drawRoundVideo(Canvas canvas, float left, float top) {
        final float size = dp(MEDIA_DP);
        // The real corner is 16 dp on a full-size video message, so scale it down with the tile.
        final float corner = dpf2(ROUND_SQUARE_RADIUS_DP) * size / Math.max(size, AndroidUtilities.roundMessageSize);
        drawMediaTile(canvas, left, top, lerp(size / 2f, corner, square.set(ExteraConfig.getCameraRoundSquare())));

        final float cx = left + size / 2f;
        final float cy = top + size / 2f;
        playPath.rewind();
        playPath.moveTo(cx - dp(7), cy - dp(10));
        playPath.lineTo(cx + dp(11), cy);
        playPath.lineTo(cx - dp(7), cy + dp(10));
        playPath.close();
        paint.setColor(0xffffffff);
        canvas.drawPath(playPath, paint);
    }
}
