package com.exteragram.messenger.player;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.backup.PreferencesUtils;
import com.exteragram.messenger.player.playlists.PlaylistsSheet;
import com.exteragram.messenger.security.ChatLocks;
import com.exteragram.messenger.utils.ui.tabs.MainTabsUiHelper;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.SharedAudioCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Components.Bulletin;
import org.telegram.ui.Components.DialogsActivityTopPanelLayout;
import org.telegram.ui.Components.FlickerLoadingView;
import org.telegram.ui.Components.FragmentContextView;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.StickerEmptyView;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.MainTabsActivity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/** Account-bound music browser using the same cached pages and player as Shared Media. */
public final class MusicLibraryActivity extends BaseFragment implements MainTabsActivity.TabFragmentDelegate,
        NotificationCenter.NotificationCenterDelegate {
    private final ArrayList<MessageObject> songs = new ArrayList<>();
    /** The locked source opened here, until the app goes to the background. */
    private long unlockedPeer;
    private int unlockedSession;
    private boolean shownLocked;
    private final HashSet<Integer> seen = new HashSet<>();
    /** Own songs still being sent, by their temporary id. */
    private final HashMap<Integer, MessageObject> sending = new HashMap<>();
    private long owner, peer;
    private int generation, cursor;
    private boolean loading, end, failed;
    private RecyclerListView list;
    private LinearLayoutManager layoutManager;
    private StickerEmptyView empty;
    private FrameLayout host;
    private DialogsActivityTopPanelLayout playerPanel;
    private int bottomInset;
    private final Runnable timeout = () -> {
        generation++;
        loading = false;
        failed = true;
        if (live()) refresh();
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
        getNotificationCenter().addObserver(this, NotificationCenter.didReceiveNewMessages);
        getNotificationCenter().addObserver(this, NotificationCenter.messageReceivedByServer);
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
        getNotificationCenter().removeObserver(this, NotificationCenter.didReceiveNewMessages);
        getNotificationCenter().removeObserver(this, NotificationCenter.messageReceivedByServer);
        getNotificationCenter().removeObserver(this, NotificationCenter.messagesDeleted);
        getNotificationCenter().removeObserver(this, NotificationCenter.messagePlayingDidStart);
        getNotificationCenter().removeObserver(this, NotificationCenter.messagePlayingDidReset);
        getNotificationCenter().removeObserver(this, NotificationCenter.messagePlayingPlayStateChanged);
        Bulletin.removeDelegate(this);
        if (host != null) Bulletin.removeDelegate(host);
        super.onFragmentDestroy();
    }

    @Override
    public View createView(Context context) {
        actionBar.setTitle(getString(R.string.Music));
        host = new FrameLayout(context);
        host.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));

        empty = new StickerEmptyView(context, null, StickerEmptyView.STICKER_TYPE_NO_CONTACTS, getResourceProvider());
        fillEmpty(isLocked());
        empty.button.setVisibility(View.VISIBLE);
        empty.button.setOnClickListener(v -> {
            if (!live()) return;
            if (isLocked()) unlock();
            else pick();
        });
        empty.setVisibility(View.GONE);

        list = new RecyclerListView(context, getResourceProvider());
        list.setLayoutManager(layoutManager = new LinearLayoutManager(context));
        list.setClipToPadding(false);
        list.setItemAnimator(null);
        list.setVerticalScrollBarEnabled(false);
        list.setAdapter(adapter);
        list.setOnItemClickListener((view, position) -> {
            if (!live()) return;
            switch (adapter.getItemViewType(position)) {
                case TYPE_SOURCE -> chooseSource(view);
                case TYPE_PLAYLISTS -> PlaylistsSheet.openManager(context, getResourceProvider(), null, host);
                case TYPE_RETRY -> {
                    failed = false;
                    refresh();
                    more();
                }
                case TYPE_SONG -> {
                    if (view instanceof SharedAudioCell cell) cell.didPressedButton();
                }
            }
        });
        list.setOnItemLongClickListener((view, position) -> {
            if (!live() || !ExteraConfig.getCustomPlaylistsEnabled() || adapter.getItemViewType(position) != TYPE_SONG) return false;
            PlaylistsSheet.openAdd(context, getResourceProvider(), songs.get(position - headers()), host);
            return true;
        });
        list.setOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                loadIfNeeded();
            }
        });
        host.addView(list, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        // Below the source rows and above the bottom tabs.
        host.addView(empty, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.FILL, 0, 100, 0, 72));
        addPlayerPanel(context);
        final Bulletin.Delegate aboveTabs = new Bulletin.Delegate() {
            @Override
            public int getBottomOffset(int tag) {
                return bottomInset + MainTabsUiHelper.getTabsFabOffset(true);
            }
        };
        Bulletin.addDelegate(this, aboveTabs);
        Bulletin.addDelegate(host, aboveTabs);
        // The tab pager draws the title bar over the page, so the page itself has to start below it.
        applyInsets(AndroidUtilities.statusBarHeight, AndroidUtilities.navigationBarHeight);
        ViewCompat.setOnApplyWindowInsetsListener(host, (view, insets) -> {
            final Insets system = AndroidUtilities.getDefaultWindowInsets(insets, false);
            applyInsets(system.top, system.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        fragmentView = host;
        reload();
        return fragmentView;
    }

    /** The same mini player as above the chat list: without it the full player could not be opened from here. */
    private void addPlayerPanel(Context context) {
        playerPanel = new DialogsActivityTopPanelLayout(context);
        playerPanel.setPadding(dp(12), dp(4), dp(12), dp(4));
        // Posted: the height also changes during layout, where a new layout request would be lost.
        playerPanel.setOnAnimatedHeightChangedListener(() -> host.post(this::placeBelowPlayer));
        final FrameLayout wrapper = new FrameLayout(context);
        wrapper.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        playerPanel.addView(wrapper);
        playerPanel.setViewVisible(wrapper, true, false);
        final FragmentContextView player = new FragmentContextView(context, this, host, false, getResourceProvider()) {
            @Override
            public void setVisibility(int visibility) {
                playerPanel.setViewVisible(wrapper, visibility == VISIBLE);
            }
        };
        wrapper.addView(player);
        playerPanel.setCallFragmentContextView(player);
        host.addView(playerPanel, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
    }

    private void placeBelowPlayer() {
        final int height = (int) playerPanel.getAnimatedHeightWithPadding();
        setTopMargin(list, height);
        setTopMargin(empty, height + dp(100));
    }

    private static void setTopMargin(View view, int margin) {
        final ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
        if (params == null || params.topMargin == margin) return;
        params.topMargin = margin;
        view.requestLayout();
    }

    private void applyInsets(int top, int bottom) {
        bottomInset = bottom;
        host.setPadding(0, top + ActionBar.getCurrentActionBarHeight(), 0, 0);
        list.setPadding(0, 0, 0, bottom + dp(8) + MainTabsUiHelper.getAdditionalNavigationBarHeight(true)
                + MainTabsUiHelper.getFloatingTabsPadding(true));
    }

    private static final int TYPE_SOURCE = 0, TYPE_PLAYLISTS = 1, TYPE_SONG = 2, TYPE_LOADING = 3, TYPE_RETRY = 4;

    private int headers() {
        return ExteraConfig.getCustomPlaylistsEnabled() ? 2 : 1;
    }

    private final RecyclerListView.SelectionAdapter adapter = new RecyclerListView.SelectionAdapter() {
        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return holder.getItemViewType() != TYPE_LOADING;
        }

        @Override
        public int getItemCount() {
            return isLocked() ? headers() : headers() + songs.size() + (end ? 0 : 1);
        }

        @Override
        public int getItemViewType(int position) {
            if (position < headers()) return position == 0 ? TYPE_SOURCE : TYPE_PLAYLISTS;
            if (position < headers() + songs.size()) return TYPE_SONG;
            return failed ? TYPE_RETRY : TYPE_LOADING;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            View view;
            if (type == TYPE_SONG) {
                SharedAudioCell cell = new SharedAudioCell(parent.getContext(), getResourceProvider());
                cell.setNeedPlayMessageListener(track -> live() && track.currentAccount == currentAccount
                        && track.getDialogId() == peer && MediaController.getInstance().setPlaylist(new ArrayList<>(songs), track, 0));
                view = cell;
            } else if (type == TYPE_LOADING) {
                FlickerLoadingView flicker = new FlickerLoadingView(parent.getContext(), getResourceProvider());
                flicker.setIsSingleCell(true);
                flicker.setViewType(FlickerLoadingView.AUDIO_TYPE);
                view = flicker;
            } else {
                view = new TextCell(parent.getContext(), getResourceProvider());
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            switch (holder.getItemViewType()) {
                case TYPE_SOURCE -> ((TextCell) holder.itemView).setTextAndValueAndIcon(getString(R.string.WgMusicSource), sourceName(),
                        peer == owner ? R.drawable.msg_saved : R.drawable.msg_media, true);
                case TYPE_PLAYLISTS -> ((TextCell) holder.itemView).setTextAndIcon(getString(R.string.WgPlaylists), R.drawable.msg_list, true);
                case TYPE_RETRY -> ((TextCell) holder.itemView).setTextAndIcon(getString(R.string.Retry), R.drawable.msg_retry, false);
                case TYPE_SONG -> ((SharedAudioCell) holder.itemView).setMessageObject(songs.get(position - headers()), true);
            }
        }
    };

    @SuppressLint("NotifyDataSetChanged")
    private void refresh() {
        if (list == null) return;
        adapter.notifyDataSetChanged();
        final boolean locked = isLocked();
        if (locked != shownLocked) fillEmpty(locked);
        final boolean isEmpty = locked || end && songs.isEmpty();
        if (isEmpty != (empty.getVisibility() == View.VISIBLE)) {
            empty.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        }
        // A short page may leave the end of the list on screen, where no scroll event will ask for more.
        list.post(this::loadIfNeeded);
    }

    /** Songs of a locked chat are its content too, so they wait for the same unlock. */
    private boolean isLocked() {
        return ChatLocks.hidesContent(currentAccount, peer) && ChatLocks.isDeviceSecure()
                && (unlockedPeer != peer || unlockedSession != ChatLocks.session());
    }

    private void fillEmpty(boolean locked) {
        shownLocked = locked;
        empty.title.setText(getString(locked ? R.string.WgLockChatLocked : R.string.WgMusicEmptyTitle));
        empty.subtitle.setText(locked ? sourceName() : getString(R.string.WgMusicEmptyText));
        empty.button.setText(getString(locked ? R.string.WgLockUnlock : R.string.SelectChat), false);
    }

    private void unlock() {
        final long asked = peer;
        ChatLocks.authenticate(getString(R.string.WgLockUnlockTitle), null, () -> {
            unlockedPeer = asked;
            unlockedSession = ChatLocks.session();
            ChatLocks.onContentShown();
            if (live() && asked == peer) reload();
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        if (list == null) return;
        // The lock may have been switched, or the app may have been away, since the list was drawn.
        if (isLocked() != shownLocked) {
            refresh();
            if (!shownLocked) more();
        }
    }

    private void loadIfNeeded() {
        if (!failed && list != null && layoutManager.findLastVisibleItemPosition() >= adapter.getItemCount() - 6) more();
    }

    private String sourceName() {
        String title = peer == owner ? getString(R.string.SavedMessages) : getMessagesController().getPeerName(peer);
        return TextUtils.isEmpty(title) ? "ID " + Math.abs(peer) : title;
    }

    private void chooseSource(View anchor) {
        ItemOptions.makeOptions(this, anchor)
                .addChecked(peer == owner, getString(R.string.SavedMessages), () -> {
                    if (live()) select(owner);
                })
                .addChecked(peer != owner, peer == owner ? getString(R.string.SelectChat) : getString(R.string.SelectChat) + " · " + sourceName(), () -> {
                    if (live()) pick();
                })
                .add(R.drawable.msg_retry, getString(R.string.Refresh), this::reload)
                .setGravity(Gravity.RIGHT)
                .show();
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
        if (!live() || list == null) return;
        AndroidUtilities.cancelRunOnUIThread(timeout);
        cursor = 0;
        loading = end = failed = false;
        songs.clear();
        seen.clear();
        sending.clear();
        refresh();
        more();
    }

    private void more() {
        if (!live() || loading || end || failed || isLocked()) return;
        loading = true;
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
        } else if (id == NotificationCenter.didReceiveNewMessages) {
            if ((long) args[0] != peer || (boolean) args[2]) return;
            boolean added = false;
            for (Object entry : (ArrayList<?>) args[1]) {
                if (!(entry instanceof MessageObject song) || !song.isMusic() || song.getDialogId() != peer) continue;
                if (song.getId() > 0) added |= addNew(song);
                else sending.put(song.getId(), song);
            }
            if (!added) return;
        } else if (id == NotificationCenter.messageReceivedByServer) {
            if ((long) args[3] != peer || (boolean) args[6]) return;
            MessageObject song = sending.remove((Integer) args[0]);
            if (song == null) return;
            song.messageOwner.id = (Integer) args[1];
            if (!addNew(song)) return;
        } else if (id == NotificationCenter.messagesDeleted) {
            long channel = (long) args[1];
            if (channel != 0 && peer != -channel) return;
            List<?> ids = (List<?>) args[0];
            if (!songs.removeIf(song -> song.getChannelId() == channel && ids.contains(song.getId()))) return;
        } else {
            for (int i = 0; i < list.getChildCount(); i++) {
                if (list.getChildAt(i) instanceof SharedAudioCell cell && cell.getMessage() != null) cell.updateButtonState(false, true);
            }
            return;
        }
        refresh();
    }

    /** Newest first, as the server returns them. */
    private boolean addNew(MessageObject song) {
        if (song.deleted || !seen.add(song.getId())) return false;
        int index = 0;
        while (index < songs.size() && songs.get(index).getId() > song.getId()) index++;
        songs.add(index, song);
        return true;
    }

    @Override public void onParentScrollToTop() {
        if (list != null) list.smoothScrollToPosition(0);
    }

    @Override public boolean canParentTabsSlide(MotionEvent event, boolean forward) { return true; }
}
