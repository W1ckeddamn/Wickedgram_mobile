package com.exteragram.messenger.logs;

/** How long activity, read-time and profile-change logs are kept. Nothing is deleted until the user picks a period. */
public final class LogRetentionPolicy {

    public static final int UNDECIDED = -1;
    public static final int FOREVER = 0;
    public static final int SUGGESTED_DAYS = 90;
    public static final int[] CHOICES = {30, SUGGESTED_DAYS, 180, 365, FOREVER};

    private LogRetentionPolicy() {
    }

    /** Records older than this Unix time in seconds are removed; 0 removes nothing. */
    public static long cutoffSeconds(long nowSeconds, int days) {
        if (days <= 0 || nowSeconds <= 0L) {
            return 0L;
        }
        return Math.max(0L, nowSeconds - days * 86_400L);
    }
}
