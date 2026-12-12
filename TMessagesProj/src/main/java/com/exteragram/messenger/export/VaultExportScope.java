package com.exteragram.messenger.export;

/** Local revisions do not pass through the server-side author and topic filters. */
record VaultExportScope(long dialogId, int topicRoot, boolean onlyMine, long selfId) {
    boolean accepts(long messagePeer, long senderId, int messageId, long explicitTopic) {
        // Keep legacy snapshots with missing peer fields for unrestricted exports only.
        if (!onlyMine && topicRoot == 0) return true;
        if (messagePeer == 0 || messagePeer != dialogId) return false;
        // The outgoing flag does not prove authorship when posting as a channel.
        if (onlyMine && (selfId <= 0 || senderId != selfId)) return false;
        if (topicRoot == 0) return true;
        if (topicRoot < 0 || messageId <= 0) return false;
        return explicitTopic == topicRoot || (messageId == topicRoot && explicitTopic == 0);
    }
}
