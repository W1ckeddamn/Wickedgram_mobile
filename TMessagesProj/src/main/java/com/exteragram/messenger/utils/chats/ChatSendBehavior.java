package com.exteragram.messenger.utils.chats;

import android.content.Context;
import android.content.SharedPreferences;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.utils.StealthMode;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.UserConfig;

/** Account-isolated store and Stealth-safe resolver for per-chat silent send overrides (MSG08). */
public final class ChatSendBehavior {

    private static final String PREF_PREFIX = "wg_chat_send_";

    private ChatSendBehavior() {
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

    public static int getSilentOverride(int account, long dialogId) {
        if (dialogId == 0L || ApplicationLoader.applicationContext == null) {
            return ChatSendPolicy.SILENT_DEFAULT;
        }
        return prefs(account).getInt("silent_" + dialogId, ChatSendPolicy.SILENT_DEFAULT);
    }

    public static void setSilentOverride(int account, long dialogId, int mode) {
        if (dialogId == 0L || ApplicationLoader.applicationContext == null) {
            return;
        }
        if (mode == ChatSendPolicy.SILENT_DEFAULT) {
            prefs(account).edit().remove("silent_" + dialogId).apply();
        } else {
            prefs(account).edit().putInt("silent_" + dialogId, mode).apply();
        }
    }

    public static boolean shouldSendSilent(int account, long dialogId) {
        if (!StealthMode.isUnlocked()) {
            return false;
        }
        return ChatSendPolicy.shouldSendSilent(
                ExteraConfig.getSilentSendByDefault(),
                getSilentOverride(account, dialogId));
    }
}
