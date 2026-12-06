package com.exteragram.messenger.vault;

/**
 * Pure decision table separating background capture from visible UI cues in Stealth builds.
 * When Stealth is locked ({@code stealthBuild && !stealthUnlocked}), silent capture keeps
 * archiving deleted messages, edit history, and disappearing media underneath while every
 * visible surface behaves like official Telegram (messages appear deleted/burned, mod UI is hidden).
 */
public final class StealthPolicy {

    private StealthPolicy() {
    }

    /** True when the app is a Stealth APK currently disguised (locked). */
    public static boolean isMasked(boolean stealthBuild, boolean stealthUnlocked) {
        return stealthBuild && !stealthUnlocked;
    }

    /** Background deletion archival runs whenever enabled for the chat, even while Stealth is locked. */
    public static boolean shouldCaptureAntiDelete(boolean antiDeleteEnabledForChat) {
        return antiDeleteEnabledForChat;
    }

    /**
     * Deleted messages stay visible inline in the chat timeline only when anti-delete is enabled
     * and Stealth is unlocked (or on non-stealth builds). When Stealth is locked, deleted messages
     * vanish visibly from chats and dialogs while remaining saved in Vault/storage.
     */
    public static boolean shouldKeepDeletedVisibleInChat(boolean stealthBuild, boolean stealthUnlocked, boolean antiDeleteEnabledForChat) {
        return !isMasked(stealthBuild, stealthUnlocked) && antiDeleteEnabledForChat;
    }

    /** Visual deleted-message badge/highlight must be hidden whenever Stealth is locked. */
    public static boolean shouldShowDeletedHighlight(boolean stealthBuild, boolean stealthUnlocked, boolean highlightPref) {
        return !isMasked(stealthBuild, stealthUnlocked) && highlightPref;
    }

    /**
     * Keeps view-once/TTL media visibly alive without timer/burning ONLY when Stealth is unlocked
     * (or non-stealth builds). While Stealth is locked, view-once/TTL media visually runs the
     * stock countdown/burn flow while silently archiving underneath.
     */
    public static boolean shouldKeepSecretMediaInUi(boolean stealthBuild, boolean stealthUnlocked, boolean keepSecretMediaPref) {
        return !isMasked(stealthBuild, stealthUnlocked) && keepSecretMediaPref;
    }

    /** Silent Vault capture for view-once/TTL media runs if Keep Secret Media or chat anti-delete is enabled. */
    public static boolean shouldArchiveSecretMediaSilently(boolean keepSecretMediaPref, boolean antiDeleteEnabledForChat) {
        return keepSecretMediaPref || antiDeleteEnabledForChat;
    }

    /** Secret-media screenshot unblock is suppressed while Stealth is locked so viewer security matches stock. */
    public static boolean shouldAllowSecretScreenshots(boolean stealthBuild, boolean stealthUnlocked, boolean allowSecretScreenshotsPref) {
        return !isMasked(stealthBuild, stealthUnlocked) && allowSecretScreenshotsPref;
    }

    /** Protected-content forwarding/copy/save bypass is suppressed while Stealth is locked. */
    public static boolean shouldBypassContentProtection(boolean stealthBuild, boolean stealthUnlocked, boolean bypassPref) {
        return !isMasked(stealthBuild, stealthUnlocked) && bypassPref;
    }

    /** Keypad scrambling is visibly non-stock and therefore hidden while Stealth is locked. */
    public static boolean shouldShufflePinButtons(boolean stealthBuild, boolean stealthUnlocked, boolean shufflePref) {
        return !isMasked(stealthBuild, stealthUnlocked) && shufflePref;
    }

    /** Custom wipe-warning PIN attempt toasts reveal hardening and are hidden while Stealth is locked. */
    public static boolean shouldShowBadPinToast(boolean stealthBuild, boolean stealthUnlocked, boolean showToastPref) {
        return !isMasked(stealthBuild, stealthUnlocked) && showToastPref;
    }

    /** Duress PIN & 10-fail Kaboom must stay armed even while Stealth is locked. */
    public static boolean shouldKeepDuressArmed(boolean duressConfigured, boolean kaboomPref) {
        return duressConfigured || kaboomPref;
    }
}
