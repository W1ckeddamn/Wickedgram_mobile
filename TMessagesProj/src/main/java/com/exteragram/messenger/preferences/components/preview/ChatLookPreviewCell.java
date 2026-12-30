package com.exteragram.messenger.preferences.components.preview;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;

import com.exteragram.messenger.preferences.components.CustomPreferenceCell;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.Components.LayoutHelper;

/** A small live chat: bubbles, media loader ring, video message shape and input box follow the settings. */
@SuppressLint("ViewConstructor")
public class ChatLookPreviewCell extends FrameLayout implements CustomPreferenceCell {

    private static final int HEIGHT_DP = 262;

    private final PreviewWallpaperView wallpaper;
    private final ChatLookView chat;

    public ChatLookPreviewCell(Context context) {
        super(context);
        wallpaper = new PreviewWallpaperView(context);
        chat = new ChatLookView(context);
        addView(wallpaper, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        addView(chat, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        setContentDescription(LocaleController.getString(R.string.WgChatLookPreview));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(HEIGHT_DP), MeasureSpec.EXACTLY));
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (wallpaper != null) {
            wallpaper.invalidate();
        }
        if (chat != null) {
            chat.invalidate();
        }
    }

    @Override
    public boolean isSameCell(@Nullable Object other) {
        return this == other;
    }
}
