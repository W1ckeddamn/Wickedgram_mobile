package com.exteragram.messenger.player.playlists;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLRPC;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import static com.exteragram.messenger.player.playlists.PlaylistLibrary.*;

/** Owner IDs, rather than reusable account slots, identify persistent libraries. */
public final class PlaylistRepository {
    public static final String CONFIG_NAME = "wickedgram_playlists";
    private final int account;
    private final long owner;
    private final PlaylistLibrary library;

    private PlaylistRepository(int account) throws IOException {
        this.account = account;
        owner = UserConfig.getInstance(account).getClientUserId();
        requireOwner();
        SharedPreferences preferences = ApplicationLoader.applicationContext.getSharedPreferences(CONFIG_NAME, Context.MODE_PRIVATE);
        String key = "owner_" + owner;
        library = new PlaylistLibrary(owner, new Storage() {
            public State read() throws IOException {
                String raw = preferences.getString(key, null);
                return raw == null ? null : PlaylistCodec.decodeForOwner(raw, owner);
            }
            public void write(State state) throws IOException {
                requireOwner();
                if (!preferences.edit().putString(key, PlaylistCodec.encode(state)).commit()) throw new IOException("Playlist write failed");
            }
        });
    }
    public static PlaylistRepository forAccount(int account) throws IOException { return new PlaylistRepository(account); }
    public long ownerId() { return owner; }
    private void requireOwner() {
        if (owner <= 0 || UserConfig.getInstance(account).getClientUserId() != owner
                || !UserConfig.getInstance(account).isClientActivated()) throw new IllegalStateException("Playlist account changed");
    }
    public List<Playlist> lists() { requireOwner(); return library.getPlaylists(); }
    public Playlist get(String id) { requireOwner(); return library.getPlaylist(id); }
    public Playlist create(String title) throws IOException { requireOwner(); return library.create(title); }
    public boolean rename(String id, String title) throws IOException { requireOwner(); return library.rename(id, title); }
    public boolean delete(String id) throws IOException { requireOwner(); return library.delete(id); }
    public boolean remove(String id, TrackKey key) throws IOException { requireOwner(); return library.removeTrack(id, key); }

    public static boolean canAdd(MessageObject message) {
        return message != null && message.isMusic() && message.getId() > 0 && message.getDocument() != null
                && message.getDocument().id > 0 && !message.scheduled && !message.isSecretMedia()
                && !DialogObject.isEncryptedDialog(message.getDialogId())
                && !com.exteragram.messenger.player.PlayerActions.isServiceTrack(message)
                && !com.exteragram.messenger.player.PlayerActions.isNoForwards(message.currentAccount, message);
    }
    public boolean add(String id, MessageObject message) throws IOException {
        requireOwner();
        if (!canAdd(message) || message.currentAccount != account) throw new IllegalArgumentException("Unsupported playlist track");
        SerializedData data = new SerializedData(message.messageOwner.getObjectSize());
        try {
            message.messageOwner.serializeToStream(data);
            return library.addTrack(id, new TrackRef(new TrackKey(owner, message.getDialogId(), message.getId()),
                    message.getDocument().id, Base64.encodeToString(data.toByteArray(), Base64.NO_WRAP),
                    message.getMusicTitle(), message.getMusicAuthor()));
        } finally { data.cleanup(); }
    }
    public record Row(TrackRef track, MessageObject message) { public boolean available() { return message != null; } }
    public List<Row> resolve(String id) {
        requireOwner();
        Playlist playlist = library.getPlaylist(id);
        ArrayList<Row> result = new ArrayList<>();
        if (playlist == null) return result;
        for (TrackRef ref : playlist.tracks()) {
            MessageObject object = null;
            SerializedData data = null;
            try {
                data = new SerializedData(Base64.decode(ref.snapshot(), Base64.NO_WRAP));
                TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(true), true);
                message.readAttachPath(data, owner);
                MessageObject candidate = new MessageObject(account, message, false, false);
                if (canAdd(candidate) && candidate.getDialogId() == ref.key().dialogId()
                        && candidate.getId() == ref.key().messageId() && candidate.getDocument().id == ref.documentId()) object = candidate;
            } catch (Exception ignored) {
                // Retain the row and its identity; corruption never shifts the user's selection.
            } finally { if (data != null) data.cleanup(); }
            result.add(new Row(ref, object));
        }
        requireOwner();
        return List.copyOf(result);
    }
}
