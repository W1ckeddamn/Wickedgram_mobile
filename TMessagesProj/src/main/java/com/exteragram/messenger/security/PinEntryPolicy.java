package com.exteragram.messenger.security;

/** Numeric codes must share a single submission boundary, even for old settings. */
public final class PinEntryPolicy {
    private PinEntryPolicy() {}

    public static boolean complete(boolean numeric, int expectedLength, int enteredLength) {
        return enteredLength > 0 && (!numeric || enteredLength == expectedLength);
    }
}
