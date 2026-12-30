package com.exteragram.messenger.automation;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.BulletinFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** Account/owner-isolated message automation engine backed by AutomationRuleModel. */
public final class AutomationController implements NotificationCenter.NotificationCenterDelegate {

    private static final String PREF_PREFIX = "wg_automation_";
    private static final String KEY_RULES = "rules";

    private static final AutomationController[] instances = new AutomationController[UserConfig.MAX_ACCOUNT_COUNT];
    private static final Object[] locks = new Object[UserConfig.MAX_ACCOUNT_COUNT];

    static {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            locks[i] = new Object();
        }
    }

    public static AutomationController getInstance(int account) {
        int safeAccount = account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT ? account : 0;
        AutomationController local = instances[safeAccount];
        if (local == null) {
            synchronized (locks[safeAccount]) {
                local = instances[safeAccount];
                if (local == null) {
                    instances[safeAccount] = local = new AutomationController(safeAccount);
                }
            }
        }
        return local;
    }

    private final int currentAccount;
    private final Object stateLock = new Object();
    private final ArrayList<AutomationRuleModel> rules = new ArrayList<>();
    private final AutomationRuleModel.DeduplicationWindow dedup = new AutomationRuleModel.DeduplicationWindow(512);
    private final ConcurrentHashMap<String, MessageObject> pendingGallerySaves = new ConcurrentHashMap<>();

    private long loadedOwnerId = Long.MIN_VALUE;
    private boolean started;

    private AutomationController(int account) {
        this.currentAccount = account;
        ensureLoaded();
    }

    private long currentOwnerId() {
        UserConfig uc = UserConfig.getInstance(currentAccount);
        long id = uc != null ? uc.getClientUserId() : 0L;
        return id != 0L ? id : (long) currentAccount;
    }

    private SharedPreferences prefs() {
        Context context = ApplicationLoader.applicationContext;
        if (context == null) {
            return null;
        }
        return context.getSharedPreferences(PREF_PREFIX + currentOwnerId(), Context.MODE_PRIVATE);
    }

    private void ensureLoaded() {
        long owner = currentOwnerId();
        synchronized (stateLock) {
            if (loadedOwnerId == owner) {
                return;
            }
            loadedOwnerId = owner;
            rules.clear();
            dedup.clear();
            SharedPreferences sp = prefs();
            if (sp == null) {
                return;
            }
            rules.addAll(AutomationRuleModel.decodeList(sp.getString(KEY_RULES, "")));
        }
    }

    private void saveLocked() {
        SharedPreferences sp = prefs();
        if (sp != null) {
            sp.edit().putString(KEY_RULES, AutomationRuleModel.encodeList(rules)).apply();
        }
    }

    public synchronized void start() {
        if (started) {
            return;
        }
        started = true;
        AndroidUtilities.runOnUIThread(() -> {
            NotificationCenter nc = NotificationCenter.getInstance(currentAccount);
            nc.addObserver(this, NotificationCenter.didReceiveNewMessages);
            nc.addObserver(this, NotificationCenter.fileLoaded);
            nc.addObserver(this, NotificationCenter.fileLoadFailed);
        });
    }

    public synchronized void stop() {
        if (!started) {
            return;
        }
        started = false;
        pendingGallerySaves.clear();
        AndroidUtilities.runOnUIThread(() -> {
            NotificationCenter nc = NotificationCenter.getInstance(currentAccount);
            nc.removeObserver(this, NotificationCenter.didReceiveNewMessages);
            nc.removeObserver(this, NotificationCenter.fileLoaded);
            nc.removeObserver(this, NotificationCenter.fileLoadFailed);
        });
    }

    public List<AutomationRuleModel> getRules() {
        ensureLoaded();
        synchronized (stateLock) {
            ArrayList<AutomationRuleModel> out = new ArrayList<>(rules.size());
            for (AutomationRuleModel r : rules) {
                out.add(r.copy());
            }
            return out;
        }
    }

    public int getRulesCount() {
        ensureLoaded();
        synchronized (stateLock) {
            return rules.size();
        }
    }

    public int getEnabledCount() {
        ensureLoaded();
        synchronized (stateLock) {
            int count = 0;
            for (AutomationRuleModel r : rules) {
                if (r.enabled) count++;
            }
            return count;
        }
    }

    public void addOrUpdateRule(AutomationRuleModel rule) {
        if (rule == null) {
            return;
        }
        ensureLoaded();
        AutomationRuleModel copy = rule.copy();
        synchronized (stateLock) {
            for (int i = 0; i < rules.size(); i++) {
                if (rules.get(i).id == copy.id) {
                    rules.set(i, copy);
                    saveLocked();
                    return;
                }
            }
            rules.add(copy);
            saveLocked();
        }
    }

    /** Adds rules from a backup, replacing those with the same id; true when any was switched off. */
    boolean restore(List<AutomationRuleModel> restored) {
        ensureLoaded();
        boolean switchedOff = false;
        synchronized (stateLock) {
            for (AutomationRuleModel rule : restored) {
                int index = -1;
                for (int i = 0; i < rules.size() && index < 0; i++) {
                    if (rules.get(i).id == rule.id) index = i;
                }
                AutomationRuleModel next = AutomationBackup.restoredRule(rule, index >= 0 ? rules.get(index) : null);
                switchedOff |= rule.enabled && !next.enabled;
                if (index >= 0) {
                    rules.set(index, next);
                } else {
                    rules.add(next);
                }
            }
            saveLocked();
        }
        return switchedOff;
    }

    public void deleteRule(long ruleId) {
        ensureLoaded();
        synchronized (stateLock) {
            for (int i = 0; i < rules.size(); i++) {
                if (rules.get(i).id == ruleId) {
                    rules.remove(i);
                    saveLocked();
                    return;
                }
            }
        }
    }

    public void toggleRule(long ruleId, boolean enabled) {
        ensureLoaded();
        synchronized (stateLock) {
            for (int i = 0; i < rules.size(); i++) {
                if (rules.get(i).id == ruleId) {
                    rules.get(i).enabled = enabled;
                    saveLocked();
                    return;
                }
            }
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (account != currentAccount) {
            return;
        }
        if (id == NotificationCenter.fileLoaded) {
            String fileName = args != null && args.length > 0 && args[0] instanceof String s ? s : null;
            if (fileName != null) {
                MessageObject pending = pendingGallerySaves.remove(fileName);
                if (pending != null) {
                    File file = args.length > 1 && args[1] instanceof File f && f.exists()
                            ? f
                            : FileLoader.getInstance(currentAccount).getPathToMessage(pending.messageOwner);
                    if (file != null && file.exists()) {
                        MediaController.saveFile(file.getAbsolutePath(), ApplicationLoader.applicationContext, pending.isVideo() ? 1 : 0, null, null);
                    }
                }
            }
            return;
        }
        if (id == NotificationCenter.fileLoadFailed) {
            String fileName = args != null && args.length > 0 && args[0] instanceof String s ? s : null;
            if (fileName != null) {
                pendingGallerySaves.remove(fileName);
            }
            return;
        }
        if (id != NotificationCenter.didReceiveNewMessages) {
            return;
        }
        if (args == null || args.length <= 1 || Boolean.TRUE.equals(args.length > 2 ? args[2] : null)) {
            return;
        }
        if (!(args[1] instanceof ArrayList<?> rawList) || rawList.isEmpty()) {
            return;
        }
        List<AutomationRuleModel> snapshot;
        ensureLoaded();
        synchronized (stateLock) {
            if (rules.isEmpty()) {
                return;
            }
            snapshot = new ArrayList<>(rules.size());
            for (AutomationRuleModel r : rules) {
                if (r.enabled) {
                    snapshot.add(r.copy());
                }
            }
        }
        if (snapshot.isEmpty()) {
            return;
        }
        for (int i = 0; i < rawList.size(); i++) {
            Object item = rawList.get(i);
            if (item instanceof MessageObject msg) {
                evaluateMessage(msg, snapshot);
            }
        }
    }

    private void evaluateMessage(MessageObject msg, List<AutomationRuleModel> activeRules) {
        if (msg == null || msg.isOut() || msg.isOutOwner()) {
            return;
        }
        long dialogId = msg.getDialogId();
        AutomationRuleModel.MediaType mediaType = resolveMediaType(msg);
        String text = AutomationFacade.extractText(msg);
        String caption = AutomationFacade.extractCaption(msg);

        for (int i = 0; i < activeRules.size(); i++) {
            AutomationRuleModel rule = activeRules.get(i);
            if (rule.matches(false, dialogId, mediaType, text, caption)
                    && dedup.markIfNew(rule.id, dialogId, msg.getId())) {
                executeRule(rule, msg);
            }
        }
    }

    private static AutomationRuleModel.MediaType resolveMediaType(MessageObject msg) {
        if (msg.isPhoto()) {
            return AutomationRuleModel.MediaType.PHOTO;
        }
        if (msg.isRoundVideo() || msg.isVoice()) {
            return AutomationRuleModel.MediaType.VOICE_ROUND;
        }
        if (msg.isVideo()) {
            return AutomationRuleModel.MediaType.VIDEO;
        }
        if (msg.isDocument()) {
            return AutomationRuleModel.MediaType.DOCUMENT;
        }
        return AutomationRuleModel.MediaType.ANY;
    }

    private void executeRule(AutomationRuleModel rule, MessageObject msg) {
        FileLog.d("WickedgramAutomation: executing rule='" + rule.name + "' msg=" + msg.getId() + " dialog=" + msg.getDialogId());

        if (rule.saveToSaved) {
            long clientUserId = UserConfig.getInstance(currentAccount).getClientUserId();
            if (clientUserId != 0L) {
                ArrayList<MessageObject> list = new ArrayList<>(1);
                list.add(msg);
                SendMessagesHelper.getInstance(currentAccount).sendMessage(list, clientUserId, false, false, true, 0, 0);
            }
        }

        if (rule.forwardToChatId != 0L) {
            ArrayList<MessageObject> list = new ArrayList<>(1);
            list.add(msg);
            SendMessagesHelper.getInstance(currentAccount).sendMessage(list, rule.forwardToChatId, false, false, true, 0, 0);
        }

        if (rule.markAsRead) {
            int date = msg.messageOwner != null ? msg.messageOwner.date : (int) (System.currentTimeMillis() / 1000L);
            MessagesController.getInstance(currentAccount).markDialogAsRead(msg.getDialogId(), msg.getId(), 0, date, false, 0L, 0, true, 0);
        }

        if (rule.saveToGallery && (msg.isPhoto() || msg.isVideo())) {
            File file = FileLoader.getInstance(currentAccount).getPathToMessage(msg.messageOwner);
            if (file != null && file.exists()) {
                MediaController.saveFile(file.getAbsolutePath(), ApplicationLoader.applicationContext, msg.isVideo() ? 1 : 0, null, null);
            } else if (msg.messageOwner != null) {
                TLRPC.Document doc = msg.getDocument();
                if (doc != null) {
                    String attachName = FileLoader.getAttachFileName(doc);
                    if (attachName != null && !attachName.isEmpty()) {
                        pendingGallerySaves.put(attachName, msg);
                        FileLoader.getInstance(currentAccount).loadFile(doc, msg, FileLoader.PRIORITY_NORMAL, 0);
                    }
                } else if (msg.photoThumbs != null && msg.photoThumbsObject instanceof TLRPC.Photo photo) {
                    TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(msg.photoThumbs, AndroidUtilities.getPhotoSize());
                    if (size != null) {
                        String attachName = FileLoader.getAttachFileName(size);
                        if (attachName != null && !attachName.isEmpty()) {
                            pendingGallerySaves.put(attachName, msg);
                            FileLoader.getInstance(currentAccount).loadFile(ImageLocation.getForPhoto(size, photo), msg, null, FileLoader.PRIORITY_NORMAL, 0);
                        }
                    }
                }
            }
        }

        if (rule.priorityNotify) {
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    BulletinFactory factory = BulletinFactory.global();
                    if (factory != null) {
                        String name = rule.name != null && !rule.name.isEmpty() ? rule.name : LocaleController.getString(R.string.WgAutomationRule);
                        String text = LocaleController.formatString(R.string.WgAutomationTriggered, name);
                        factory.createSimpleBulletin(R.raw.chats_infotip, text).show();
                    }
                } catch (Exception e) {
                    FileLog.e(e);
                }
            });
        }
    }
}
