package com.exteragram.messenger.player;

public final class MusicSource {
    private MusicSource() {}
    public static final String CONFIG = "wickedgram_music_sources";

    public static boolean valid(String value) {
        if (value == null || !value.matches("-?[1-9][0-9]{0,15}")) return false;
        long peer = Long.parseLong(value);
        return Math.abs(peer) < (1L << 52);
    }

    public static long read(long owner, String saved) {
        return owner <= 0 ? 0 : valid(saved) ? Long.parseLong(saved) : owner;
    }

    // Chats, optional contacts/feed, optional music, calls/settings, profile.
    public static int remapTab(int old, boolean contacts, boolean music, boolean nextContacts, boolean nextMusic) {
        int first = contacts ? 2 : 1;
        int next = nextContacts ? 2 : 1;
        if (old == 0) return 0;
        if (contacts && old == 1) return nextContacts ? 1 : 0;
        if (music && old == first) return nextMusic ? next : 0;
        int offset = old - first - (music ? 1 : 0);
        return offset < 0 || offset > 1 ? 0 : next + (nextMusic ? 1 : 0) + offset;
    }
}
