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
    public static final org.telegram.messenger.DispatchQueue QUEUE = new org.telegram.messenger.DispatchQueue("playlist-storage");
    public static final String CONFIG_NAME = "wickedgram_playlists";
    private static final java.util.concurrent.ConcurrentHashMap<Long, PlaylistPolicy.VersionGate> versions = new java.util.concurrent.ConcurrentHashMap<>();
    private static PlaylistPolicy.VersionGate version(long owner) { return versions.computeIfAbsent(owner, ignored -> new PlaylistPolicy.VersionGate()); }
    public static void onRestore() {
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            long owner = UserConfig.getInstance(account).getClientUserId();
            if (owner > 0) version(owner).changed();
        }
    }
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
                version(owner).changed();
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
                MessageObject candidate = new MessageObject(account, message, false, true);
                if (!ref.unavailable() && canAdd(candidate) && candidate.getDialogId() == ref.key().dialogId()
                        && candidate.getId() == ref.key().messageId() && candidate.getDocument().id == ref.documentId()) object = candidate;
            } catch (Exception ignored) {
                // Retain the row and its identity; corruption never shifts the user's selection.
            } finally { if (data != null) data.cleanup(); }
            result.add(new Row(ref, object));
        }
        requireOwner();
        return List.copyOf(result);
    }
    public record Resolved(Playlist playlist, List<Row> rows) { }

    /** Resolve on the storage queue, then revalidate current messages in batches before offering playback. */
    public void resolveAsync(String id, java.util.function.Consumer<Resolved> callback,
            java.util.function.Consumer<Exception> failure) {
        QUEUE.postRunnable(() -> {
            try {
                PlaylistRepository fresh = forAccount(account);
                if (fresh.owner != owner) return;
                PlaylistPolicy.VersionGate gate = version(owner);
                long[] expected = {gate.token()};
                Playlist list = fresh.get(id);
                ArrayList<Row> rows = new ArrayList<>(fresh.resolve(id));
                int state = org.telegram.tgnet.ConnectionsManager.getInstance(account).getConnectionState();
                boolean online = state == org.telegram.tgnet.ConnectionsManager.ConnectionStateConnected
                        || state == org.telegram.tgnet.ConnectionsManager.ConnectionStateUpdating;
                if (!online) {
                    for (int i = 0; i < rows.size(); i++) {
                        Row row = rows.get(i);
                        boolean cached = row.message() != null && (row.message().mediaExists || row.message().attachPathExists);
                        if (!PlaylistPolicy.available(row.track().unavailable(), false, cached, false)) rows.set(i, new Row(row.track(), null));
                    }
                    deliver(list, rows, expected[0], callback);
                    return;
                }
                java.util.Map<Long, ArrayList<Integer>> groups = new java.util.HashMap<>();
                for (int i = 0; i < rows.size(); i++) if (rows.get(i).message() != null) {
                    long channel = rows.get(i).message().messageOwner.peer_id.channel_id;
                    groups.computeIfAbsent(channel, ignored -> new ArrayList<>()).add(i);
                }
                ArrayList<ArrayList<Integer>> batches = new ArrayList<>();
                for (var group : groups.values()) for (int i = 0; i < group.size(); i += 100)
                    batches.add(new ArrayList<>(group.subList(i, Math.min(group.size(), i + 100))));
                if (batches.isEmpty()) { deliver(list, rows, expected[0], callback); return; }
                java.util.concurrent.atomic.AtomicInteger pending = new java.util.concurrent.atomic.AtomicInteger(batches.size());
                java.util.HashSet<TrackKey> invalid = new java.util.HashSet<>();
                for (var batch : batches) {
                    long channel = rows.get(batch.get(0)).message().messageOwner.peer_id.channel_id;
                    org.telegram.tgnet.TLObject request;
                    if (channel != 0) {
                        TLRPC.TL_channels_getMessages req = new TLRPC.TL_channels_getMessages();
                        req.channel = org.telegram.messenger.MessagesController.getInstance(account).getInputChannel(channel);
                        for (int index : batch) req.id.add(rows.get(index).track().key().messageId());
                        request = req;
                    } else {
                        TLRPC.TL_messages_getMessages req = new TLRPC.TL_messages_getMessages();
                        for (int index : batch) req.id.add(rows.get(index).track().key().messageId());
                        request = req;
                    }
                    org.telegram.tgnet.ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> QUEUE.postRunnable(() -> {
                        try {
                            requireOwner();
                            if (!gate.isCurrent(expected[0])) return;
                            TLRPC.messages_Messages messages = response instanceof TLRPC.messages_Messages ? (TLRPC.messages_Messages) response : null;
                            for (int index : batch) {
                                Row old = rows.get(index);
                                MessageObject current = null;
                                if (messages != null) for (TLRPC.Message message : messages.messages) {
                                    if (message.id != old.track().key().messageId() || message instanceof TLRPC.TL_messageEmpty) continue;
                                    message.attachPath = old.message().messageOwner.attachPath;
                                    message.dialog_id = old.track().key().dialogId();
                                    MessageObject candidate = new MessageObject(account, message, false, true);
                                    if (canAdd(candidate) && !(!com.exteragram.messenger.ExteraConfig.getBypassContentProtection() && messages.chats.stream().anyMatch(chat -> chat.id == Math.abs(old.track().key().dialogId()) && chat.noforwards)) && candidate.getDialogId() == old.track().key().dialogId()
                                            && candidate.getDocument().id == old.track().documentId()) current = candidate;
                                }
                                boolean confirmed = current != null;
                                if (PlaylistPolicy.available(old.track().unavailable(), confirmed, false, true)) rows.set(index, new Row(old.track(), current));
                                else rows.set(index, new Row(old.track(), null));
                                if (messages != null && !confirmed || error != null && error.text != null
                                        && java.util.Set.of("CHANNEL_PRIVATE", "CHAT_ADMIN_REQUIRED", "USER_BANNED_IN_CHANNEL", "MESSAGE_ID_INVALID").contains(error.text)) invalid.add(old.track().key());
                            }
                            if (pending.decrementAndGet() == 0) {
                                PlaylistRepository latest = forAccount(account);
                                if (latest.owner != owner) return;
                                for (TrackKey key : invalid) {
                                    if (!gate.isCurrent(expected[0])) return;
                                    State before = latest.library.snapshot();
                                    latest.library.markUnavailable(key);
                                    if (before != latest.library.snapshot()) expected[0]++;
                                }
                                if (!gate.isCurrent(expected[0])) return;
                                deliver(list, rows, expected[0], callback);
                            }
                        } catch (Exception e) { fail(e, failure); }
                    }));
                }
            } catch (Exception e) { fail(e, failure); }
        });
    }
    private void deliver(Playlist list, List<Row> rows, long expected, java.util.function.Consumer<Resolved> callback) {
        requireOwner();
        Resolved result = new Resolved(list, List.copyOf(rows));
        org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
            if (version(owner).isCurrent(expected) && UserConfig.getInstance(account).getClientUserId() == owner && UserConfig.getInstance(account).isClientActivated()) callback.accept(result);
        });
    }
    private void fail(Exception error, java.util.function.Consumer<Exception> failure) {
        org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
            if (UserConfig.getInstance(account).getClientUserId() == owner) failure.accept(error);
        });
    }
    /** Notification invalidation also persists for the next process; rows are never removed automatically. */
    public static void invalidate(int account, long dialog, long channel, java.util.Set<Integer> ids) {
        long owner = UserConfig.getInstance(account).getClientUserId();
        if (owner <= 0) return;
        version(owner).changed();
        QUEUE.postRunnable(() -> {
            try {
                PlaylistRepository repository = forAccount(account);
                if (repository.owner != owner) return;
                for (Playlist list : repository.lists()) for (Row row : repository.resolve(list.id())) {
                    if (row.message() == null) continue;
                    boolean matches = dialog != 0 ? row.track().key().dialogId() == dialog
                            : row.message().messageOwner.peer_id.channel_id == channel && ids.contains(row.track().key().messageId());
                    if (matches) repository.library.markUnavailable(row.track().key());
                }
            } catch (Exception ignored) { /* Failed writes do not mutate the library; online resolution rechecks. */ }
        });
    }
}
