package com.exteragram.messenger.player;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.backup.PreferencesUtils;
import com.exteragram.messenger.player.playlists.PlaylistsSheet;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.SharedAudioCell;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.MainTabsActivity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Account-bound music browser using the same cached pages and player as Shared Media. */
public final class MusicLibraryActivity extends BaseFragment implements MainTabsActivity.TabFragmentDelegate,
        NotificationCenter.NotificationCenterDelegate {
    private final ArrayList<MessageObject> songs = new ArrayList<>();
    private final HashSet<Integer> seen = new HashSet<>();
    private long owner, peer;
    private int generation, cursor;
    private boolean loading, end;
    private ListView list;
    private FrameLayout host;
    private TextView source, footer;
    private final Runnable timeout = () -> {
        generation++;
        loading = false;
        if (live() && footer != null) footer.setText(getString(R.string.Retry));
    };

    private boolean live() {
        return !isFinished && ExteraConfig.getShowMusicTab() && currentAccount == UserConfig.selectedAccount
                && owner > 0 && getUserConfig().getClientUserId() == owner;
    }

    private long savedPeer() {
        return MusicSource.read(owner, PreferencesUtils.getPreferences(MusicSource.CONFIG).getString("owner_" + owner, ""));
    }

    @Override
    public boolean onFragmentCreate() {
        owner = getUserConfig().getClientUserId();
        if (!live() || !super.onFragmentCreate()) return false;
        peer = savedPeer();
        getNotificationCenter().addObserver(this, NotificationCenter.mediaDidLoad);
        getNotificationCenter().addObserver(this, NotificationCenter.messagesDeleted);
        getNotificationCenter().addObserver(this, NotificationCenter.messagePlayingDidStart);
        getNotificationCenter().addObserver(this, NotificationCenter.messagePlayingDidReset);
        getNotificationCenter().addObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        return true;
    }

    @Override
    public void onFragmentDestroy() {
        generation++;
        AndroidUtilities.cancelRunOnUIThread(timeout);
        getNotificationCenter().removeObserver(this, NotificationCenter.mediaDidLoad);
        getNotificationCenter().removeObserver(this, NotificationCenter.messagesDeleted);
        getNotificationCenter().removeObserver(this, NotificationCenter.messagePlayingDidStart);
        getNotificationCenter().removeObserver(this, NotificationCenter.messagePlayingDidReset);
        getNotificationCenter().removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        super.onFragmentDestroy();
    }

    private TextView button(Context context, String title) {
        TextView view = new TextView(context);
        view.setText(title);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setTextSize(16);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(12), 0, dp(12), 0);
        view.setMinHeight(dp(52));
        view.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
        view.setBackground(Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector), 2));
        return view;
    }

    @Override
    public View createView(Context context) {
        actionBar.setTitle(getString(R.string.Music));
        host = new FrameLayout(context);
        host.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        host.addView(content, new FrameLayout.LayoutParams(-1, -1));
        source = button(context, "");
        source.setOnClickListener(v -> chooseSource());
        content.addView(source, -1, -2);
        if (ExteraConfig.getCustomPlaylistsEnabled()) {
            TextView playlists = button(context, getString(R.string.WgPlaylists));
            playlists.setOnClickListener(v -> {
                if (live()) PlaylistsSheet.openManager(context, getResourceProvider(), null, host);
            });
            content.addView(playlists, -1, -2);
        }
        list = new ListView(context);
        list.setDivider(null);
        list.setPadding(0, 0, 0, dp(108));
        list.setClipToPadding(false);
        footer = button(context, "");
        footer.setSingleLine(false);
        footer.setOnClickListener(v -> {
            if (end) reload(); else more();
        });
        list.addFooterView(footer, null, false);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (live() && view instanceof SharedAudioCell cell) cell.didPressedButton();
        });
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            if (!live() || !ExteraConfig.getCustomPlaylistsEnabled() || position >= songs.size()) return false;
            PlaylistsSheet.openAdd(context, getResourceProvider(), songs.get(position), host);
            return true;
        });
        content.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        fragmentView = host;
        reload();
        return fragmentView;
    }

    private final BaseAdapter adapter = new BaseAdapter() {
        @Override public int getCount() { return songs.size(); }
        @Override public MessageObject getItem(int position) { return songs.get(position); }
        @Override public long getItemId(int position) { return songs.get(position).getId(); }
        @Override public View getView(int position, View recycled, ViewGroup parent) {
            SharedAudioCell cell = recycled instanceof SharedAudioCell existing ? existing :
                    new SharedAudioCell(parent.getContext(), getResourceProvider());
            cell.setNeedPlayMessageListener(track -> live() && track.currentAccount == currentAccount
                    && track.getDialogId() == peer && MediaController.getInstance().setPlaylist(new ArrayList<>(songs), track, 0));
            cell.setMessageObject(getItem(position), true);
            return cell;
        }
    };

    private void chooseSource() {
        if (!live()) return;
        showDialog(new AlertDialog.Builder(getContext(), getResourceProvider()).setTitle(getString(R.string.WgMusicSource))
                .setItems(new String[]{getString(R.string.SavedMessages), getString(R.string.SelectChat), getString(R.string.Refresh)}, (d, which) -> {
                    if (!live()) return;
                    if (which == 0) select(owner);
                    else if (which == 1) pick();
                    else reload();
                }).create());
    }

    private void pick() {
        Bundle args = new Bundle();
        args.putBoolean("onlySelect", true);
        args.putBoolean("allowSwitchAccount", false);
        args.putBoolean("allowEncrypted", false);
        args.putBoolean("allowMultiSelection", false);
        args.putBoolean("canSelectTopics", false);
        DialogsActivity chooser = new DialogsActivity(args);
        chooser.setCurrentAccount(currentAccount);
        chooser.setDelegate((fragment, selected, text, param, notify, date, repeat, topics) -> {
            if (live() && fragment.getCurrentAccount() == currentAccount && selected.size() == 1) {
                long id = selected.get(0).dialogId;
                if (!DialogObject.isEncryptedDialog(id) && MusicSource.valid(Long.toString(id))) select(id);
            }
            fragment.finishFragment();
            return true;
        });
        presentFragment(chooser);
    }

    private void select(long id) {
        peer = id;
        PreferencesUtils.getPreferences(MusicSource.CONFIG).edit().putString("owner_" + owner, Long.toString(id)).apply();
        reload();
    }

    private void reload() {
        if (!live() || source == null) return;
        AndroidUtilities.cancelRunOnUIThread(timeout);
        String title = peer == owner ? getString(R.string.SavedMessages) : getMessagesController().getPeerName(peer);
        source.setText(getString(R.string.WgMusicSource) + " · " + (TextUtils.isEmpty(title) ? Long.toString(peer) : title) + " ▾");
        cursor = 0;
        loading = end = false;
        songs.clear();
        seen.clear();
        adapter.notifyDataSetChanged();
        more();
    }

    private void more() {
        if (!live() || loading || end) return;
        loading = true;
        footer.setText(getString(R.string.Loading));
        AndroidUtilities.runOnUIThread(timeout, 15000);
        getMediaDataController().loadMedia(peer, 50, cursor, 0, MediaDataController.MEDIA_MUSIC,
                0, 1, classGuid, ++generation, null, null);
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (!live() || account != currentAccount || list == null) return;
        if (id == NotificationCenter.mediaDidLoad) {
            if (!loading || (long) args[0] != peer || (int) args[3] != classGuid ||
                    (int) args[4] != MediaDataController.MEDIA_MUSIC || (int) args[7] != generation) return;
            AndroidUtilities.cancelRunOnUIThread(timeout);
            loading = false;
            int previous = cursor;
            for (Object entry : (ArrayList<?>) args[2]) {
                if (!(entry instanceof MessageObject song) || song.currentAccount != account || song.getDialogId() != peer || song.getId() <= 0) continue;
                if (cursor == 0 || cursor > song.getId()) cursor = song.getId();
                if (song.isMusic() && !song.deleted && seen.add(song.getId())) songs.add(song);
            }
            end = (boolean) args[5] || cursor == previous;
            footer.setText(getString(!end ? R.string.WgMusicMore : songs.isEmpty() ? R.string.WgMusicEmpty : R.string.Refresh));
        } else if (id == NotificationCenter.messagesDeleted) {
            long channel = (long) args[1];
            if (channel != 0 && peer != -channel) return;
            List<?> ids = (List<?>) args[0];
            songs.removeIf(song -> song.getChannelId() == channel && ids.contains(song.getId()));
        }
        adapter.notifyDataSetChanged();
    }

    @Override public void onParentScrollToTop() {
        if (list != null) list.setSelection(0);
    }

    @Override public boolean canParentTabsSlide(MotionEvent event, boolean forward) { return true; }
}
