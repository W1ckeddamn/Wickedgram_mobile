package com.exteragram.messenger.utils.chats;

/** Pure rules of the mass deletion of own messages (MSG31). */
public final class BulkDeletePolicy {

    /** Longer server pauses end the chat with an error instead of waiting. */
    public static final int MAX_WAIT_SECONDS = 120;

    private BulkDeletePolicy() {
    }

    /** Seconds to wait before repeating a request, or 0 when the error is not a short flood wait. */
    public static int retryAfterSeconds(String error) {
        if (error == null) {
            return 0;
        }
        final String prefix = error.startsWith("FLOOD_PREMIUM_WAIT_") ? "FLOOD_PREMIUM_WAIT_" : "FLOOD_WAIT_";
        if (!error.startsWith(prefix)) {
            return 0;
        }
        try {
            final int seconds = Integer.parseInt(error.substring(prefix.length()));
            return seconds > 0 && seconds <= MAX_WAIT_SECONDS ? seconds : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Only messages of the account itself may be deleted, whatever the server returned. */
    public static boolean isOwn(boolean out, long senderId, long ownerId) {
        return ownerId != 0 && (out || senderId == ownerId);
    }

    /** The search goes from new to old; a page that does not move back is the last one. */
    public static boolean hasNextPage(int pageSize, int oldestId, int previousOldestId) {
        return pageSize > 0 && oldestId > 0 && (previousOldestId == 0 || oldestId < previousOldestId);
    }

    public static float progress(int deleted, int total) {
        return total <= 0 ? 0f : Math.min(1f, deleted / (float) total);
    }
}
