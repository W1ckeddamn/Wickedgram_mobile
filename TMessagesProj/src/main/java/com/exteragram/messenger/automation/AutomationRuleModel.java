package com.exteragram.messenger.automation;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

/** Pure Java rule definition, matcher, JSON codec, and deduplication window for message automation. */
public final class AutomationRuleModel {

    public enum MediaType {
        ANY(0),
        PHOTO(1),
        VIDEO(2),
        DOCUMENT(3),
        VOICE_ROUND(4);

        public final int code;

        MediaType(int code) {
            this.code = code;
        }

        public static MediaType fromCode(int code) {
            for (MediaType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
            return ANY;
        }
    }

    public static final String REGEX_PREFIX = "regex:";

    public long id;
    public String name;
    public boolean enabled = true;

    public long dialogId; // 0 = any dialog
    public String keyword; // empty = any, supports comma-separated terms or "regex:<pattern>"
    public MediaType mediaType = MediaType.ANY;

    public boolean saveToSaved;
    public boolean markAsRead;
    public boolean saveToGallery;
    public long forwardToChatId; // 0 = disabled
    public boolean priorityNotify;

    public AutomationRuleModel() {
        this.id = System.currentTimeMillis() * 1000L + ThreadLocalRandom.current().nextInt(1000);
        this.name = "";
        this.keyword = "";
    }

    public AutomationRuleModel copy() {
        AutomationRuleModel copy = new AutomationRuleModel();
        copy.id = id;
        copy.name = name;
        copy.enabled = enabled;
        copy.dialogId = dialogId;
        copy.keyword = keyword;
        copy.mediaType = mediaType;
        copy.saveToSaved = saveToSaved;
        copy.markAsRead = markAsRead;
        copy.saveToGallery = saveToGallery;
        copy.forwardToChatId = forwardToChatId;
        copy.priorityNotify = priorityNotify;
        return copy;
    }

    public boolean matches(boolean isOutgoing, long msgDialogId, MediaType msgMediaType, String text, String caption) {
        if (!enabled || isOutgoing) {
            return false;
        }
        if (dialogId != 0 && msgDialogId != dialogId) {
            return false;
        }
        if (mediaType != MediaType.ANY && mediaType != msgMediaType) {
            return false;
        }

        String trimmedKeyword = keyword == null ? "" : keyword.trim();
        if (trimmedKeyword.isEmpty()) {
            return true;
        }

        String combined = ContentFilterPolicy.combineText(text, caption);
        if (combined.isEmpty()) {
            return false;
        }

        if (trimmedKeyword.toLowerCase(Locale.ROOT).startsWith(REGEX_PREFIX)) {
            String rawPattern = trimmedKeyword.substring(REGEX_PREFIX.length()).trim();
            Pattern pattern = ContentFilterPolicy.tryCompile(rawPattern);
            return pattern != null && pattern.matcher(combined).find();
        }

        String lower = combined.toLowerCase(Locale.ROOT);
        String[] terms = trimmedKeyword.split("[,;\\n]+");
        boolean hasAnyTerm = false;
        for (String term : terms) {
            String q = term.trim().toLowerCase(Locale.ROOT);
            if (q.isEmpty()) {
                continue;
            }
            hasAnyTerm = true;
            if (lower.contains(q)) {
                return true;
            }
        }
        return !hasAnyTerm;
    }

    public boolean hasAnyAction() {
        return saveToSaved || markAsRead || saveToGallery || forwardToChatId != 0 || priorityNotify;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("name", name != null ? name : "");
        obj.put("enabled", enabled);
        obj.put("dialogId", dialogId);
        obj.put("keyword", keyword != null ? keyword : "");
        obj.put("mediaType", mediaType != null ? mediaType.code : MediaType.ANY.code);
        obj.put("saveToSaved", saveToSaved);
        obj.put("markAsRead", markAsRead);
        obj.put("saveToGallery", saveToGallery);
        obj.put("forwardToChatId", forwardToChatId);
        obj.put("priorityNotify", priorityNotify);
        return obj;
    }

    public static AutomationRuleModel fromJson(JSONObject obj) {
        if (obj == null) {
            return null;
        }
        AutomationRuleModel rule = new AutomationRuleModel();
        rule.id = obj.optLong("id", rule.id);
        rule.name = obj.optString("name", "");
        rule.enabled = obj.optBoolean("enabled", true);
        rule.dialogId = obj.optLong("dialogId", 0L);
        rule.keyword = obj.optString("keyword", "");
        rule.mediaType = MediaType.fromCode(obj.optInt("mediaType", MediaType.ANY.code));
        rule.saveToSaved = obj.optBoolean("saveToSaved", false);
        rule.markAsRead = obj.optBoolean("markAsRead", false);
        rule.saveToGallery = obj.optBoolean("saveToGallery", false);
        rule.forwardToChatId = obj.optLong("forwardToChatId", 0L);
        rule.priorityNotify = obj.optBoolean("priorityNotify", false);
        return rule;
    }

    public static String encodeList(List<AutomationRuleModel> rules) {
        JSONArray array = new JSONArray();
        if (rules != null) {
            for (AutomationRuleModel rule : rules) {
                if (rule == null) continue;
                try {
                    array.put(rule.toJson());
                } catch (JSONException ignored) {
                }
            }
        }
        return array.toString();
    }

    public static List<AutomationRuleModel> decodeList(String json) {
        if (json == null || json.trim().isEmpty()) {
            return List.of();
        }
        ArrayList<AutomationRuleModel> out = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                AutomationRuleModel rule = fromJson(obj);
                if (rule != null) {
                    out.add(rule);
                }
            }
        } catch (Exception ignored) {
            return List.of();
        }
        return out;
    }

    /** Bounded insertion-ordered dedup cache so repeated notifications never re-run the same action. */
    public static final class DeduplicationWindow {
        private final int maxEntries;
        private final LinkedHashSet<String> seen = new LinkedHashSet<>();

        public DeduplicationWindow(int maxEntries) {
            this.maxEntries = Math.max(16, maxEntries);
        }

        public synchronized boolean markIfNew(long scopeId, long dialogId, int messageId) {
            if (messageId == 0) {
                return false;
            }
            String key = scopeId + ":" + dialogId + ":" + messageId;
            if (!seen.add(key)) {
                return false;
            }
            while (seen.size() > maxEntries) {
                String oldest = seen.iterator().next();
                seen.remove(oldest);
            }
            return true;
        }

        public synchronized void clear() {
            seen.clear();
        }
    }
}
