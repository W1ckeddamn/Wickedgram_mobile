package com.exteragram.messenger.automation;

import java.util.List;
import java.util.regex.PatternSyntaxException;

public final class AutomationCoreTest {

    public static void main(String[] args) {
        testContentFilterKeywordsAndRegex();
        testContentFilterScopesAndUrls();
        testAntiSpamPolicy();
        testAutomationRuleMatchingAndCodec();
        testDeduplicationWindow();
        testBackup();
        System.out.println("Automation core: 18 behavioral assertions passed");
    }

    private static void testBackup() {
        assertTrue(new AutomationBackup().encode() == null, "untouched settings are not exported");
        AutomationRuleModel forward = new AutomationRuleModel();
        forward.id = 7;
        forward.name = "Правило \"1\"";
        forward.keyword = "regex:a+";
        forward.dialogId = -1001234567890L;
        forward.forwardToChatId = 55;
        AutomationRuleModel read = new AutomationRuleModel();
        read.id = 8;
        read.markAsRead = true;
        AutomationBackup state = new AutomationBackup();
        state.rules = List.of(forward, read);
        state.spamEnabled = true;
        state.spamAction = AntiSpamPolicy.Action.BLOCK;
        state.spamKeywords = "a, b";
        state.filterDms = true;
        state.filterKeywords = List.of("two", "one");
        state.filterRegex = List.of("x\\d+");
        state.shadowBanned = List.of(5L, -1009999999999L);
        String raw = state.encode();
        AutomationBackup copy = AutomationBackup.decode(raw);
        assertTrue(copy != null && raw.equals(copy.encode()), "round trip keeps everything");
        assertTrue(copy.shadowBanned.contains(-1009999999999L) && copy.rules.get(0).dialogId == -1001234567890L, "long ids survive");
        assertTrue(!copy.filterEnabled && copy.filterDms && copy.spamAction == AntiSpamPolicy.Action.BLOCK, "switches survive");

        for (String bad : new String[]{null, "", "[]", "{}", raw.substring(0, raw.length() - 2), raw.replace("\"version\":1", "\"version\":2"),
                raw.replace("x\\\\d+", "[x"), raw.replace("\"action\":2", "\"action\":9"), raw.replace("\"id\":8", "\"id\":7"), raw.replace("[-1009999999999,5]", "[0]")}) {
            assertTrue(!raw.equals(bad) && AutomationBackup.decode(bad) == null, "damaged backup is refused: " + bad);
        }

        assertFalse(AutomationBackup.restoredRule(forward, null).enabled, "a file cannot switch on forwarding");
        assertTrue(AutomationBackup.restoredRule(forward, forward.copy()).enabled, "a rule that already works stays on");
        AutomationRuleModel other = forward.copy();
        other.forwardToChatId = 56;
        assertFalse(AutomationBackup.restoredRule(forward, other).enabled, "a file cannot redirect a working rule");
        assertTrue(AutomationBackup.restoredRule(read, null).enabled, "other rules keep their state");
        assertFalse(state.restoredSpamEnabled(false, AntiSpamPolicy.Action.MUTE, true, ""), "a file cannot switch on blocking");
        assertFalse(state.restoredSpamEnabled(true, AntiSpamPolicy.Action.BLOCK, true, "a"), "a file cannot widen blocking");
        assertTrue(state.restoredSpamEnabled(true, AntiSpamPolicy.Action.BLOCK, true, "a, b"), "the same blocking stays on");
        state.spamAction = AntiSpamPolicy.Action.MUTE;
        assertTrue(state.restoredSpamEnabled(false, AntiSpamPolicy.Action.MUTE, true, ""), "muting is restored");
    }

    private static void testContentFilterKeywordsAndRegex() {
        ContentFilterPolicy policy = new ContentFilterPolicy(
                true, true, true, false,
                true, true,
                List.of("CasinoPromo", "  spamword  "),
                List.of("promo\\d{3}")
        );

        assertTrue(policy.matches(false, ChatScope.CHANNEL, "Claim CASINOPROMO now", null, null), "keyword case-insensitive match");
        assertTrue(policy.matches(false, ChatScope.GROUP, null, "Media caption promo123", null), "regex matches caption");
        assertTrue(policy.matches(false, ChatScope.CHANNEL, "Free airdrop today!", null, null), "crypto preset matches");
        assertTrue(policy.matches(false, ChatScope.GROUP, "Look at this bit.ly/abc123", null, null), "short links preset matches");
        assertFalse(policy.matches(false, ChatScope.PRIVATE, "Claim casinopromo", null, null), "DM skipped when filterDms=false");
        assertFalse(policy.matches(true, ChatScope.CHANNEL, "Claim casinopromo", null, null), "outgoing skipped");

        boolean invalidRejected = false;
        try {
            ContentFilterPolicy.validateAndCompile("[unclosed");
        } catch (PatternSyntaxException expected) {
            invalidRejected = true;
        }
        assertTrue(invalidRejected, "invalid regex throws PatternSyntaxException");
    }

    private static void testContentFilterScopesAndUrls() {
        ContentFilterPolicy urlPolicy = new ContentFilterPolicy(
                true, false, false, true,
                false, true,
                List.of(),
                List.of()
        );
        assertTrue(urlPolicy.matches(false, ChatScope.PRIVATE, "check bio", null, List.of("https://t.me/+secretInvite")), "entity URL matches invite preset");
        assertFalse(urlPolicy.matches(false, ChatScope.PRIVATE, "normal link", null, List.of("https://wikipedia.org")), "clean URL allowed");
    }

    private static void testAntiSpamPolicy() {
        assertTrue(AntiSpamPolicy.isSpam(true, false, true, false, false, true, "", "Check t.me/spam", null, null), "unknown DM link flagged");
        assertTrue(AntiSpamPolicy.isSpam(true, false, true, false, false, false, "crypto, bonus", null, "Photo bonus inside", null), "unknown DM caption keyword flagged");
        assertFalse(AntiSpamPolicy.isSpam(true, false, true, true, false, true, "bonus", "t.me/spam bonus", null, null), "contact whitelisted");
        assertFalse(AntiSpamPolicy.isSpam(true, false, true, false, true, true, "bonus", "t.me/spam", null, null), "bot/verified whitelisted");
        assertFalse(AntiSpamPolicy.isSpam(true, false, false, false, false, true, "bonus", "t.me/spam", null, null), "group ignored by DM anti-spam");
        assertEquals(AntiSpamPolicy.Action.ARCHIVE_AND_MUTE, AntiSpamPolicy.Action.fromCode(1), "action enum decode");
    }

    private static void testAutomationRuleMatchingAndCodec() {
        AutomationRuleModel rule = new AutomationRuleModel();
        rule.name = "Save Receipts";
        rule.dialogId = 777L;
        rule.mediaType = AutomationRuleModel.MediaType.PHOTO;
        rule.keyword = "receipt, regex:inv-\\d+";
        rule.saveToSaved = true;
        rule.markAsRead = true;
        rule.forwardToChatId = 888L;

        assertTrue(rule.matches(false, 777L, AutomationRuleModel.MediaType.PHOTO, null, "Here is RECEIPT #42"), "multi-keyword matches caption");
        assertFalse(rule.matches(false, 778L, AutomationRuleModel.MediaType.PHOTO, "receipt", null), "wrong dialog rejected");
        assertFalse(rule.matches(false, 777L, AutomationRuleModel.MediaType.VIDEO, "receipt", null), "wrong media type rejected");

        AutomationRuleModel regexRule = new AutomationRuleModel();
        regexRule.keyword = "regex:otp\\s*\\d{4,6}";
        assertTrue(regexRule.matches(false, 123L, AutomationRuleModel.MediaType.ANY, "Your OTP 492011", null), "regex prefix rule matches");

        String json = AutomationRuleModel.encodeList(List.of(rule, regexRule));
        List<AutomationRuleModel> decoded = AutomationRuleModel.decodeList(json);
        assertEquals(2, decoded.size(), "rule codec roundtrip count");
        assertEquals("Save Receipts", decoded.get(0).name, "rule name preserved");
        assertEquals(888L, decoded.get(0).forwardToChatId, "forwardToChatId preserved");
        assertTrue(decoded.get(0).saveToSaved && decoded.get(0).markAsRead, "action flags preserved");
    }

    private static void testDeduplicationWindow() {
        AutomationRuleModel.DeduplicationWindow window = new AutomationRuleModel.DeduplicationWindow(16);
        assertTrue(window.markIfNew(1L, 100L, 50), "first delivery passes");
        assertFalse(window.markIfNew(1L, 100L, 50), "duplicate delivery blocked");
        assertTrue(window.markIfNew(2L, 100L, 50), "distinct rule id passes");
    }

    private static void assertTrue(boolean cond, String label) {
        if (!cond) {
            throw new AssertionError("Expected true: " + label);
        }
    }

    private static void assertFalse(boolean cond, String label) {
        if (cond) {
            throw new AssertionError("Expected false: " + label);
        }
    }

    private static void assertEquals(Object expected, Object actual, String label) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(label + ": expected=" + expected + " actual=" + actual);
        }
    }
}
