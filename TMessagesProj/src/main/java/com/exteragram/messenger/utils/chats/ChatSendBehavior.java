package com.exteragram.messenger.utils.chats;

import android.content.Context;
import android.content.SharedPreferences;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.utils.StealthMode;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.UserConfig;

/** Account-isolated store and Stealth-safe resolver for per-chat send overrides (MSG08, CAM19, SET06). */
public final class ChatSendBehavior {

    private static final String PREF_PREFIX = "wg_chat_send_";

    private ChatSendBehavior() {
    }

    /** Name of the backup section; each account is stored there under its own id. */
    public static final String BACKUP_NAME = "wg_chat_send";

    public static String exportState(int account) {
        return ChatSendPolicy.encodeChatChoices(prefs(account).getAll());
    }

    /** Adds the choices from a backup; chats that are not in it keep theirs. */
    public static void importState(int account, String raw) {
        final java.util.Map<String, Integer> choices = ChatSendPolicy.decodeChatChoices(raw);
        if (choices == null) {
            return;
        }
        final SharedPreferences.Editor editor = prefs(account).edit();
        choices.forEach(editor::putInt);
        editor.apply();
    }

    public static void reset(int account) {
        prefs(account).edit().clear().apply();
    }

    private static long ownerIdFor(int account) {
        int safe = account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT ? account : 0;
        UserConfig uc = UserConfig.getInstance(safe);
        long id = uc != null ? uc.getClientUserId() : 0L;
        return id != 0L ? id : (long) safe;
    }

    private static SharedPreferences prefs(int account) {
        return ApplicationLoader.applicationContext.getSharedPreferences(
                PREF_PREFIX + ownerIdFor(account), Context.MODE_PRIVATE);
    }

    private static int getOverride(int account, long dialogId, String keyPrefix, int defaultVal) {
        if (dialogId == 0L || ApplicationLoader.applicationContext == null) {
            return defaultVal;
        }
        return prefs(account).getInt(keyPrefix + dialogId, defaultVal);
    }

    private static void setOverride(int account, long dialogId, String keyPrefix, int defaultVal, int mode) {
        if (dialogId == 0L || ApplicationLoader.applicationContext == null) {
            return;
        }
        if (mode == defaultVal) {
            prefs(account).edit().remove(keyPrefix + dialogId).apply();
        } else {
            prefs(account).edit().putInt(keyPrefix + dialogId, mode).apply();
        }
    }

    public static int getSilentOverride(int account, long dialogId) {
        return getOverride(account, dialogId, "silent_", ChatSendPolicy.SILENT_DEFAULT);
    }

    public static void setSilentOverride(int account, long dialogId, int mode) {
        setOverride(account, dialogId, "silent_", ChatSendPolicy.SILENT_DEFAULT, mode);
    }

    public static boolean shouldSendSilent(int account, long dialogId) {
        if (!StealthMode.isUnlocked()) {
            return false;
        }
        return ChatSendPolicy.shouldSendSilent(
                ExteraConfig.getSilentSendByDefault(),
                getSilentOverride(account, dialogId));
    }

    public static int getPhotoOverride(int account, long dialogId) {
        return getOverride(account, dialogId, "photo_size_", ChatSendPolicy.PHOTO_DEFAULT);
    }

    public static void setPhotoOverride(int account, long dialogId, int mode) {
        setOverride(account, dialogId, "photo_size_", ChatSendPolicy.PHOTO_DEFAULT, mode);
    }

    /** Photo size choice that applies while sending; the general setting in locked Stealth. */
    public static int activePhotoOverride(int account, long dialogId) {
        return StealthMode.isUnlocked() ? getPhotoOverride(account, dialogId) : ChatSendPolicy.PHOTO_DEFAULT;
    }

    public static int getVideoAsDocumentOverride(int account, long dialogId) {
        return getOverride(account, dialogId, "video_doc_", ChatSendPolicy.VIDEO_DOC_DEFAULT);
    }

    public static void setVideoAsDocumentOverride(int account, long dialogId, int mode) {
        setOverride(account, dialogId, "video_doc_", ChatSendPolicy.VIDEO_DOC_DEFAULT, mode);
    }

    public static boolean shouldSendVideoAsDocument(int account, long dialogId) {
        return ChatSendPolicy.shouldSendVideoAsDocument(
                StealthMode.isUnlocked(),
                ExteraConfig.getSendVideoAsDocument(),
                getVideoAsDocumentOverride(account, dialogId));
    }
}
