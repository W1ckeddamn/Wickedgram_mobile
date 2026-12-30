package com.exteragram.messenger.utils.chats;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.ghost.GhostController;
import com.exteragram.messenger.ghost.GhostOverrides;
import com.exteragram.messenger.preferences.components.ChipsRow;
import com.exteragram.messenger.security.ChatLocks;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.TranslateController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BottomSheetWithRecyclerListView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Everything that can differ in one chat (SET06): visibility, lock, sending and translation. */
@SuppressLint("ViewConstructor")
public final class ChatSettingsSheet extends BottomSheetWithRecyclerListView {

    private static final int ID_LOCK = 1;
    private static final int ID_RESET = 2;
    private static final int ID_FIRST_OPTION = 100;

    private static final int TRANSLATE_OFFER = 0;
    private static final int TRANSLATE_ALWAYS = 1;
    private static final int TRANSLATE_NEVER = 2;

    // Assigned from the super constructor, so there must be no initializer here.
    private UniversalAdapter adapter;

    private final long dialogId;
    private final List<Option> privacy = new ArrayList<>();
    private final List<Option> sending = new ArrayList<>();
    private final List<Option> translation = new ArrayList<>();
    private final boolean ready;

    public ChatSettingsSheet(BaseFragment fragment, long dialogId) {
        super(fragment, false, false, ActionBarType.SLIDING);
        this.dialogId = dialogId;
        topPadding = 0.2f;
        setShowHandle(true);
        setSlidingActionBar();
        setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        fixNavigationBar(getThemedColor(Theme.key_windowBackgroundGray));

        final TLRPC.Chat chat = dialogId < 0 ? MessagesController.getInstance(currentAccount).getChat(-dialogId) : null;
        final boolean channel = ChatObject.isChannelAndNotMegaGroup(chat);
        final boolean self = dialogId == UserConfig.getInstance(currentAccount).getClientUserId();

        if (!self) {
            privacy.add(ghost(R.drawable.msg_markread, R.string.WgChatRead, GhostOverrides.KIND_READ, ExteraConfig::getGhostRead));
            if (!channel) {
                privacy.add(ghost(R.drawable.msg_edit, R.string.WgChatTyping, GhostOverrides.KIND_TYPING, ExteraConfig::getGhostTyping));
            }
        }
        if (chat == null || ChatObject.canSendMessages(chat)) {
            sending.add(new Option(R.drawable.input_notify_off, R.string.WgChatSound,
                    () -> labels(getString(ExteraConfig.getSilentSendByDefault() ? R.string.WgChatSoundOff : R.string.WgChatSoundOn),
                            getString(R.string.WgChatSoundOff), getString(R.string.WgChatSoundOn)),
                    () -> ChatSendBehavior.getSilentOverride(currentAccount, dialogId),
                    mode -> ChatSendBehavior.setSilentOverride(currentAccount, dialogId, mode)));
            sending.add(new Option(R.drawable.msg_photos, R.string.WgChatPhotoSize,
                    () -> labels(pixels(AndroidUtilities.getPhotoSize()), pixels(1280), pixels(2560), pixels(3840)),
                    () -> ChatSendBehavior.getPhotoOverride(currentAccount, dialogId),
                    mode -> ChatSendBehavior.setPhotoOverride(currentAccount, dialogId, mode)));
            sending.add(new Option(R.drawable.msg_video, R.string.WgChatVideo,
                    () -> labels(getString(ExteraConfig.getSendVideoAsDocument() ? R.string.WgChatVideoFile : R.string.WgChatVideoCompressed),
                            getString(R.string.WgChatVideoFile), getString(R.string.WgChatVideoCompressed)),
                    () -> ChatSendBehavior.getVideoAsDocumentOverride(currentAccount, dialogId),
                    mode -> ChatSendBehavior.setVideoAsDocumentOverride(currentAccount, dialogId, mode)));
        }
        if (!self && !DialogObject.isEncryptedDialog(dialogId) && translator().isFeatureAvailable(dialogId)) {
            translation.add(new Option(R.drawable.msg_translate, R.string.WgChatTranslation,
                    () -> Arrays.asList(getString(R.string.WgChatTranslateOffer), getString(R.string.WgChatTranslateAlways), getString(R.string.WgChatTranslateNever)),
                    this::translationMode, this::setTranslationMode));
        }

        recyclerListView.setPadding(backgroundPaddingLeft, 0, backgroundPaddingLeft, dp(12));
        recyclerListView.setClipToPadding(false);
        recyclerListView.setSections();
        recyclerListView.setOnItemClickListener((view, position) -> {
            final UItem item = adapter.getItem(position - 1);
            if (item == null) return;
            if (item.id == ID_LOCK) {
                toggleLock();
            } else if (item.id == ID_RESET) {
                reset();
            }
        });
        ready = true;
        refresh();
        actionBar.setTitle(getTitle());
    }

    private TranslateController translator() {
        return MessagesController.getInstance(currentAccount).getTranslateController();
    }

    private static String pixels(int size) {
        return size + " px";
    }

    /** The first chip names the value the chat gets from the general settings. */
    private static List<CharSequence> labels(String general, String... own) {
        final List<CharSequence> labels = new ArrayList<>();
        labels.add(formatString(R.string.WgChatAsEverywhere, general));
        labels.addAll(Arrays.asList(own));
        return labels;
    }

    private Option ghost(int icon, int title, int kind, Supplier<Boolean> general) {
        return new Option(icon, title,
                () -> labels(getString(general.get() ? R.string.WgChatHidden : R.string.WgChatVisible),
                        getString(R.string.WgChatHidden), getString(R.string.WgChatVisible)),
                () -> GhostController.getOverride(currentAccount, dialogId, kind),
                mode -> GhostController.setOverride(currentAccount, dialogId, kind, mode));
    }

    private int translationMode() {
        if (translator().isTranslateDialogHidden(dialogId)) return TRANSLATE_NEVER;
        return translator().isTranslatingDialog(dialogId) ? TRANSLATE_ALWAYS : TRANSLATE_OFFER;
    }

    private void setTranslationMode(int mode) {
        final boolean hidden = translator().isTranslateDialogHidden(dialogId);
        if (mode == TRANSLATE_NEVER) {
            if (!hidden) {
                translator().toggleTranslatingDialog(dialogId, false);
                translator().setHideTranslateDialog(dialogId, true);
            }
            return;
        }
        if (hidden) {
            translator().setHideTranslateDialog(dialogId, false);
        }
        translator().toggleTranslatingDialog(dialogId, mode == TRANSLATE_ALWAYS);
    }

    private void toggleLock() {
        final boolean locked = ChatLocks.isExplicitlyLocked(currentAccount, dialogId);
        if (!locked && !ChatLocks.isDeviceSecure()) {
            BulletinFactory.of(getContainer(), resourcesProvider)
                    .createSimpleBulletin(R.raw.info, getString(R.string.WgLockUnavailable)).show();
            return;
        }
        ChatLocks.runProtected(locked, getString(R.string.WgLockUnlockTitle), null, () -> {
            ChatLocks.setChatLocked(currentAccount, dialogId, !locked);
            refresh();
        });
    }

    private boolean hasOverrides() {
        for (List<Option> options : Arrays.asList(privacy, sending)) {
            for (Option option : options) {
                if (option.value.getAsInt() != 0) return true;
            }
        }
        return false;
    }

    private void reset() {
        for (List<Option> options : Arrays.asList(privacy, sending)) {
            for (Option option : options) {
                option.setter.accept(0);
            }
        }
        refresh();
    }

    private void refresh() {
        for (List<Option> options : Arrays.asList(privacy, sending, translation)) {
            for (Option option : options) {
                option.chips.setChips(option.labels.get(), option.value.getAsInt());
            }
        }
        adapter.update(true);
    }

    @Override
    protected CharSequence getTitle() {
        return dialogId == 0 ? getString(R.string.WgChatSettings) : DialogObject.getName(currentAccount, dialogId);
    }

    @Override
    protected RecyclerListView.SelectionAdapter createAdapter(RecyclerListView listView) {
        adapter = new UniversalAdapter(listView, getContext(), currentAccount, getBaseFragment().getClassGuid(), false, this::fillItems, resourcesProvider);
        adapter.setApplyBackground(false);
        return adapter;
    }

    private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (!ready) {
            return;
        }
        items.add(UItem.asHeader(getString(R.string.WgChatSectionPrivacy)));
        int id = addOptions(items, privacy, ID_FIRST_OPTION);
        items.add(UItem.asCheck(ID_LOCK, getString(R.string.WgChatLock), R.drawable.msg_secret)
                .setChecked(ChatLocks.isExplicitlyLocked(currentAccount, dialogId)));
        items.add(UItem.asShadow(getString(R.string.WgChatLockInfo)));
        if (!sending.isEmpty()) {
            items.add(UItem.asHeader(getString(R.string.WgChatSectionSending)));
            id = addOptions(items, sending, id);
            items.add(UItem.asShadow(getString(R.string.WgChatPhotoSizeInfo)));
        }
        if (!translation.isEmpty()) {
            items.add(UItem.asHeader(getString(R.string.WgChatSectionTranslation)));
            addOptions(items, translation, id);
            items.add(UItem.asShadow(null));
        }
        if (hasOverrides()) {
            items.add(UItem.asButton(ID_RESET, R.drawable.msg_reset, getString(R.string.WgChatResetOwn)).red());
            items.add(UItem.asShadow(null));
        }
    }

    private static int addOptions(ArrayList<UItem> items, List<Option> options, int id) {
        for (Option option : options) {
            items.add(UItem.asCustom(id++, option.view));
        }
        return id;
    }

    /** Icon with a title and the choices under it, all visible at once. */
    private final class Option {
        final LinearLayout view;
        final ChipsRow chips;
        final Supplier<List<? extends CharSequence>> labels;
        final IntSupplier value;
        final IntConsumer setter;

        Option(int icon, int title, Supplier<List<? extends CharSequence>> labels, IntSupplier value, IntConsumer setter) {
            this.labels = labels;
            this.value = value;
            this.setter = setter;
            final Context context = getContext();
            view = new LinearLayout(context);
            view.setOrientation(LinearLayout.VERTICAL);
            view.setPadding(0, dp(10), 0, dp(6));

            final LinearLayout header = new LinearLayout(context);
            header.setGravity(Gravity.CENTER_VERTICAL);
            final ImageView image = new ImageView(context);
            image.setScaleType(ImageView.ScaleType.CENTER);
            image.setImageResource(icon);
            image.setColorFilter(new PorterDuffColorFilter(getThemedColor(Theme.key_windowBackgroundWhiteGrayIcon), PorterDuff.Mode.SRC_IN));
            header.addView(image, LayoutHelper.createLinear(24, 24, 19, 0, 19, 0));
            final TextView text = new TextView(context);
            text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            text.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            text.setText(getString(title));
            header.addView(text, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 19, 0));
            view.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            chips = new ChipsRow(context, resourcesProvider, index -> {
                setter.accept(index);
                refresh();
            });
            view.addView(chips, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));
        }
    }
}
