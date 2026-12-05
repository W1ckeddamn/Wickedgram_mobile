package com.exteragram.messenger.player.playlists;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import com.exteragram.messenger.player.playlists.PlaylistLibrary.TrackKey;

/** Selects by identity after resolution; never substitutes a neighbouring available row. */
public final class PlaylistQueue {
    private PlaylistQueue() { }
    public record Selection<T>(List<T> messages, T selected, int selectedIndex) {
        public Selection { messages = List.copyOf(messages); }
    }
    public static <T> T reuseActive(T candidate, T active, Function<T, TrackKey> keyOf) {
        return active != null && keyOf.apply(candidate).equals(keyOf.apply(active)) ? active : candidate;
    }
    public static <T> Selection<T> select(List<T> available, TrackKey selectedKey,
            T active, Function<T, TrackKey> keyOf) {
        ArrayList<T> messages = new ArrayList<>(available);
        for (int i = 0; i < messages.size(); i++) {
            if (selectedKey.equals(keyOf.apply(messages.get(i)))) {
                T selected = messages.get(i);
                if (active != null && selectedKey.equals(keyOf.apply(active))) {
                    selected = active;
                    messages.set(i, active);
                }
                return new Selection<>(messages, selected, i);
            }
        }
        return null;
    }
}
