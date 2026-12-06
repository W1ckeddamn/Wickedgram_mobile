package com.exteragram.messenger.player.playlists;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;
import static com.exteragram.messenger.player.playlists.PlaylistLibrary.*;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.player.PlayerActions;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.OutlineTextContainerView;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Native Telegram bottom-sheet UI for local playlists; all library IO runs off the UI thread. */
public final class PlaylistsSheet implements NotificationCenter.NotificationCenterDelegate {

    private static final int MAX_TITLE_LENGTH = 80;
    private static final int TYPE_CREATE_ACTION = 0;
    private static final int TYPE_PLAYLIST = 1;
    private static final int TYPE_TRACK = 2;

    private final Context context;
    private final Activity activity;
    private final Theme.ResourcesProvider resources;
    private final int account;
    private final long owner;
    private final FrameLayout externalBulletinHost;
    private final ArrayList<Dialog> dialogs = new ArrayList<>();
    private boolean observing;

    private MessageObject addingTrack;
    private MessageObject currentPlayingTrack;
    private List<Playlist> playlists = List.of();
    private Playlist activePlaylist;
    private List<PlaylistRepository.Row> activeRows = List.of();

    private BottomSheet mainSheet;
    private FrameLayout sheetRoot;
    private FrameLayout sheetBulletinHost;
    private ImageView backButton;
    private TextView titleView;
    private TextView subtitleView;
    private ImageView headerAddButton;
    private ImageView headerMoreButton;
    private RecyclerListView listView;
    private PlaylistAdapter adapter;
    private LinearLayout emptyView;
    private TextView emptyTextView;

    private PlaylistsSheet(Context context, Theme.ResourcesProvider resources, int account, FrameLayout externalBulletinHost) {
        this.context = context;
        this.resources = resources;
        this.account = account;
        this.externalBulletinHost = externalBulletinHost;
        this.activity = AndroidUtilities.findActivity(context);
        this.owner = UserConfig.getInstance(account).getClientUserId();
    }

    public static void addMenu(ItemOptions menu, Context context, Theme.ResourcesProvider resources,
            MessageObject track, boolean allowAdd) {
        addMenu(menu, context, resources, track, allowAdd, null);
    }

    public static void addMenu(ItemOptions menu, Context context, Theme.ResourcesProvider resources,
            MessageObject track, boolean allowAdd, FrameLayout bulletinHost) {
        if (!ExteraConfig.getCustomPlaylistsEnabled() || track == null || PlayerActions.isServiceTrack(track)
                || track.isSecretMedia() || org.telegram.messenger.DialogObject.isEncryptedDialog(track.getDialogId())) {
            return;
        }
        int presentingAccount = UserConfig.selectedAccount;
        if (allowAdd && track.currentAccount == presentingAccount && PlaylistRepository.canAdd(track)) {
            menu.add(R.drawable.msg_add, getString(R.string.WgPlaylistAdd), () -> {
                menu.dismiss();
                openAdd(context, resources, track, bulletinHost);
            });
        }
        menu.add(R.drawable.msg_list, getString(R.string.WgPlaylists), () -> {
            menu.dismiss();
            openManager(context, resources, track, bulletinHost);
        });
    }

    public static void openManager(Context context, Theme.ResourcesProvider resources,
            MessageObject playingTrack, FrameLayout bulletinHost) {
        if (!ExteraConfig.getCustomPlaylistsEnabled()) return;
        int presentingAccount = UserConfig.selectedAccount;
        PlaylistsSheet sheet = new PlaylistsSheet(context, resources, presentingAccount, bulletinHost);
        if (!sheet.live()) return;
        sheet.currentPlayingTrack = canAddOnAccount(playingTrack, presentingAccount) ? playingTrack : null;
        sheet.addingTrack = null;
        sheet.openSheet();
        sheet.loadPlaylists();
    }

    public static void openAdd(Context context, Theme.ResourcesProvider resources,
            MessageObject track, FrameLayout bulletinHost) {
        if (!ExteraConfig.getCustomPlaylistsEnabled() || track == null) return;
        int presentingAccount = UserConfig.selectedAccount;
        if (!canAddOnAccount(track, presentingAccount)) return;
        PlaylistsSheet sheet = new PlaylistsSheet(context, resources, presentingAccount, bulletinHost);
        if (!sheet.live()) return;
        sheet.addingTrack = track;
        sheet.currentPlayingTrack = track;
        sheet.openSheet();
        sheet.loadPlaylists();
    }

    private static boolean canAddOnAccount(MessageObject track, int account) {
        return track != null && track.currentAccount == account && PlaylistRepository.canAdd(track);
    }

    private boolean live() {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed()
                && ExteraConfig.getCustomPlaylistsEnabled()
                && PlaylistPolicy.canPublish(
                        account,
                        owner,
                        UserConfig.selectedAccount,
                        UserConfig.getInstance(account).getClientUserId(),
                        UserConfig.getInstance(account).isClientActivated()
                );
    }

    private interface Work<T> {
        T run(PlaylistRepository repository) throws Exception;
    }

    private <T> void work(Work<T> operation, Consumer<T> done) {
        work(operation, done, null);
    }

    private <T> void work(Work<T> operation, Consumer<T> done, Runnable failed) {
        if (!live()) return;
        PlaylistRepository.QUEUE.postRunnable(() -> {
            try {
                if (!live()) return;
                PlaylistRepository repository = PlaylistRepository.forAccount(account);
                if (repository.ownerId() != owner) return;
                T result = operation.run(repository);
                AndroidUtilities.runOnUIThread(() -> {
                    if (live()) done.accept(result);
                });
            } catch (Exception error) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (live()) {
                        showBulletin(R.raw.error, R.string.WgPlaylistError);
                        if (failed != null) failed.run();
                    }
                });
            }
        });
    }

    private void trackDialog(Dialog dialog) {
        if (!live()) return;
        if (!observing) {
            observing = true;
            NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.activeAccountChanged);
            NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.appDidLogout);
        }
        dialogs.add(dialog);
        dialog.setOnDismissListener(ignored -> {
            dialogs.remove(dialog);
            if (dialog == mainSheet) {
                mainSheet = null;
            }
            if (dialogs.isEmpty()) {
                unobserve();
            }
        });
        dialog.show();
    }

    private void unobserve() {
        if (!observing) return;
        observing = false;
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.activeAccountChanged);
        NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.appDidLogout);
    }

    @Override
    public void didReceivedNotification(int id, int eventAccount, Object... args) {
        if (!live() || id == NotificationCenter.appDidLogout) {
            for (Dialog dialog : new ArrayList<>(dialogs)) {
                dialog.dismiss();
            }
            unobserve();
        }
    }

    private int color(int key) {
        return Theme.getColor(key, resources);
    }

    private void showBulletin(int rawRes, int textRes) {
        showBulletin(rawRes, getString(textRes), false);
    }

    private void showBulletin(int rawRes, CharSequence text, boolean preferExternal) {
        FrameLayout target = preferExternal && externalBulletinHost != null ? externalBulletinHost : sheetBulletinHost;
        if (target == null) target = externalBulletinHost;
        if (target != null && target.isAttachedToWindow()) {
            BulletinFactory.of(target, resources).createSimpleBulletin(rawRes, text).show();
            return;
        }
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void openSheet() {
        BottomSheet sheet = new BottomSheet(context, false, resources);
        sheet.fixNavigationBar();
        mainSheet = sheet;

        int maxHeight = Math.max(dp(360), Math.round(AndroidUtilities.displaySize.y * 0.72f));
        sheetRoot = new FrameLayout(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int hSize = MeasureSpec.getSize(heightMeasureSpec);
                int hMode = MeasureSpec.getMode(heightMeasureSpec);
                int capped = hMode == MeasureSpec.UNSPECIFIED ? maxHeight : Math.min(hSize, maxHeight);
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(capped, MeasureSpec.AT_MOST));
            }
        };
        sheetRoot.setBackgroundColor(color(Theme.key_dialogBackground));

        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        sheetRoot.addView(column, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(8), dp(6), dp(8), dp(6));
        column.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 56));

        backButton = createHeaderIconButton(R.drawable.ic_ab_back, getString(R.string.Back));
        backButton.setVisibility(View.GONE);
        backButton.setOnClickListener(v -> {
            activePlaylist = null;
            activeRows = List.of();
            updateUi();
            loadPlaylists();
        });
        header.addView(backButton, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL, 0, 0, 4, 0));

        LinearLayout titleColumn = new LinearLayout(context);
        titleColumn.setOrientation(LinearLayout.VERTICAL);
        titleColumn.setPadding(dp(10), 0, dp(8), 0);
        header.addView(titleColumn, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));

        titleView = new TextView(context);
        titleView.setTextColor(color(Theme.key_dialogTextBlack));
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleColumn.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        subtitleView = new TextView(context);
        subtitleView.setTextColor(color(Theme.key_dialogTextGray3));
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        subtitleView.setSingleLine(true);
        subtitleView.setEllipsize(TextUtils.TruncateAt.END);
        subtitleView.setVisibility(View.GONE);
        titleColumn.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));

        headerAddButton = createHeaderIconButton(R.drawable.msg_add, getString(R.string.WgPlaylistCreate));
        headerAddButton.setOnClickListener(v -> {
            if (activePlaylist == null) {
                openNameSheet(null, addingTrack);
            } else if (currentPlayingTrack != null) {
                addTrack(activePlaylist.id(), currentPlayingTrack, false);
            }
        });
        header.addView(headerAddButton, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL));

        headerMoreButton = createHeaderIconButton(R.drawable.ic_ab_other, getString(R.string.AccDescrMoreOptions));
        headerMoreButton.setVisibility(View.GONE);
        headerMoreButton.setOnClickListener(v -> {
            if (activePlaylist != null) {
                showPlaylistOptions(headerMoreButton, activePlaylist);
            }
        });
        header.addView(headerMoreButton, LayoutHelper.createLinear(44, 44, Gravity.CENTER_VERTICAL));

        View divider = new View(context);
        divider.setBackgroundColor(color(Theme.key_divider));
        column.addView(divider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));

        FrameLayout body = new FrameLayout(context);
        body.setMinimumHeight(dp(220));
        column.addView(body, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        listView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setAdapter(adapter = new PlaylistAdapter());
        listView.setVerticalScrollBarEnabled(false);
        listView.setPadding(0, dp(4), 0, dp(8));
        listView.setClipToPadding(false);
        listView.setOnItemClickListener((view, position) -> onRowClicked(position));
        listView.setOnItemLongClickListener((view, position) -> onRowLongClicked(view, position));
        body.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        emptyView = new LinearLayout(context);
        emptyView.setOrientation(LinearLayout.VERTICAL);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(dp(24), dp(36), dp(24), dp(36));
        emptyView.setVisibility(View.GONE);

        ImageView emptyIcon = new ImageView(context);
        emptyIcon.setImageResource(R.drawable.music_empty);
        emptyIcon.setColorFilter(new PorterDuffColorFilter(color(Theme.key_dialogTextGray3), PorterDuff.Mode.MULTIPLY));
        emptyView.addView(emptyIcon, LayoutHelper.createLinear(48, 48, Gravity.CENTER_HORIZONTAL));

        emptyTextView = new TextView(context);
        emptyTextView.setTextColor(color(Theme.key_dialogTextGray3));
        emptyTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        emptyTextView.setGravity(Gravity.CENTER);
        emptyView.addView(emptyTextView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 10, 0, 0));
        body.addView(emptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));

        sheetBulletinHost = new FrameLayout(context);
        sheetRoot.addView(sheetBulletinHost, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        sheet.setCustomView(sheetRoot);
        updateUi();
        trackDialog(sheet);
    }

    private ImageView createHeaderIconButton(int iconRes, String description) {
        ImageView button = new ImageView(context);
        button.setScaleType(ImageView.ScaleType.CENTER);
        button.setImageResource(iconRes);
        button.setColorFilter(new PorterDuffColorFilter(color(Theme.key_dialogTextBlack), PorterDuff.Mode.SRC_IN));
        button.setBackground(Theme.createSelectorDrawable(color(Theme.key_listSelector), 1, dp(22)));
        button.setContentDescription(description);
        return button;
    }

    private void loadPlaylists() {
        work(PlaylistRepository::lists, result -> {
            playlists = result != null ? result : List.of();
            if (activePlaylist != null) {
                Playlist refreshed = null;
                for (Playlist p : playlists) {
                    if (p.id().equals(activePlaylist.id())) {
                        refreshed = p;
                        break;
                    }
                }
                if (refreshed == null) {
                    activePlaylist = null;
                    activeRows = List.of();
                } else {
                    activePlaylist = refreshed;
                }
            }
            updateUi();
        });
    }

    private void openPlaylist(String id) {
        work(repository -> repository, repository -> repository.resolveAsync(id, result -> {
            if (!live() || result == null || result.playlist() == null) return;
            activePlaylist = result.playlist();
            activeRows = result.rows();
            updateUi();
        }, error -> {
            if (live()) showBulletin(R.raw.error, R.string.WgPlaylistError);
        }));
    }

    private void updateUi() {
        if (titleView == null) return;
        if (activePlaylist == null) {
            backButton.setVisibility(View.GONE);
            headerMoreButton.setVisibility(View.GONE);
            headerAddButton.setVisibility(View.VISIBLE);
            headerAddButton.setContentDescription(getString(R.string.WgPlaylistCreate));
            titleView.setText(getString(addingTrack != null ? R.string.WgPlaylistAdd : R.string.WgPlaylists));
            if (addingTrack != null) {
                String trackTitle = TextUtils.isEmpty(addingTrack.getMusicTitle()) ? getString(R.string.AudioUnknownTitle) : addingTrack.getMusicTitle();
                String trackAuthor = addingTrack.getMusicAuthor();
                subtitleView.setText(TextUtils.isEmpty(trackAuthor) ? trackTitle : trackTitle + " — " + trackAuthor);
                subtitleView.setVisibility(View.VISIBLE);
            } else {
                subtitleView.setVisibility(View.GONE);
            }
            boolean noPlaylists = playlists.isEmpty();
            emptyView.setVisibility(noPlaylists ? View.VISIBLE : View.GONE);
            emptyTextView.setText(getString(R.string.WgPlaylistsEmpty));
        } else {
            backButton.setVisibility(View.VISIBLE);
            headerMoreButton.setVisibility(View.VISIBLE);
            boolean canQuickAdd = currentPlayingTrack != null && canAddOnAccount(currentPlayingTrack, account);
            headerAddButton.setVisibility(canQuickAdd ? View.VISIBLE : View.GONE);
            headerAddButton.setContentDescription(getString(R.string.WgPlaylistAddCurrent));
            titleView.setText(activePlaylist.title());
            subtitleView.setText(LocaleController.formatPluralString("MusicFiles", activeRows.size()));
            subtitleView.setVisibility(View.VISIBLE);
            emptyView.setVisibility(activeRows.isEmpty() ? View.VISIBLE : View.GONE);
            emptyTextView.setText(getString(R.string.WgPlaylistTracksEmpty));
        }
        adapter.notifyDataSetChanged();
    }

    private void onRowClicked(int position) {
        if (!live()) return;
        if (activePlaylist == null) {
            if (position == 0) {
                openNameSheet(null, addingTrack);
                return;
            }
            int idx = position - 1;
            if (idx < 0 || idx >= playlists.size()) return;
            Playlist chosen = playlists.get(idx);
            if (addingTrack != null) {
                addTrack(chosen.id(), addingTrack, true);
            } else {
                openPlaylist(chosen.id());
            }
            return;
        }
        if (position < 0 || position >= activeRows.size()) return;
        PlaylistRepository.Row row = activeRows.get(position);
        if (!row.available()) {
            showBulletin(R.raw.error, R.string.WgPlaylistUnavailable);
            return;
        }
        playPlaylistFrom(activePlaylist.id(), row.track().key());
    }

    private boolean onRowLongClicked(View view, int position) {
        if (!live()) return false;
        if (activePlaylist == null) {
            int idx = position - 1;
            if (idx < 0 || idx >= playlists.size()) return false;
            showPlaylistOptions(view, playlists.get(idx));
            return true;
        }
        if (position < 0 || position >= activeRows.size()) return false;
        PlaylistRepository.Row row = activeRows.get(position);
        showTrackOptions(view, activePlaylist.id(), row);
        return true;
    }

    private void addTrack(String playlistId, MessageObject track, boolean dismissOnSuccess) {
        work(repository -> {
            if (!canAddOnAccount(track, account)) return -1;
            return repository.add(playlistId, track) ? 1 : 0;
        }, result -> {
            if (result < 0) {
                showBulletin(R.raw.error, R.string.WgPlaylistUnavailable);
                return;
            }
            if (result == 0) {
                showBulletin(R.raw.chats_infotip, R.string.WgPlaylistDuplicate);
                return;
            }
            if (dismissOnSuccess && mainSheet != null) {
                mainSheet.dismiss();
                showBulletin(R.raw.ic_save_to_music, getString(R.string.WgPlaylistAdded), true);
            } else {
                showBulletin(R.raw.ic_save_to_music, R.string.WgPlaylistAdded);
                if (activePlaylist != null && activePlaylist.id().equals(playlistId)) {
                    openPlaylist(playlistId);
                } else {
                    loadPlaylists();
                }
            }
        });
    }

    private void removeTrack(String playlistId, TrackKey key) {
        work(repository -> repository.remove(playlistId, key), removed -> {
            if (removed) {
                showBulletin(R.raw.ic_delete, R.string.WgPlaylistRemoved);
            }
            openPlaylist(playlistId);
        });
    }

    private void playPlaylistFrom(String playlistId, TrackKey selectedKey) {
        work(repository -> repository, repository -> repository.resolveAsync(playlistId, result -> {
            if (!live() || result == null) return;
            ArrayList<MessageObject> messages = new ArrayList<>();
            MessageObject selected = null;
            for (var row : result.rows()) {
                if (row.available()) {
                    messages.add(row.message());
                    if (selectedKey == null && selected == null) {
                        selected = row.message();
                    }
                }
                if (selectedKey != null && row.track().key().equals(selectedKey)) {
                    selected = row.message();
                }
            }
            if (selected == null || !MediaController.getInstance().setCustomPlaylist(messages, selected)) {
                showBulletin(R.raw.error, R.string.WgPlaylistUnavailable);
                return;
            }
            if (mainSheet != null) {
                mainSheet.dismiss();
            }
        }, error -> {
            if (live()) showBulletin(R.raw.error, R.string.WgPlaylistError);
        }));
    }

    private void showPlaylistOptions(View anchor, Playlist playlist) {
        ViewGroup host = mainSheet != null ? mainSheet.getContainer() : null;
        if (host == null) return;
        ItemOptions menu = ItemOptions.makeOptions(host, resources, anchor);
        if (anchor instanceof RowView) {
            menu.setScrimViewBackground(Theme.createRoundRectDrawable(dp(8), color(Theme.key_dialogBackground)));
        } else {
            menu.setScrimViewBackground(Theme.createCircleDrawable(dp(18), color(Theme.key_dialogBackground)));
        }
        menu.setGravity(LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT);
        if (!playlist.tracks().isEmpty()) {
            menu.add(R.drawable.msg_round_play_m, getString(R.string.WgPlaylistPlay), () -> {
                menu.dismiss();
                playPlaylistFrom(playlist.id(), null);
            });
        }
        menu.add(R.drawable.msg_edit, getString(R.string.WgPlaylistRename), () -> {
            menu.dismiss();
            openNameSheet(playlist, null);
        });
        menu.add(R.drawable.msg_delete, getString(R.string.WgPlaylistDelete), true, () -> {
            menu.dismiss();
            confirmDeletePlaylist(playlist);
        });
        menu.setDismissOnMoveOutside(true);
        menu.show();
    }

    private void showTrackOptions(View anchor, String playlistId, PlaylistRepository.Row row) {
        ViewGroup host = mainSheet != null ? mainSheet.getContainer() : null;
        if (host == null) return;
        ItemOptions menu = ItemOptions.makeOptions(host, resources, anchor);
        if (anchor instanceof RowView) {
            menu.setScrimViewBackground(Theme.createRoundRectDrawable(dp(8), color(Theme.key_dialogBackground)));
        } else {
            menu.setScrimViewBackground(Theme.createCircleDrawable(dp(18), color(Theme.key_dialogBackground)));
        }
        menu.setGravity(LocaleController.isRTL ? Gravity.LEFT : Gravity.RIGHT);
        if (row.available()) {
            menu.add(R.drawable.msg_round_play_m, getString(R.string.WgPlaylistPlay), () -> {
                menu.dismiss();
                playPlaylistFrom(playlistId, row.track().key());
            });
        }
        menu.add(R.drawable.msg_delete, getString(R.string.WgPlaylistRemove), true, () -> {
            menu.dismiss();
            removeTrack(playlistId, row.track().key());
        });
        menu.setDismissOnMoveOutside(true);
        menu.show();
    }

    private void confirmDeletePlaylist(Playlist playlist) {
        if (!live()) return;
        AlertDialog dialog = new AlertDialog.Builder(context, resources)
                .setTitle(getString(R.string.WgPlaylistDelete))
                .setMessage(getString(R.string.WgPlaylistDeleteConfirm))
                .setPositiveButton(getString(R.string.Delete), (d, w) ->
                        work(repository -> repository.delete(playlist.id()), ignored -> {
                            if (activePlaylist != null && activePlaylist.id().equals(playlist.id())) {
                                activePlaylist = null;
                                activeRows = List.of();
                            }
                            showBulletin(R.raw.ic_delete, R.string.WgPlaylistDeleted);
                            loadPlaylists();
                        }))
                .setNegativeButton(getString(R.string.Cancel), null)
                .create();
        dialog.setOnShowListener(ignored -> {
            View button = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (button instanceof TextView) {
                ((TextView) button).setTextColor(color(Theme.key_text_RedBold));
            }
        });
        trackDialog(dialog);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void openNameSheet(Playlist playlist, MessageObject trackToAdd) {
        if (!live()) return;
        BottomSheet inputSheet = new BottomSheet(context, true, resources) {
            {
                waitingKeyboard = true;
                smoothKeyboardAnimationEnabled = true;
            }
        };
        inputSheet.fixNavigationBar();
        inputSheet.setTitle(getString(playlist == null ? R.string.WgPlaylistCreate : R.string.WgPlaylistRename), true);

        ScrollView scrollView = new ScrollView(context);
        LinearLayout contentLayout = new LinearLayout(context);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setPadding(dp(20), dp(4), dp(20), dp(4));
        scrollView.addView(contentLayout, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP));
        contentLayout.setOnTouchListener((v, event) -> true);

        OutlineTextContainerView outlineContainer = new OutlineTextContainerView(context, resources);
        outlineContainer.setText(getString(R.string.WgPlaylistName));

        EditTextBoldCursor editText = new EditTextBoldCursor(context) {
            @Override
            protected void onFocusChanged(boolean focused, int direction, Rect previouslyFocusedRect) {
                super.onFocusChanged(focused, direction, previouslyFocusedRect);
                outlineContainer.animateSelection(focused || isFocused() ? 1f : 0f);
            }
        };
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        editText.setTextColor(color(Theme.key_dialogTextBlack));
        editText.setHintTextColor(color(Theme.key_windowBackgroundWhiteHintText));
        editText.setCursorColor(color(Theme.key_windowBackgroundWhiteInputFieldActivated));
        editText.setCursorSize(dp(20));
        editText.setCursorWidth(1.5f);
        editText.setBackground(null);
        editText.setSingleLine(true);
        editText.setTypeface(Typeface.DEFAULT);
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
        editText.setImeOptions(EditorInfo.IME_ACTION_DONE);
        editText.setPadding(dp(15), 0, dp(15), 0);
        editText.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX_TITLE_LENGTH)});
        editText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                outlineContainer.animateError(0f);
            }
        });
        outlineContainer.attachEditText(editText);
        outlineContainer.addView(editText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));

        if (playlist != null) {
            editText.setText(playlist.title());
            editText.setSelection(editText.length());
        }
        contentLayout.addView(outlineContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 58, 0, 8, 0, 0));

        ButtonWithCounterView submitButton = new ButtonWithCounterView(context, resources).setRound();
        submitButton.setText(getString(playlist == null ? R.string.Create : R.string.Save), false);
        submitButton.setTextColor(color(Theme.key_featuredStickers_buttonText));
        contentLayout.addView(submitButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 16, 0, 16));

        Runnable submit = () -> {
            String title = editText.getText().toString().trim();
            if (title.isEmpty()) {
                outlineContainer.animateError(1f);
                outlineContainer.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                AndroidUtilities.shakeView(outlineContainer);
                return;
            }
            submitButton.setLoading(true);
            submitButton.setEnabled(false);
            work(repository -> {
                if (playlist == null) {
                    return repository.create(title).id();
                }
                repository.rename(playlist.id(), title);
                return playlist.id();
            }, id -> {
                inputSheet.dismiss();
                if (trackToAdd != null) {
                    addTrack(id, trackToAdd, true);
                } else if (activePlaylist != null && activePlaylist.id().equals(id)) {
                    openPlaylist(id);
                } else {
                    openPlaylist(id);
                }
            }, () -> {
                submitButton.setLoading(false);
                submitButton.setEnabled(true);
            });
        };

        submitButton.setOnClickListener(v -> submit.run());
        editText.setOnEditorActionListener((textView, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit.run();
                return true;
            }
            return false;
        });

        inputSheet.setCustomView(scrollView);
        inputSheet.setOnShowListener(ignored -> AndroidUtilities.runOnUIThread(() -> {
            editText.requestFocus();
            AndroidUtilities.showKeyboard(editText);
        }, 80));
        trackDialog(inputSheet);
    }

    private boolean isPlayingTrackKey(TrackKey key) {
        if (!MediaController.getInstance().isCustomPlaylist()) return false;
        MessageObject playing = MediaController.getInstance().getPlayingMessageObject();
        if (playing == null || playing.currentAccount != account) return false;
        return key.ownerId() == owner
                && key.dialogId() == playing.getDialogId()
                && key.messageId() == playing.getId();
    }

    private final class PlaylistAdapter extends RecyclerListView.SelectionAdapter {
        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            return true;
        }

        @Override
        public int getItemCount() {
            if (activePlaylist == null) {
                return 1 + playlists.size();
            }
            return activeRows.size();
        }

        @Override
        public int getItemViewType(int position) {
            if (activePlaylist == null) {
                return position == 0 ? TYPE_CREATE_ACTION : TYPE_PLAYLIST;
            }
            return TYPE_TRACK;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new RecyclerListView.Holder(new RowView(context));
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            RowView row = (RowView) holder.itemView;
            int viewType = holder.getItemViewType();
            if (viewType == TYPE_CREATE_ACTION) {
                row.bindCreateAction();
                return;
            }
            if (viewType == TYPE_PLAYLIST) {
                Playlist playlist = playlists.get(position - 1);
                row.bindPlaylist(playlist);
                return;
            }
            PlaylistRepository.Row item = activeRows.get(position);
            row.bindTrack(activePlaylist.id(), item);
        }
    }

    private final class RowView extends FrameLayout {
        private final FrameLayout iconBox;
        private final ImageView iconView;
        private final TextView primaryText;
        private final TextView secondaryText;
        private final ImageView actionButton;

        RowView(Context context) {
            super(context);
            setBackground(Theme.getSelectorDrawable(false));
            setPadding(dp(16), dp(8), dp(8), dp(8));

            iconBox = new FrameLayout(context);
            addView(iconBox, LayoutHelper.createFrame(40, 40, Gravity.LEFT | Gravity.CENTER_VERTICAL));

            iconView = new ImageView(context);
            iconView.setScaleType(ImageView.ScaleType.CENTER);
            iconBox.addView(iconView, LayoutHelper.createFrame(24, 24, Gravity.CENTER));

            LinearLayout textColumn = new LinearLayout(context);
            textColumn.setOrientation(LinearLayout.VERTICAL);
            addView(textColumn, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 54, 0, 44, 0));

            primaryText = new TextView(context);
            primaryText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            primaryText.setTypeface(AndroidUtilities.bold());
            primaryText.setSingleLine(true);
            primaryText.setEllipsize(TextUtils.TruncateAt.END);
            textColumn.addView(primaryText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            secondaryText = new TextView(context);
            secondaryText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            secondaryText.setSingleLine(true);
            secondaryText.setEllipsize(TextUtils.TruncateAt.END);
            textColumn.addView(secondaryText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));

            actionButton = new ImageView(context);
            actionButton.setScaleType(ImageView.ScaleType.CENTER);
            actionButton.setBackground(Theme.createSelectorDrawable(color(Theme.key_listSelector), 1, dp(18)));
            addView(actionButton, LayoutHelper.createFrame(36, 36, Gravity.RIGHT | Gravity.CENTER_VERTICAL));
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(
                    MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(dp(56), MeasureSpec.EXACTLY)
            );
        }

        private void setBadge(int bgColor, int iconRes, int iconColor) {
            GradientDrawable badge = new GradientDrawable();
            badge.setCornerRadius(dp(12));
            badge.setColor(bgColor);
            iconBox.setBackground(badge);
            iconView.setImageResource(iconRes);
            iconView.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
        }

        void bindCreateAction() {
            int accent = color(Theme.key_windowBackgroundWhiteBlueText4);
            setBadge(ColorUtils.setAlphaComponent(accent, 0x1E), R.drawable.msg_add, accent);
            primaryText.setText(getString(R.string.WgPlaylistCreate));
            primaryText.setTextColor(accent);
            secondaryText.setVisibility(View.GONE);
            actionButton.setVisibility(View.GONE);
            actionButton.setOnClickListener(null);
        }

        void bindPlaylist(Playlist playlist) {
            int accent = color(Theme.key_featuredStickers_addButton);
            setBadge(ColorUtils.setAlphaComponent(accent, 0x1A), R.drawable.msg_list, accent);
            primaryText.setText(playlist.title());
            primaryText.setTextColor(color(Theme.key_dialogTextBlack));
            secondaryText.setText(LocaleController.formatPluralString("MusicFiles", playlist.tracks().size()));
            secondaryText.setTextColor(color(Theme.key_dialogTextGray3));
            secondaryText.setVisibility(View.VISIBLE);

            actionButton.setVisibility(View.VISIBLE);
            if (addingTrack != null) {
                actionButton.setImageResource(R.drawable.msg_add);
                actionButton.setColorFilter(new PorterDuffColorFilter(accent, PorterDuff.Mode.SRC_IN));
                actionButton.setClickable(false);
                actionButton.setOnClickListener(null);
            } else {
                actionButton.setImageResource(R.drawable.ic_ab_other);
                actionButton.setColorFilter(new PorterDuffColorFilter(color(Theme.key_dialogTextGray3), PorterDuff.Mode.SRC_IN));
                actionButton.setClickable(true);
                actionButton.setOnClickListener(v -> showPlaylistOptions(actionButton, playlist));
            }
        }

        void bindTrack(String playlistId, PlaylistRepository.Row row) {
            TrackRef track = row.track();
            boolean available = row.available();
            boolean active = available && isPlayingTrackKey(track.key());
            int accent = color(Theme.key_featuredStickers_addButton);
            int danger = color(Theme.key_text_RedRegular);
            int badgeBg = !available
                    ? ColorUtils.setAlphaComponent(danger, 0x1A)
                    : ColorUtils.setAlphaComponent(active ? accent : color(Theme.key_dialogTextGray3), active ? 0x24 : 0x14);
            int iconColor = !available ? danger : (active ? accent : color(Theme.key_dialogTextGray3));
            setBadge(badgeBg, active ? R.drawable.msg_round_play_m : R.drawable.files_music, iconColor);

            String title = TextUtils.isEmpty(track.title()) ? getString(R.string.AudioUnknownTitle) : track.title();
            primaryText.setText(title);
            primaryText.setTextColor(!available ? danger : (active ? accent : color(Theme.key_dialogTextBlack)));

            String subtitle;
            if (!available) {
                subtitle = getString(R.string.WgPlaylistUnavailable);
                secondaryText.setTextColor(danger);
            } else {
                subtitle = TextUtils.isEmpty(track.author()) ? getString(R.string.AudioUnknownArtist) : track.author();
                secondaryText.setTextColor(color(Theme.key_dialogTextGray3));
            }
            secondaryText.setText(subtitle);
            secondaryText.setVisibility(View.VISIBLE);

            actionButton.setVisibility(View.VISIBLE);
            actionButton.setImageResource(R.drawable.msg_delete);
            actionButton.setColorFilter(new PorterDuffColorFilter(color(Theme.key_dialogTextGray3), PorterDuff.Mode.SRC_IN));
            actionButton.setClickable(true);
            actionButton.setOnClickListener(v -> removeTrack(playlistId, track.key()));
        }
    }
}
