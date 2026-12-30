package com.exteragram.messenger.vault;

import java.util.Set;
import java.util.TreeSet;

/**
 * Android-free rules for chat locks (PRIV22/PRIV23): which dialogs are locked, when the grace window
 * still covers a previous unlock, and how the per-account locked set is stored.
 * The adapter ({@code ChatLocks}) owns the credential prompt, UI and preferences.
 */
public final class ChatLockPolicy {

    /** Grace choices in seconds; 0 asks on every protected action. */
    public static final int[] GRACE_SECONDS = {0, 60, 300, 900, 3600};

    private ChatLockPolicy() {
    }

    /** True when the user must authenticate now. A device without any secure lock never prompts. */
    public static boolean shouldAsk(boolean deviceSecure, int graceSeconds, long lastUnlockMs, long nowMs) {
        if (!deviceSecure) {
            return false;
        }
        if (graceSeconds <= 0 || lastUnlockMs <= 0L) {
            return true;
        }
        long elapsed = nowMs - lastUnlockMs;
        // A clock that went backwards must not extend the window.
        return elapsed < 0L || elapsed >= graceSeconds * 1000L;
    }

    public static int sanitizeGrace(int seconds) {
        for (int allowed : GRACE_SECONDS) {
            if (allowed == seconds) {
                return seconds;
            }
        }
        return 0;
    }

    /** Index of the grace value, used by selectors; unknown values map to 0. */
    public static int graceIndex(int seconds) {
        for (int i = 0; i < GRACE_SECONDS.length; i++) {
            if (GRACE_SECONDS[i] == seconds) {
                return i;
            }
        }
        return 0;
    }

    public static boolean isLocked(Set<Long> lockedDialogs, boolean lockSecret, boolean lockSaved,
                                   long dialogId, boolean encryptedDialog, long selfId) {
        if (dialogId == 0L) {
            return false;
        }
        if (lockedDialogs != null && lockedDialogs.contains(dialogId)) {
            return true;
        }
        if (lockSecret && encryptedDialog) {
            return true;
        }
        return lockSaved && selfId != 0L && dialogId == selfId;
    }

    /** True while at least one lock is configured; resetting or replacing settings must then ask first. */
    public static boolean hasAnyLock(String rawLockedChats, boolean lockArchive, boolean lockSecret, boolean lockSaved, boolean lockDelete) {
        return rawLockedChats != null && !rawLockedChats.isEmpty() || lockArchive || lockSecret || lockSaved || lockDelete;
    }

    /**
     * Storage format: {@code "<ownerId>:<dialogId>,<dialogId>;<ownerId>:..."}. Owner is the account user id, so
     * two accounts never share a locked chat even when dialog ids match.
     */
    public static Set<Long> parse(String raw, long ownerId) {
        Set<Long> out = new TreeSet<>();
        if (raw == null || raw.isEmpty()) {
            return out;
        }
        for (String block : raw.split(";")) {
            int colon = block.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            try {
                if (Long.parseLong(block.substring(0, colon)) != ownerId) {
                    continue;
                }
                String ids = block.substring(colon + 1);
                if (ids.isEmpty()) {
                    continue;
                }
                for (String id : ids.split(",")) {
                    out.add(Long.parseLong(id.trim()));
                }
            } catch (NumberFormatException ignore) {
                // A damaged block is dropped rather than locking or unlocking the wrong chat.
            }
        }
        return out;
    }

    /** Replaces the owner's block in {@code raw}, leaving other accounts' blocks as they were. */
    public static String serialize(String raw, long ownerId, Set<Long> dialogs) {
        StringBuilder sb = new StringBuilder();
        if (raw != null && !raw.isEmpty()) {
            for (String block : raw.split(";")) {
                int colon = block.indexOf(':');
                if (colon <= 0) {
                    continue;
                }
                try {
                    if (Long.parseLong(block.substring(0, colon)) == ownerId) {
                        continue;
                    }
                } catch (NumberFormatException e) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append(';');
                }
                sb.append(block);
            }
        }
        if (dialogs != null && !dialogs.isEmpty()) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(ownerId).append(':');
            boolean first = true;
            for (long id : new TreeSet<>(dialogs)) {
                if (!first) {
                    sb.append(',');
                }
                sb.append(id);
                first = false;
            }
        }
        return sb.toString();
    }
}
