package com.exteragram.messenger.utils;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.content.Intent;

import androidx.core.content.ContextCompat;
import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.utils.ui.UIUtil;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.Components.CombinedDrawable;
import org.telegram.ui.LaunchActivity;

import java.util.ArrayList;
import java.util.List;

/**
 * SET12: own launcher shortcuts. The chosen ones are listed when the app icon is held, and each can be pinned to the
 * Home screen. They are plain intents to the app, not links, so a web page or a message cannot switch a mode.
 */
public final class QuickActions {

    // The order is stored as bits of ExteraConfig.quickActions: add new actions at the end.
    public enum Action {
        VAULT("vault_gallery", IntentsController.VAULT_INTENT, R.drawable.msg_archive, R.string.WgVaultShortcut, R.string.WgVaultOpenGallery),
        STREAMER("streamer_toggle", IntentsController.STREAMER_INTENT, R.drawable.msg_message, R.string.WgStreamerShortcut, R.string.WgStreamerShortcutLong),
        GHOST("ghost_toggle", IntentsController.GHOST_INTENT, R.drawable.msg_stories_stealth, R.string.WgGhostShortcut, R.string.WgGhostShortcutLong),
        FEED("open_feed", IntentsController.FEED_INTENT, R.drawable.ic_feed, R.string.Feed, R.string.WgOpenFeed),
        MUSIC("open_music", IntentsController.MUSIC_INTENT, R.drawable.files_music, R.string.Music, R.string.WgOpenMusic);

        public final String id;
        public final String intent;
        public final int icon;
        public final int title;
        public final int description;

        Action(String id, String intent, int icon, int title, int description) {
            this.id = id;
            this.intent = intent;
            this.icon = icon;
            this.title = title;
            this.description = description;
        }

        /** The Stealth build must not show anything of its own in the launcher. */
        public boolean isAvailable() {
            return !StealthMode.isStealthBuild() && (this != MUSIC || ExteraConfig.getShowMusicTab());
        }

        public boolean isEnabled() {
            return (ExteraConfig.getQuickActions() & 1 << ordinal()) != 0;
        }
    }

    private QuickActions() {
    }

    public static void toggle(Action action) {
        ExteraConfig.setQuickActions(ExteraConfig.getQuickActions() ^ 1 << action.ordinal());
    }

    /** Actions for the menu of the app icon; "New Message" and the plugins safe mode always keep their places. */
    public static List<Action> inMenu(Context context) {
        final int limit = Math.max(0, ShortcutManagerCompat.getMaxShortcutCountPerActivity(context) - 2);
        final ArrayList<Action> actions = new ArrayList<>();
        for (Action action : Action.values()) {
            if (action.isAvailable() && action.isEnabled() && actions.size() < limit) {
                actions.add(action);
            }
        }
        return actions;
    }

    public static ShortcutInfoCompat build(Context context, Action action) {
        final Intent intent = new Intent(context, LaunchActivity.class);
        intent.setAction(action.intent);
        return new ShortcutInfoCompat.Builder(context, action.id)
                .setShortLabel(LocaleController.getString(action.title))
                .setLongLabel(LocaleController.getString(action.description))
                .setIcon(IconCompat.createWithAdaptiveBitmap(UIUtil.drawableToBitmap(new CombinedDrawable(
                        UIUtil.createFabBackground(56, 0xFF58A3DD, 0xFF58A3DD),
                        ContextCompat.getDrawable(context, action.icon).mutate()
                ).setIconSize(dp(24), dp(24)), 192, 192)))
                .setRank(2 + action.ordinal())
                .setIntent(intent)
                .build();
    }

    /** Asks the launcher to put the action on the Home screen; false when the launcher does not support it. */
    public static boolean pin(Context context, Action action) {
        try {
            return ShortcutManagerCompat.isRequestPinShortcutSupported(context)
                    && ShortcutManagerCompat.requestPinShortcut(context, build(context, action), null);
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }
}
