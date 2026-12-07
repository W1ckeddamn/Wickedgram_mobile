package com.exteragram.messenger.vault;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Android-free rules for the Stealth unlock PIN: format, salted hashing and brute-force lockout.
 * The adapter ({@code StealthAccess}) owns storage and UI.
 */
public final class StealthAccessPolicy {

    public static final int MIN_PIN_LENGTH = 4;
    public static final int MAX_PIN_LENGTH = 16;
    public static final int FREE_ATTEMPTS = 3;
    public static final long BASE_LOCKOUT_MS = 30_000L;
    public static final long MAX_LOCKOUT_MS = 15 * 60_000L;

    private static final int ITERATIONS = 120_000;
    private static final int KEY_BITS = 256;
    private static final int SALT_BYTES = 16;

    private StealthAccessPolicy() {
    }

    public static boolean isValidPin(CharSequence pin) {
        if (pin == null || pin.length() < MIN_PIN_LENGTH || pin.length() > MAX_PIN_LENGTH) {
            return false;
        }
        for (int i = 0; i < pin.length(); i++) {
            char c = pin.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    public static byte[] newSalt() {
        byte[] salt = new byte[SALT_BYTES];
        new SecureRandom().nextBytes(salt);
        return salt;
    }

    public static byte[] hash(String pin, byte[] salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS);
            try {
                return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            } finally {
                spec.clearPassword();
            }
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean verify(String pin, byte[] salt, byte[] expected) {
        if (!isValidPin(pin) || salt == null || expected == null) {
            return false;
        }
        return MessageDigest.isEqual(hash(pin, salt), expected);
    }

    /**
     * Lockout after {@code failures} consecutive wrong PINs: none for the first {@link #FREE_ATTEMPTS},
     * then 30 s doubling up to 15 min.
     */
    public static long lockoutMillis(int failures) {
        if (failures < FREE_ATTEMPTS) {
            return 0L;
        }
        int doublings = Math.min(failures - FREE_ATTEMPTS, 6);
        return Math.min(MAX_LOCKOUT_MS, BASE_LOCKOUT_MS << doublings);
    }

    /** Remaining wait in ms for a lockout that started at {@code lockedAtMs}; never negative. */
    public static long remainingMillis(int failures, long lockedAtMs, long nowMs) {
        long total = lockoutMillis(failures);
        if (total == 0L) {
            return 0L;
        }
        // A clock moved backwards must not extend or shorten the wait past its total.
        long elapsed = nowMs - lockedAtMs;
        if (elapsed < 0L || elapsed > total) {
            return elapsed < 0L ? total : 0L;
        }
        return total - elapsed;
    }

    public static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    public static byte[] fromHex(String hex) {
        if (hex == null || hex.length() % 2 != 0) {
            return null;
        }
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            int hi = Character.digit(hex.charAt(i * 2), 16);
            int lo = Character.digit(hex.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) {
                return null;
            }
            out[i] = (byte) (hi << 4 | lo);
        }
        return out;
    }
}
