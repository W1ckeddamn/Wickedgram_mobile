package com.exteragram.messenger.player.playlists;

import android.app.Dialog;
import android.content.Context;
import android.widget.EditText;
import android.widget.Toast;
import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.player.PlayerActions;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.ItemOptions;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import static org.telegram.messenger.LocaleController.getString;
import static com.exteragram.messenger.player.playlists.PlaylistLibrary.*;

/** Shared UI; all library IO is serialized off the UI thread. */
public final class PlaylistsSheet implements NotificationCenter.NotificationCenterDelegate {
    private final Context context;
    private final android.app.Activity activity;
    private final Theme.ResourcesProvider resources;
    private final int account;
    private final long owner;
    private final ArrayList<Dialog> dialogs = new ArrayList<>();
    private boolean observing;
    private PlaylistsSheet(Context context, Theme.ResourcesProvider resources, int account) {
        this.context = context; this.resources = resources; this.account = account;
        activity = AndroidUtilities.findActivity(context);
        owner = UserConfig.getInstance(account).getClientUserId();
    }
    public static void addMenu(ItemOptions menu, Context context, Theme.ResourcesProvider resources,
            MessageObject track, boolean allowAdd) {
        if (!ExteraConfig.getCustomPlaylistsEnabled() || track == null || PlayerActions.isServiceTrack(track)
                || track.isSecretMedia() || org.telegram.messenger.DialogObject.isEncryptedDialog(track.getDialogId())) return;
        int presentingAccount = UserConfig.selectedAccount;
        PlaylistsSheet sheet = new PlaylistsSheet(context, resources, presentingAccount);
        if (allowAdd && track.currentAccount == presentingAccount && PlaylistRepository.canAdd(track))
            menu.add(R.drawable.msg_add, getString(R.string.WgPlaylistAdd), () -> { menu.dismiss(); sheet.lists(track); });
        menu.add(R.drawable.msg_list, getString(R.string.WgPlaylists), () -> { menu.dismiss(); sheet.lists(null); });
    }
    private boolean live() {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed()
                && ExteraConfig.getCustomPlaylistsEnabled() && PlaylistPolicy.canPublish(account, owner,
                UserConfig.selectedAccount, UserConfig.getInstance(account).getClientUserId(), UserConfig.getInstance(account).isClientActivated());
    }
    private interface Work<T> { T run(PlaylistRepository repository) throws Exception; }
    private <T> void work(Work<T> operation, Consumer<T> done) { work(operation, done, null); }
    private <T> void work(Work<T> operation, Consumer<T> done, Runnable failed) {
        if (!live()) return;
        PlaylistRepository.QUEUE.postRunnable(() -> {
            try {
                if (!live()) return;
                PlaylistRepository repository = PlaylistRepository.forAccount(account);
                if (repository.ownerId() != owner) return;
                T result = operation.run(repository);
                AndroidUtilities.runOnUIThread(() -> { if (live()) done.accept(result); });
            } catch (Exception error) { AndroidUtilities.runOnUIThread(() -> { if (live()) { message(R.string.WgPlaylistError); if (failed != null) failed.run(); } }); }
        });
    }
    private void show(Dialog dialog) {
        if (!live()) return;
        if (!observing) {
            observing = true;
            NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.activeAccountChanged);
            NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.appDidLogout);
        }
        dialogs.add(dialog);
        dialog.setOnDismissListener(ignored -> {
            dialogs.remove(dialog);
            if (dialogs.isEmpty()) unobserve();
        });
        dialog.show();
    }
    private void unobserve() {
        if (!observing) return;
        observing = false;
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.activeAccountChanged);
        NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.appDidLogout);
    }
    @Override public void didReceivedNotification(int id, int eventAccount, Object... args) {
        if (!live() || id == NotificationCenter.appDidLogout) {
            for (Dialog dialog : new ArrayList<>(dialogs)) dialog.dismiss();
            unobserve();
        }
    }
    private void message(int resource) { Toast.makeText(context, getString(resource), Toast.LENGTH_SHORT).show(); }
    private void lists(MessageObject track) {
        work(PlaylistRepository::lists, lists -> {
            CharSequence[] labels = new CharSequence[lists.size() + 1];
            labels[0] = getString(R.string.WgPlaylistCreate);
            for (int i = 0; i < lists.size(); i++) labels[i + 1] = lists.get(i).title() + " (" + lists.get(i).tracks().size() + ")";
            // AlertDialog's list is scrollable; BottomSheet.setItems has a capped, non-scrolling container.
            show(new AlertDialog.Builder(context, resources).setTitle(getString(R.string.WgPlaylists))
                .setItems(labels, (dialog, which) -> {
                    if (!live()) return;
                    if (which == 0) editName(null, track);
                    else if (track != null) add(lists.get(which - 1).id(), track);
                    else open(lists.get(which - 1).id());
                }).create());
        });
    }
    private void add(String id, MessageObject track) {
        work(repository -> {
            if (!PlaylistRepository.canAdd(track) || track.currentAccount != account) return -1;
            return repository.add(id, track) ? 1 : 0;
        }, result -> message(result < 0 ? R.string.WgPlaylistUnavailable : result == 1 ? R.string.WgPlaylistAdded : R.string.WgPlaylistDuplicate));
    }
    private void editName(Playlist playlist, MessageObject track) {
        if (!live()) return;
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
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String title = input.getText().toString().trim();
                if (title.isEmpty()) { input.setError(getString(R.string.WgPlaylistNameRequired)); return; }
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                work(repository -> {
                    String id;
                    if (playlist == null) id = repository.create(title).id();
                    else { repository.rename(playlist.id(), title); id = playlist.id(); }
                    return id;
                }, id -> {
                    dialog.dismiss();
                    if (track != null) add(id, track); else open(id);
                }, () -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true));
            });
            input.requestFocus(); AndroidUtilities.showKeyboard(input);
        });
        show(dialog);
    }
    private void resolve(String id, Consumer<PlaylistRepository.Resolved> done) {
        work(repository -> repository, repository -> repository.resolveAsync(id,
            result -> { if (live()) done.accept(result); }, error -> { if (live()) message(R.string.WgPlaylistError); }));
    }
    private void open(String id) {
        resolve(id, result -> {
            Playlist playlist = result.playlist();
            if (playlist == null) return;
            List<PlaylistRepository.Row> rows = result.rows();
            CharSequence[] labels = new CharSequence[rows.size() + 2];
            labels[0] = getString(R.string.WgPlaylistRename);
            labels[1] = getString(R.string.WgPlaylistDelete);
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.get(i);
                String title = row.track().title().isEmpty() ? getString(R.string.AudioUnknownTitle) : row.track().title();
                labels[i + 2] = title + (row.available() ? "" : " · " + getString(R.string.WgPlaylistUnavailable));
            }
            show(new AlertDialog.Builder(context, resources).setTitle(playlist.title()).setItems(labels, (dialog, which) -> {
                if (!live()) return;
                if (which == 0) editName(playlist, null);
                else if (which == 1) show(new AlertDialog.Builder(context, resources)
                    .setTitle(getString(R.string.WgPlaylistDelete)).setMessage(getString(R.string.WgPlaylistDeleteConfirm))
                    .setPositiveButton(getString(R.string.Delete), (d, w) -> work(repository -> repository.delete(id), ignored -> lists(null)))
                    .setNegativeButton(getString(R.string.Cancel), null).create());
                else trackActions(id, rows.get(which - 2).track());
            }).create());
        });
    }
    private void trackActions(String id, TrackRef track) {
        show(new BottomSheet.Builder(context, false, resources).setTitle(track.title())
            .setItems(new CharSequence[]{getString(R.string.WgPlaylistPlay), getString(R.string.WgPlaylistRemove)}, (d, which) -> {
                if (!live()) return;
                if (which == 1) { work(repository -> repository.remove(id, track.key()), ignored -> open(id)); return; }
                resolve(id, result -> {
                    ArrayList<MessageObject> messages = new ArrayList<>();
                    MessageObject selected = null;
                    for (var row : result.rows()) {
                        if (row.available()) messages.add(row.message());
                        if (row.track().key().equals(track.key())) selected = row.message();
                    }
                    if (selected == null || !MediaController.getInstance().setCustomPlaylist(messages, selected)) message(R.string.WgPlaylistUnavailable);
                });
            }).create());
    }
}
