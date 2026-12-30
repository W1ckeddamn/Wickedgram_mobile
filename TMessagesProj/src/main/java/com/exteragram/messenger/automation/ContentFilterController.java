package com.exteragram.messenger.automation;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.PatternSyntaxException;

/** Account/owner-isolated message content filtering controller backed by ContentFilterPolicy. */
public final class ContentFilterController {

    private static final String PREF_PREFIX = "wg_content_filter_";
    private static final String KEY_ENABLED = "filter_enabled";
    private static final String KEY_CHANNELS = "filter_channels";
    private static final String KEY_GROUPS = "filter_groups";
    private static final String KEY_DMS = "filter_dms";
    private static final String KEY_PRESET_CRYPTO = "preset_crypto";
    private static final String KEY_PRESET_LINKS = "preset_links";
    private static final String KEY_KEYWORDS = "filter_keywords";
    private static final String KEY_REGEX = "filter_regex";
    private static final String KEY_FILTERED_COUNT = "filtered_count";

    private static final ContentFilterController[] instances = new ContentFilterController[UserConfig.MAX_ACCOUNT_COUNT];
    private static final Object[] locks = new Object[UserConfig.MAX_ACCOUNT_COUNT];

    static {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            locks[i] = new Object();
        }
    }

    public static ContentFilterController getInstance(int account) {
        int safeAccount = account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT ? account : 0;
        ContentFilterController local = instances[safeAccount];
        if (local == null) {
            synchronized (locks[safeAccount]) {
                local = instances[safeAccount];
                if (local == null) {
                    instances[safeAccount] = local = new ContentFilterController(safeAccount);
                }
            }
        }
        return local;
    }

    private final int currentAccount;
    private final Object stateLock = new Object();
    private final AtomicInteger filteredCount = new AtomicInteger(0);
    private final AtomicInteger rulesVersion = new AtomicInteger(1);

    private long loadedOwnerId = Long.MIN_VALUE;
    private boolean enabled;
    private boolean filterChannels = true;
    private boolean filterGroups = true;
    private boolean filterDms = false;
    private boolean presetCrypto = false;
    private boolean presetLinks = false;
    private List<String> keywords = Collections.emptyList();
    private List<String> regexPatterns = Collections.emptyList();
    private volatile ContentFilterPolicy policy = new ContentFilterPolicy(false, true, true, false, false, false, List.of(), List.of());

    private ContentFilterController(int account) {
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
            SharedPreferences sp = prefs();
            if (sp == null) {
                rebuildPolicyLocked();
                return;
            }
            enabled = sp.getBoolean(KEY_ENABLED, false);
            filterChannels = sp.getBoolean(KEY_CHANNELS, true);
            filterGroups = sp.getBoolean(KEY_GROUPS, true);
            filterDms = sp.getBoolean(KEY_DMS, false);
            presetCrypto = sp.getBoolean(KEY_PRESET_CRYPTO, false);
            presetLinks = sp.getBoolean(KEY_PRESET_LINKS, false);
            filteredCount.set(sp.getInt(KEY_FILTERED_COUNT, 0));

            Set<String> kwSet = sp.getStringSet(KEY_KEYWORDS, null);
            ArrayList<String> kws = new ArrayList<>();
            if (kwSet != null) {
                for (String s : kwSet) {
                    if (s != null && !s.trim().isEmpty()) {
                        kws.add(s.trim());
                    }
                }
            }
            keywords = Collections.unmodifiableList(kws);

            Set<String> rgxSet = sp.getStringSet(KEY_REGEX, null);
            ArrayList<String> rgxs = new ArrayList<>();
            if (rgxSet != null) {
                for (String s : rgxSet) {
                    if (s != null && ContentFilterPolicy.tryCompile(s) != null) {
                        rgxs.add(s.trim());
                    }
                }
            }
            regexPatterns = Collections.unmodifiableList(rgxs);
            rebuildPolicyLocked();
        }
    }

    private void rebuildPolicyLocked() {
        policy = new ContentFilterPolicy(
                enabled,
                filterChannels,
                filterGroups,
                filterDms,
                presetCrypto,
                presetLinks,
                keywords,
                regexPatterns
        );
        rulesVersion.incrementAndGet();
    }

    void fill(AutomationBackup state) {
        ensureLoaded();
        synchronized (stateLock) {
            state.filterEnabled = enabled;
            state.filterChannels = filterChannels;
            state.filterGroups = filterGroups;
            state.filterDms = filterDms;
            state.presetCrypto = presetCrypto;
            state.presetLinks = presetLinks;
            state.filterKeywords = keywords;
            state.filterRegex = regexPatterns;
        }
    }

    /** Switches come from the backup, its words and patterns are added to the present ones. */
    void restore(AutomationBackup state) {
        ensureLoaded();
        synchronized (stateLock) {
            enabled = state.filterEnabled;
            filterChannels = state.filterChannels;
            filterGroups = state.filterGroups;
            filterDms = state.filterDms;
            presetCrypto = state.presetCrypto;
            presetLinks = state.presetLinks;
            LinkedHashSet<String> words = new LinkedHashSet<>(keywords);
            words.addAll(state.filterKeywords);
            keywords = Collections.unmodifiableList(new ArrayList<>(words));
            LinkedHashSet<String> patterns = new LinkedHashSet<>(regexPatterns);
            patterns.addAll(state.filterRegex);
            regexPatterns = Collections.unmodifiableList(new ArrayList<>(patterns));
            SharedPreferences sp = prefs();
            if (sp != null) {
                sp.edit()
                        .putBoolean(KEY_ENABLED, enabled)
                        .putBoolean(KEY_CHANNELS, filterChannels)
                        .putBoolean(KEY_GROUPS, filterGroups)
                        .putBoolean(KEY_DMS, filterDms)
                        .putBoolean(KEY_PRESET_CRYPTO, presetCrypto)
                        .putBoolean(KEY_PRESET_LINKS, presetLinks)
                        .putStringSet(KEY_KEYWORDS, words)
                        .putStringSet(KEY_REGEX, patterns)
                        .apply();
            }
            rebuildPolicyLocked();
        }
        notifyChanged();
    }

    private void notifyChanged() {
        AndroidUtilities.runOnUIThread(() -> NotificationCenter.getInstance(currentAccount)
                .postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL));
    }

    public boolean isEnabled() {
        ensureLoaded();
        return policy.enabled;
    }

    public void setEnabled(boolean value) {
        ensureLoaded();
        synchronized (stateLock) {
            enabled = value;
            SharedPreferences sp = prefs();
            if (sp != null) sp.edit().putBoolean(KEY_ENABLED, value).apply();
            rebuildPolicyLocked();
        }
        notifyChanged();
    }

    public boolean isFilterChannels() {
        ensureLoaded();
        return filterChannels;
    }

    public void setFilterChannels(boolean value) {
        ensureLoaded();
        synchronized (stateLock) {
            filterChannels = value;
            SharedPreferences sp = prefs();
            if (sp != null) sp.edit().putBoolean(KEY_CHANNELS, value).apply();
            rebuildPolicyLocked();
        }
        notifyChanged();
    }

    public boolean isFilterGroups() {
        ensureLoaded();
        return filterGroups;
    }

    public void setFilterGroups(boolean value) {
        ensureLoaded();
        synchronized (stateLock) {
            filterGroups = value;
            SharedPreferences sp = prefs();
            if (sp != null) sp.edit().putBoolean(KEY_GROUPS, value).apply();
            rebuildPolicyLocked();
        }
        notifyChanged();
    }

    public boolean isFilterDms() {
        ensureLoaded();
        return filterDms;
    }

    public void setFilterDms(boolean value) {
        ensureLoaded();
        synchronized (stateLock) {
            filterDms = value;
            SharedPreferences sp = prefs();
            if (sp != null) sp.edit().putBoolean(KEY_DMS, value).apply();
            rebuildPolicyLocked();
        }
        notifyChanged();
    }

    public boolean isPresetCrypto() {
        ensureLoaded();
        return presetCrypto;
    }

    public void setPresetCrypto(boolean value) {
        ensureLoaded();
        synchronized (stateLock) {
            presetCrypto = value;
            SharedPreferences sp = prefs();
            if (sp != null) sp.edit().putBoolean(KEY_PRESET_CRYPTO, value).apply();
            rebuildPolicyLocked();
        }
        notifyChanged();
    }

    public boolean isPresetLinks() {
        ensureLoaded();
        return presetLinks;
    }

    public void setPresetLinks(boolean value) {
        ensureLoaded();
        synchronized (stateLock) {
            presetLinks = value;
            SharedPreferences sp = prefs();
            if (sp != null) sp.edit().putBoolean(KEY_PRESET_LINKS, value).apply();
            rebuildPolicyLocked();
        }
        notifyChanged();
    }

    public List<String> getKeywords() {
        ensureLoaded();
        return keywords;
    }

    public boolean addKeyword(String keyword) {
        if (TextUtils.isEmpty(keyword)) {
            return false;
        }
        String trimmed = keyword.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        ensureLoaded();
        boolean added;
        synchronized (stateLock) {
            LinkedHashSet<String> set = new LinkedHashSet<>(keywords);
            added = set.add(trimmed);
            if (added) {
                keywords = Collections.unmodifiableList(new ArrayList<>(set));
                SharedPreferences sp = prefs();
                if (sp != null) sp.edit().putStringSet(KEY_KEYWORDS, set).apply();
                rebuildPolicyLocked();
            }
        }
        if (added) notifyChanged();
        return added;
    }

    public void removeKeyword(String keyword) {
        if (TextUtils.isEmpty(keyword)) {
            return;
        }
        ensureLoaded();
        boolean removed;
        synchronized (stateLock) {
            LinkedHashSet<String> set = new LinkedHashSet<>(keywords);
            removed = set.remove(keyword);
            if (removed) {
                keywords = Collections.unmodifiableList(new ArrayList<>(set));
                SharedPreferences sp = prefs();
                if (sp != null) sp.edit().putStringSet(KEY_KEYWORDS, set).apply();
                rebuildPolicyLocked();
            }
        }
        if (removed) notifyChanged();
    }

    public List<String> getRegexPatterns() {
        ensureLoaded();
        return regexPatterns;
    }

    public boolean addRegexPattern(String regex) throws PatternSyntaxException {
        ContentFilterPolicy.validateAndCompile(regex);
        String trimmed = regex.trim();
        ensureLoaded();
        boolean added;
        synchronized (stateLock) {
            LinkedHashSet<String> set = new LinkedHashSet<>(regexPatterns);
            added = set.add(trimmed);
            if (added) {
                regexPatterns = Collections.unmodifiableList(new ArrayList<>(set));
                SharedPreferences sp = prefs();
                if (sp != null) sp.edit().putStringSet(KEY_REGEX, set).apply();
                rebuildPolicyLocked();
            }
        }
        if (added) notifyChanged();
        return added;
    }

    public void removeRegexPattern(String regex) {
        if (TextUtils.isEmpty(regex)) {
            return;
        }
        ensureLoaded();
        boolean removed;
        synchronized (stateLock) {
            LinkedHashSet<String> set = new LinkedHashSet<>(regexPatterns);
            removed = set.remove(regex);
            if (removed) {
                regexPatterns = Collections.unmodifiableList(new ArrayList<>(set));
                SharedPreferences sp = prefs();
                if (sp != null) sp.edit().putStringSet(KEY_REGEX, set).apply();
                rebuildPolicyLocked();
            }
        }
        if (removed) notifyChanged();
    }

    public int getRulesCount() {
        ensureLoaded();
        int count = keywords.size() + regexPatterns.size();
        if (presetCrypto) count++;
        if (presetLinks) count++;
        return count;
    }

    public int getFilteredCount() {
        ensureLoaded();
        return filteredCount.get();
    }

    public void resetFilteredCount() {
        ensureLoaded();
        filteredCount.set(0);
        SharedPreferences sp = prefs();
        if (sp != null) sp.edit().putInt(KEY_FILTERED_COUNT, 0).apply();
    }

    private void incrementFilteredCount() {
        int count = filteredCount.incrementAndGet();
        if (count % 5 == 0 || count == 1) {
            SharedPreferences sp = prefs();
            if (sp != null) sp.edit().putInt(KEY_FILTERED_COUNT, count).apply();
        }
    }

    public boolean isMessageFiltered(MessageObject messageObject) {
        if (messageObject == null) {
            return false;
        }
        ensureLoaded();
        ContentFilterPolicy currentPolicy = policy;
        if (!currentPolicy.enabled) {
            return false;
        }
        final int version = rulesVersion.get();
        String text = AutomationFacade.extractText(messageObject);
        String caption = AutomationFacade.extractCaption(messageObject);
        final int textHash = (text != null ? text.hashCode() : 0) * 31 + (caption != null ? caption.hashCode() : 0);
        if (messageObject.wgFilterVersion == version && messageObject.wgFilterTextHash == textHash) {
            return messageObject.wgFilterResult;
        }

        ChatScope scope = resolveScope(messageObject);
        List<String> urls = AutomationFacade.extractUrls(messageObject, text);
        boolean matched = currentPolicy.matches(
                messageObject.isOut() || messageObject.isOutOwner(),
                scope,
                text,
                caption,
                urls
        );
        if (matched && messageObject.wgFilterVersion != version) {
            incrementFilteredCount();
        }
        messageObject.wgFilterVersion = version;
        messageObject.wgFilterTextHash = textHash;
        messageObject.wgFilterResult = matched;
        return matched;
    }

    private ChatScope resolveScope(MessageObject messageObject) {
        long dialogId = messageObject.getDialogId();
        if (DialogObject.isUserDialog(dialogId)) {
            return ChatScope.PRIVATE;
        }
        if (DialogObject.isChatDialog(dialogId)) {
            TLRPC.Chat chat = MessagesController.getInstance(currentAccount).getChat(-dialogId);
            if (chat != null && ChatObject.isChannel(chat) && !chat.megagroup) {
                return ChatScope.CHANNEL;
            }
            return ChatScope.GROUP;
        }
        return ChatScope.GROUP;
    }
}
