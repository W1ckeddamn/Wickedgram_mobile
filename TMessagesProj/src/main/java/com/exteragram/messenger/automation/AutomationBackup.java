package com.exteragram.messenger.automation;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.TreeSet;

/** Backup form of the automation rules, anti-spam, content filter and shadow ban of one account. */
public final class AutomationBackup {

    private static final int VERSION = 1;
    private static final int MAX_RULES = 500;
    private static final int MAX_WORDS = 5000;
    private static final int MAX_SHADOW_BANS = 50000;
    private static final int MAX_TEXT = 10000;

    public List<AutomationRuleModel> rules = List.of();

    public boolean spamEnabled;
    public boolean spamLinks = true;
    public String spamKeywords = "";
    public AntiSpamPolicy.Action spamAction = AntiSpamPolicy.Action.MUTE;

    public boolean filterEnabled;
    public boolean filterChannels = true;
    public boolean filterGroups = true;
    public boolean filterDms;
    public boolean presetCrypto;
    public boolean presetLinks;
    public Collection<String> filterKeywords = List.of();
    public Collection<String> filterRegex = List.of();

    public Collection<Long> shadowBanned = List.of();

    private boolean isDefault() {
        return rules.isEmpty() && !spamEnabled && spamLinks && spamKeywords.isEmpty() && spamAction == AntiSpamPolicy.Action.MUTE
                && !filterEnabled && filterChannels && filterGroups && !filterDms && !presetCrypto && !presetLinks
                && filterKeywords.isEmpty() && filterRegex.isEmpty() && shadowBanned.isEmpty();
    }

    /** Null when nothing was changed. Lists are sorted, so equal settings always give equal text. */
    public String encode() {
        if (isDefault()) {
            return null;
        }
        try {
            final JSONObject spam = new JSONObject();
            spam.put("enabled", spamEnabled);
            spam.put("links", spamLinks);
            spam.put("keywords", spamKeywords);
            spam.put("action", spamAction.code);

            final JSONObject filter = new JSONObject();
            filter.put("enabled", filterEnabled);
            filter.put("channels", filterChannels);
            filter.put("groups", filterGroups);
            filter.put("dms", filterDms);
            filter.put("crypto", presetCrypto);
            filter.put("shortLinks", presetLinks);
            filter.put("keywords", new JSONArray(new TreeSet<>(filterKeywords)));
            filter.put("regex", new JSONArray(new TreeSet<>(filterRegex)));

            final JSONObject out = new JSONObject();
            out.put("version", VERSION);
            out.put("rules", new JSONArray(AutomationRuleModel.encodeList(rules)));
            out.put("antiSpam", spam);
            out.put("filter", filter);
            out.put("shadowBan", new JSONArray(new TreeSet<>(shadowBanned)));
            return out.toString();
        } catch (JSONException e) {
            return null;
        }
    }

    /** Null when any part is damaged: a half-read backup must not change how messages are handled. */
    public static AutomationBackup decode(String raw) {
        try {
            final JSONObject in = new JSONObject(raw);
            if (in.getInt("version") != VERSION) {
                return null;
            }
            final AutomationBackup out = new AutomationBackup();

            final JSONArray rules = in.getJSONArray("rules");
            if (rules.length() > MAX_RULES) {
                return null;
            }
            final ArrayList<AutomationRuleModel> parsed = new ArrayList<>();
            final HashSet<Long> ids = new HashSet<>();
            for (int i = 0; i < rules.length(); i++) {
                final JSONObject json = rules.getJSONObject(i);
                json.getBoolean("enabled");
                json.getLong("dialogId");
                json.getLong("forwardToChatId");
                final AutomationRuleModel rule = AutomationRuleModel.fromJson(json);
                if (json.getLong("id") == 0 || !ids.add(rule.id) || rule.name.length() > MAX_TEXT || rule.keyword.length() > MAX_TEXT) {
                    return null;
                }
                parsed.add(rule);
            }
            out.rules = parsed;

            final JSONObject spam = in.getJSONObject("antiSpam");
            out.spamEnabled = spam.getBoolean("enabled");
            out.spamLinks = spam.getBoolean("links");
            out.spamKeywords = spam.getString("keywords");
            final int action = spam.getInt("action");
            out.spamAction = AntiSpamPolicy.Action.fromCode(action);
            if (out.spamAction.code != action || out.spamKeywords.length() > MAX_TEXT) {
                return null;
            }

            final JSONObject filter = in.getJSONObject("filter");
            out.filterEnabled = filter.getBoolean("enabled");
            out.filterChannels = filter.getBoolean("channels");
            out.filterGroups = filter.getBoolean("groups");
            out.filterDms = filter.getBoolean("dms");
            out.presetCrypto = filter.getBoolean("crypto");
            out.presetLinks = filter.getBoolean("shortLinks");
            out.filterKeywords = words(filter.getJSONArray("keywords"));
            out.filterRegex = words(filter.getJSONArray("regex"));
            for (String regex : out.filterRegex) {
                if (ContentFilterPolicy.tryCompile(regex) == null) {
                    return null;
                }
            }

            final JSONArray banned = in.getJSONArray("shadowBan");
            if (banned.length() > MAX_SHADOW_BANS) {
                return null;
            }
            final TreeSet<Long> peers = new TreeSet<>();
            for (int i = 0; i < banned.length(); i++) {
                final long peer = banned.getLong(i);
                if (peer == 0) {
                    return null;
                }
                peers.add(peer);
            }
            out.shadowBanned = peers;
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    private static TreeSet<String> words(JSONArray array) throws JSONException {
        if (array.length() > MAX_WORDS) {
            throw new JSONException("too many words");
        }
        final TreeSet<String> out = new TreeSet<>();
        for (int i = 0; i < array.length(); i++) {
            final String word = array.getString(i).trim();
            if (word.isEmpty() || word.length() > MAX_TEXT) {
                throw new JSONException("bad word");
            }
            out.add(word);
        }
        return out;
    }

    /**
     * A backup file can come from another person, and such a rule would quietly send messages away. It is restored
     * switched off unless the same rule already works here.
     */
    public static AutomationRuleModel restoredRule(AutomationRuleModel rule, AutomationRuleModel current) {
        final AutomationRuleModel out = rule.copy();
        if (out.enabled && out.forwardToChatId != 0) {
            out.enabled = current != null && current.enabled
                    && current.forwardToChatId == out.forwardToChatId && current.dialogId == out.dialogId
                    && current.mediaType == out.mediaType && out.keyword.equals(current.keyword);
        }
        return out;
    }

    /** Blocking also deletes the chat, so it is not switched on by a file unless it already works here the same way. */
    public boolean restoredSpamEnabled(boolean currentEnabled, AntiSpamPolicy.Action currentAction, boolean currentLinks, String currentKeywords) {
        return spamEnabled && (spamAction != AntiSpamPolicy.Action.BLOCK
                || currentEnabled && currentAction == spamAction && currentLinks == spamLinks && spamKeywords.equals(currentKeywords));
    }
}
