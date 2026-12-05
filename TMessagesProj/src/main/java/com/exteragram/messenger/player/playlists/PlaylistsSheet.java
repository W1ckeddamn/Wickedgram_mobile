package com.exteragram.messenger.player.playlists;

import android.content.Context;
import android.widget.EditText;
import android.widget.Toast;
import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.player.PlayerActions;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.ItemOptions;
import java.util.ArrayList;
import java.util.List;
import static org.telegram.messenger.LocaleController.getString;
import static com.exteragram.messenger.player.playlists.PlaylistLibrary.*;

/** Shared management entry point for the modern and classic audio players. */
public final class PlaylistsSheet {
    private final Context context;
    private final Theme.ResourcesProvider resources;
    private final int account;
    private final long owner;
    private PlaylistsSheet(Context context, Theme.ResourcesProvider resources, int account) {
        this.context = context; this.resources = resources; this.account = account;
        owner = UserConfig.getInstance(account).getClientUserId();
    }
    public static void addMenu(ItemOptions menu, Context context, Theme.ResourcesProvider resources,
            MessageObject track, boolean allowAdd) {
        if (!ExteraConfig.getCustomPlaylistsEnabled() || track == null || PlayerActions.isServiceTrack(track)
                || track.isSecretMedia() || org.telegram.messenger.DialogObject.isEncryptedDialog(track.getDialogId())) return;
        PlaylistsSheet sheet = new PlaylistsSheet(context, resources, track.currentAccount);
        if (allowAdd && PlaylistRepository.canAdd(track)) menu.add(R.drawable.msg_add, getString(R.string.WgPlaylistAdd), () -> {
            menu.dismiss(); sheet.run(() -> sheet.lists(track));
        });
        menu.add(R.drawable.msg_list, getString(R.string.WgPlaylists), () -> {
            menu.dismiss(); sheet.run(() -> sheet.lists(null));
        });
    }
    private PlaylistRepository repository() throws Exception {
        if (!ExteraConfig.getCustomPlaylistsEnabled() || owner <= 0 || UserConfig.getInstance(account).getClientUserId() != owner)
            throw new IllegalStateException("Playlist account changed");
        return PlaylistRepository.forAccount(account);
    }
    private interface Action { void run() throws Exception; }
    private void run(Action action) {
        try { repository(); action.run(); }
        catch (IllegalArgumentException e) { message(R.string.WgPlaylistNameRequired); }
        catch (Exception e) { message(R.string.WgPlaylistError); }
    }
    private void message(int resource) { Toast.makeText(context, getString(resource), Toast.LENGTH_SHORT).show(); }
    private void lists(MessageObject track) throws Exception {
        List<Playlist> lists = repository().lists();
        CharSequence[] labels = new CharSequence[lists.size() + 1];
        labels[0] = getString(R.string.WgPlaylistCreate);
        for (int i = 0; i < lists.size(); i++) labels[i + 1] = lists.get(i).title() + " (" + lists.get(i).tracks().size() + ")";
        new BottomSheet.Builder(context, false, resources).setTitle(getString(R.string.WgPlaylists))
            .setItems(labels, (dialog, which) -> run(() -> {
                if (which == 0) editName(null, track);
                else if (track != null) {
                    message(repository().add(lists.get(which - 1).id(), track) ? R.string.WgPlaylistAdded : R.string.WgPlaylistDuplicate);
                } else open(lists.get(which - 1).id());
            })).show();
    }
    private void editName(Playlist playlist, MessageObject track) {
        EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resources));
        input.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, resources));
        input.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(12), AndroidUtilities.dp(24), AndroidUtilities.dp(12));
        input.setHint(getString(R.string.WgPlaylistName));
        if (playlist != null) { input.setText(playlist.title()); input.selectAll(); }
        AlertDialog dialog = new AlertDialog.Builder(context, resources)
            .setTitle(getString(playlist == null ? R.string.WgPlaylistCreate : R.string.WgPlaylistRename))
            .setView(input).setPositiveButton(getString(R.string.Save), null)
            .setNegativeButton(getString(R.string.Cancel), null).create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> run(() -> {
                String title = input.getText().toString().trim();
                if (title.isEmpty()) { input.setError(getString(R.string.WgPlaylistNameRequired)); return; }
                PlaylistRepository repository = repository();
                String id;
                if (playlist == null) id = repository.create(title).id();
                else { repository.rename(playlist.id(), title); id = playlist.id(); }
                if (track != null) repository.add(id, track);
                dialog.dismiss();
                if (track != null) message(R.string.WgPlaylistAdded); else open(id);
            }));
            input.requestFocus(); AndroidUtilities.showKeyboard(input);
        });
        dialog.show();
    }
    private void open(String id) throws Exception {
        Playlist playlist = repository().get(id);
        if (playlist == null) return;
        List<PlaylistRepository.Row> rows = repository().resolve(id);
        CharSequence[] labels = new CharSequence[rows.size() + 2];
        labels[0] = getString(R.string.WgPlaylistRename);
        labels[1] = getString(R.string.WgPlaylistDelete);
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            String title = row.track().title().isEmpty() ? getString(R.string.AudioUnknownTitle) : row.track().title();
            labels[i + 2] = title + (row.available() ? "" : " · " + getString(R.string.WgPlaylistUnavailable));
        }
        new BottomSheet.Builder(context, false, resources).setTitle(playlist.title())
            .setItems(labels, (dialog, which) -> run(() -> {
                if (which == 0) editName(playlist, null);
                else if (which == 1) new AlertDialog.Builder(context, resources)
                    .setTitle(getString(R.string.WgPlaylistDelete)).setMessage(getString(R.string.WgPlaylistDeleteConfirm))
                    .setPositiveButton(getString(R.string.Delete), (d, w) -> run(() -> { repository().delete(id); lists(null); }))
                    .setNegativeButton(getString(R.string.Cancel), null).show();
                else trackActions(id, rows.get(which - 2).track());
            })).show();
    }
    private void trackActions(String id, TrackRef track) {
        new BottomSheet.Builder(context, false, resources).setTitle(track.title())
            .setItems(new CharSequence[]{getString(R.string.WgPlaylistPlay), getString(R.string.WgPlaylistRemove)}, (d, which) -> run(() -> {
                if (which == 1) { repository().remove(id, track.key()); open(id); return; }
                List<PlaylistRepository.Row> rows = repository().resolve(id);
                ArrayList<MessageObject> messages = new ArrayList<>();
                MessageObject selected = null;
                for (var row : rows) {
                    if (row.available()) messages.add(row.message());
                    if (row.track().key().equals(track.key())) selected = row.message();
                }
                if (selected == null || !MediaController.getInstance().setCustomPlaylist(messages, selected)) message(R.string.WgPlaylistUnavailable);
            })).show();
    }
}
