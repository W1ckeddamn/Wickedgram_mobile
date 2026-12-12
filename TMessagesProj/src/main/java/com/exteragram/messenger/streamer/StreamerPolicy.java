package com.exteragram.messenger.streamer;

/**
 * Android-free rules of Streamer Mode (STR01-STR10): what the masks look like and which guards apply.
 * Every mask works only while the master switch is on, so turning it off restores the normal screen.
 */
public final class StreamerPolicy {

    public static final String DEFAULT_FAKE_NAME = "Streamer";
    public static final int MAX_FAKE_NAME = 32;
    public static final String PREVIEW_MASK = "••••••••••••••••";

    private StreamerPolicy() {
    }

    /** The name shown instead of the account owner's own name. */
    public static String fakeName(String configured) {
        if (configured == null) {
            return DEFAULT_FAKE_NAME;
        }
        String name = configured.trim();
        if (name.isEmpty()) {
            return DEFAULT_FAKE_NAME;
        }
        return name.length() > MAX_FAKE_NAME ? name.substring(0, MAX_FAKE_NAME) : name;
    }

    /** Keeps the shape of a phone number but hides every digit: "+7 912 345 67 89" -> "+• ••• ••• •• ••". */
    public static String maskPhone(String phone) {
        if (phone == null || phone.isEmpty()) {
            return phone;
        }
        StringBuilder sb = new StringBuilder(phone.length());
        for (int i = 0; i < phone.length(); i++) {
            char c = phone.charAt(i);
            sb.append(Character.isDigit(c) ? '•' : c);
        }
        return sb.toString();
    }

    /** "@durov" -> "@•••••"; the at sign and the length are kept so rows keep their layout. */
    public static String maskUsername(String username) {
        if (username == null || username.isEmpty()) {
            return username;
        }
        boolean at = username.startsWith("@");
        int length = username.length() - (at ? 1 : 0);
        StringBuilder sb = new StringBuilder(username.length());
        if (at) {
            sb.append('@');
        }
        for (int i = 0; i < length; i++) {
            sb.append('•');
        }
        return sb.toString();
    }

    public static boolean active(boolean master, boolean option) {
        return master && option;
    }

    /** STR07: an unrelated action (e.g. a transfer link) may remain without any local account rows. */
    public static boolean canOpenAccountMenu(boolean hideOtherAccounts, boolean hasExtraActions) {
        return !hideOtherAccounts || hasExtraActions;
    }

    /** STR08: the confirmation guard is applied only while Streamer Mode is on. */
    public static boolean needsConfirmation(boolean master, boolean guardOption) {
        return master && guardOption;
    }
}
