package com.exteragram.messenger.automation;

/** Moves the automation settings of an account between its controllers and {@link AutomationBackup}. */
public final class AutomationBackupStore {

    /** Name of the backup section; each account is stored there under its own id. */
    public static final String BACKUP_NAME = "wg_automation";

    private AutomationBackupStore() {
    }

    public static String exportState(int account) {
        final AntiSpamController spam = AntiSpamController.getInstance(account);
        final AutomationBackup state = new AutomationBackup();
        state.rules = AutomationController.getInstance(account).getRules();
        state.spamEnabled = spam.isEnabled();
        state.spamLinks = spam.isBlockUnknownLinks();
        state.spamKeywords = spam.getKeywords();
        state.spamAction = spam.getAction();
        ContentFilterController.getInstance(account).fill(state);
        state.shadowBanned = ShadowbanController.getInstance(account).getShadowBannedIds();
        return state.encode();
    }

    /**
     * Rules, words and shadow bans are added to the present ones, switches are replaced.
     *
     * @return true when something that forwards or blocks was restored switched off
     */
    public static boolean importState(int account, String raw) {
        final AutomationBackup state = AutomationBackup.decode(raw);
        if (state == null) {
            return false;
        }
        boolean switchedOff = AutomationController.getInstance(account).restore(state.rules);

        final AntiSpamController spam = AntiSpamController.getInstance(account);
        final boolean spamEnabled = state.restoredSpamEnabled(spam.isEnabled(), spam.getAction(), spam.isBlockUnknownLinks(), spam.getKeywords());
        switchedOff |= spamEnabled != state.spamEnabled;
        // Off first: the new action must never meet the old switch.
        spam.setEnabled(false);
        spam.setAction(state.spamAction);
        spam.setBlockUnknownLinks(state.spamLinks);
        spam.setKeywords(state.spamKeywords);
        spam.setEnabled(spamEnabled);

        ContentFilterController.getInstance(account).restore(state);
        ShadowbanController.getInstance(account).addAll(state.shadowBanned);
        return switchedOff;
    }
}
