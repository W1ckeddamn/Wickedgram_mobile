package com.exteragram.messenger.vault;

import android.content.Context;
import android.content.SharedPreferences;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.StatsController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Owner-isolated policy bridge and per-chat override store for Media Vault & Anti-Delete (8A). */
public final class VaultPreferences {

    private static final String PREF_CHATS_PREFIX = "wg_vault_chats_";

    private static final VaultPreferences[] instances = new VaultPreferences[UserConfig.MAX_ACCOUNT_COUNT];
    private static final Object[] locks = new Object[UserConfig.MAX_ACCOUNT_COUNT];

    static {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            locks[i] = new Object();
        }
    }

    public static VaultPreferences getInstance(int account) {
        int safe = account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT ? account : 0;
        VaultPreferences local = instances[safe];
        if (local == null) {
            synchronized (locks[safe]) {
                local = instances[safe];
                if (local == null) {
                    instances[safe] = local = new VaultPreferences(safe);
                }
            }
        }
        return local;
    }

    private final int currentAccount;

    private VaultPreferences(int account) {
        this.currentAccount = account;
    }

    public long currentOwnerId() {
        UserConfig uc = UserConfig.getInstance(currentAccount);
        long id = uc != null ? uc.getClientUserId() : 0L;
        return id != 0L ? id : (long) currentAccount;
    }

    private SharedPreferences chatPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(
                PREF_CHATS_PREFIX + currentOwnerId(), Context.MODE_PRIVATE);
    }

    public static VaultPolicy.PolicyConfig buildGlobalPolicy() {
        VaultPolicy.PolicyConfig c = new VaultPolicy.PolicyConfig();
        c.antiDeleteEnabled = ExteraConfig.getSaveAntiDeleteText();
        c.saveEditHistory = ExteraConfig.getSaveEditHistory();
        c.saveForBots = ExteraConfig.getVaultSaveForBots();
        c.scopeDms = ExteraConfig.getVaultScopeDms();
        c.scopeGroups = ExteraConfig.getVaultScopeGroups();
        c.scopeChannels = ExteraConfig.getVaultScopeChannels();
        c.scopeArchived = ExteraConfig.getVaultScopeArchived();
        c.archiveChannelComments = ExteraConfig.getVaultArchiveChannelComments();
        c.savePhotos = ExteraConfig.getVaultSavePhotos();
        c.saveVideos = ExteraConfig.getVaultSaveVideos();
        c.saveVoiceRounds = ExteraConfig.getVaultSaveVoiceRounds();
        c.saveFiles = ExteraConfig.getVaultSaveFiles();
        c.autoDownloadVault = ExteraConfig.getVaultAutoDownload();
        c.onlyWifi = ExteraConfig.getVaultAutoDownloadOnlyWifi();
        c.maxSizeMb = ExteraConfig.getVaultAutoDownloadMaxSizeMb();
        c.ttlDays = ExteraConfig.getVaultTtlDays();
        c.maxSizeGb = ExteraConfig.getVaultMaxSizeGb();
        c.backgroundArchiverEnabled = ExteraConfig.getVaultBackgroundArchiverEnabled();
        c.backgroundArchiverMode = ExteraConfig.getVaultBackgroundArchiverMode();
        return c;
    }

    public static void applyPreset(int preset) {
        ExteraConfig.setVaultPreset(preset);
        if (preset == VaultPolicy.PRESET_CUSTOM) {
            return;
        }
        VaultPolicy.PolicyConfig p = VaultPolicy.configForPreset(preset);
        ExteraConfig.setVaultScopeDms(p.scopeDms);
        ExteraConfig.setVaultScopeGroups(p.scopeGroups);
        ExteraConfig.setVaultScopeChannels(p.scopeChannels);
        ExteraConfig.setVaultSaveForBots(p.saveForBots);
        ExteraConfig.setVaultScopeArchived(p.scopeArchived);
        ExteraConfig.setVaultArchiveChannelComments(p.archiveChannelComments);
        ExteraConfig.setVaultSavePhotos(p.savePhotos);
        ExteraConfig.setVaultSaveVideos(p.saveVideos);
        ExteraConfig.setVaultSaveVoiceRounds(p.saveVoiceRounds);
        ExteraConfig.setVaultSaveFiles(p.saveFiles);
        ExteraConfig.setVaultAutoDownloadMaxSizeMb(p.maxSizeMb);
    }

    public VaultPolicy.ChatOverride getChatOverride(long dialogId) {
        VaultPolicy.ChatOverride o = new VaultPolicy.ChatOverride();
        if (dialogId == 0L || ApplicationLoader.applicationContext == null) {
            return o;
        }
        SharedPreferences sp = chatPrefs();
        o.mode = sp.getInt("mode_" + dialogId, VaultPolicy.MODE_DEFAULT);
        o.allowPhoto = sp.getBoolean("photos_" + dialogId, true);
        o.allowVideo = sp.getBoolean("videos_" + dialogId, true);
        o.allowVoiceRound = sp.getBoolean("voices_" + dialogId, true);
        o.allowDocument = sp.getBoolean("docs_" + dialogId, true);
        o.maxSizeMb = sp.getInt("max_size_" + dialogId, 0);
        o.neverExpire = sp.getBoolean("never_expire_" + dialogId, false);
        return o;
    }

    public void setChatMode(long dialogId, int mode) {
        chatPrefs().edit().putInt("mode_" + dialogId, mode).apply();
    }

    public void setChatTypeAllowed(long dialogId, VaultPolicy.MediaKind media, boolean allowed) {
        String key = switch (media) {
            case PHOTO -> "photos_" + dialogId;
            case VIDEO -> "videos_" + dialogId;
            case VOICE_ROUND -> "voices_" + dialogId;
            case DOCUMENT -> "docs_" + dialogId;
            default -> null;
        };
        if (key != null) {
            chatPrefs().edit().putBoolean(key, allowed).apply();
        }
    }

    public void setChatMaxSizeMb(long dialogId, int maxSizeMb) {
        chatPrefs().edit().putInt("max_size_" + dialogId, maxSizeMb).apply();
    }

    public void setChatNeverExpire(long dialogId, boolean neverExpire) {
        chatPrefs().edit().putBoolean("never_expire_" + dialogId, neverExpire).apply();
    }

    public boolean isChatNeverExpire(long dialogId) {
        return dialogId != 0L && chatPrefs().getBoolean("never_expire_" + dialogId, false);
    }

    public void clearChatOverride(long dialogId) {
        chatPrefs().edit()
                .remove("mode_" + dialogId)
                .remove("photos_" + dialogId)
                .remove("videos_" + dialogId)
                .remove("voices_" + dialogId)
                .remove("docs_" + dialogId)
                .remove("max_size_" + dialogId)
                .remove("never_expire_" + dialogId)
                .apply();
    }

    public List<Long> getDialogsWithOverrides() {
        Map<String, ?> all = chatPrefs().getAll();
        Set<Long> ids = new LinkedHashSet<>();
        for (String key : all.keySet()) {
            int idx = key.lastIndexOf('_');
            if (idx > 0 && idx < key.length() - 1) {
                try {
                    long did = Long.parseLong(key.substring(idx + 1));
                    if (did != 0L && getChatOverride(did).hasCustomizations()) {
                        ids.add(did);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return new ArrayList<>(ids);
    }

    public VaultPolicy.ChatKind resolveChatKind(long dialogId, TLRPC.Message message) {
        if (DialogObject.isUserDialog(dialogId)) {
            TLRPC.User user = MessagesController.getInstance(currentAccount).getUser(dialogId);
            if (user != null && user.bot) {
                return VaultPolicy.ChatKind.BOT;
            }
            return VaultPolicy.ChatKind.DM;
        }
        if (DialogObject.isEncryptedDialog(dialogId)) {
            return VaultPolicy.ChatKind.DM;
        }
        TLRPC.Chat chat = MessagesController.getInstance(currentAccount).getChat(-dialogId);
        if (chat != null && ChatObject.isChannel(chat) && !chat.megagroup) {
            return VaultPolicy.ChatKind.CHANNEL;
        }
        return VaultPolicy.ChatKind.GROUP;
    }

    public boolean isDialogArchived(long dialogId) {
        TLRPC.Dialog dialog = MessagesController.getInstance(currentAccount).dialogs_dict.get(dialogId);
        return dialog != null && dialog.folder_id == 1;
    }

    public static VaultPolicy.MediaKind resolveMediaKind(TLRPC.Message message) {
        if (message == null || message.media == null || message.media instanceof TLRPC.TL_messageMediaEmpty) {
            return VaultPolicy.MediaKind.NONE;
        }
        if (MessageObject.isStickerMessage(message) || MessageObject.isAnimatedStickerMessage(message)) {
            return VaultPolicy.MediaKind.STICKER;
        }
        if (MessageObject.isPhoto(message)) {
            return VaultPolicy.MediaKind.PHOTO;
        }
        if (MessageObject.isVideoMessage(message)) {
            return VaultPolicy.MediaKind.VIDEO;
        }
        if (MessageObject.isVoiceMessage(message) || MessageObject.isRoundVideoMessage(message)) {
            return VaultPolicy.MediaKind.VOICE_ROUND;
        }
        if (message.media instanceof TLRPC.TL_messageMediaDocument) {
            return VaultPolicy.MediaKind.DOCUMENT;
        }
        return VaultPolicy.MediaKind.NONE;
    }

    public boolean isChannelComment(long dialogId, TLRPC.Message message) {
        if (dialogId >= 0L || DialogObject.isEncryptedDialog(dialogId)) {
            return false;
        }
        TLRPC.Chat chat = MessagesController.getInstance(currentAccount).getChat(-dialogId);
        if (chat == null || !chat.megagroup) {
            return false;
        }
        TLRPC.ChatFull full = MessagesController.getInstance(currentAccount).getChatFull(chat.id);
        if (full != null && full.linked_chat_id != 0L) {
            return true;
        }
        if (message != null) {
            if (message.reply_to != null && message.reply_to.reply_to_top_id != 0 && !chat.forum) {
                return true;
            }
            if (message.from_id instanceof TLRPC.TL_peerChannel
                    && message.fwd_from != null
                    && message.fwd_from.channel_post != 0) {
                return true;
            }
        }
        return false;
    }

    public boolean isChatAntiDelete(long dialogId) {
        if (dialogId == 0L) {
            return false;
        }
        VaultPolicy.PolicyConfig cfg = buildGlobalPolicy();
        VaultPolicy.ChatOverride override = getChatOverride(dialogId);
        VaultPolicy.ChatKind kind = resolveChatKind(dialogId, null);
        boolean archived = isDialogArchived(dialogId);
        boolean comment = isChannelComment(dialogId, null);
        return VaultPolicy.isAntiDeleteActive(cfg, override, kind, archived, comment);
    }

    public boolean shouldKeepDeletedVisibleInChat(long dialogId) {
        return StealthPolicy.shouldKeepDeletedVisibleInChat(
                com.exteragram.messenger.utils.StealthMode.isStealthBuild(),
                com.exteragram.messenger.utils.StealthMode.isUnlocked(),
                isChatAntiDelete(dialogId));
    }

    public boolean shouldArchiveSecretMedia(long dialogId) {
        // In the masked Stealth view the toggle is out of reach, so disappearing media is always kept underneath.
        return dialogId != 0L && StealthPolicy.shouldArchiveSecretMediaSilently(
                ExteraConfig.getKeepSecretMedia() || com.exteragram.messenger.utils.StealthMode.isMasked(),
                isChatAntiDelete(dialogId));
    }

    public boolean canVaultDownload(long dialogId, TLRPC.Message message) {
        if (dialogId == 0L || message == null) {
            return false;
        }
        VaultPolicy.PolicyConfig cfg = buildGlobalPolicy();
        VaultPolicy.ChatOverride override = getChatOverride(dialogId);
        VaultPolicy.ChatKind kind = resolveChatKind(dialogId, message);
        VaultPolicy.MediaKind media = resolveMediaKind(message);
        boolean archived = isDialogArchived(dialogId);
        boolean comment = isChannelComment(dialogId, message);
        boolean wifi = ApplicationLoader.getAutodownloadNetworkType() == StatsController.TYPE_WIFI;
        MessageObject obj = new MessageObject(currentAccount, message, false, false);
        long size = obj.getSize();
        return VaultPolicy.canVaultMedia(cfg, override, kind, media, size, archived, comment, wifi);
    }
}
