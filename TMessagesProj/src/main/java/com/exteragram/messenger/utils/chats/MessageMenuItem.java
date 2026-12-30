package com.exteragram.messenger.utils.chats;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.ai.AiController;
import com.exteragram.messenger.utils.StealthMode;

import org.telegram.messenger.R;
import org.telegram.ui.ChatActivity;

import java.util.ArrayList;
import java.util.List;

/**
 * UX28: message menu items the user can reorder, declared in the default order. Items tied to a special kind of
 * message (retry, polls, calls, gifts, ads) are not listed and keep their places.
 */
public enum MessageMenuItem {

    REPLY("reply", R.string.Reply, R.drawable.menu_reply, ChatActivity.OPTION_REPLY),
    QUOTE_TRANSCRIPTION("quote", R.string.WgQuoteTranscription, R.drawable.menu_quote_specific, ChatActivity.OPTION_QUOTE_TRANSCRIPTION),
    COPY("copy", R.string.Copy, R.drawable.msg_copy, ChatActivity.OPTION_COPY, ChatActivity.OPTION_COPY_PHONE_NUMBER),
    THREAD("thread", R.string.ViewThread, R.drawable.msg_viewreplies, ChatActivity.OPTION_VIEW_REPLIES_OR_THREAD, ChatActivity.OPTION_VIEW_IN_TOPIC),
    COPY_LINK("link", R.string.CopyLink, R.drawable.msg_link, ChatActivity.OPTION_COPY_LINK),
    SAVE_FILE("file", R.string.WgMenuSaveFile, R.drawable.msg_download, ChatActivity.OPTION_SAVE_TO_GALLERY, ChatActivity.OPTION_SAVE_TO_GALLERY2,
            ChatActivity.OPTION_SAVE_TO_DOWNLOADS_OR_MUSIC, ChatActivity.OPTION_ADD_TO_GIFS),
    COPY_PHOTO("photo", R.string.CopyPhoto, R.drawable.msg_copy_photo, ChatActivity.OPTION_COPY_PHOTO),
    SHARE("share", R.string.ShareFile, R.drawable.msg_shareout, ChatActivity.OPTION_SHARE),
    CLEAR("clear", R.string.Clear, R.drawable.msg_clear, ChatActivity.OPTION_CLEAR_FROM_CACHE),
    OPEN_IN("open_in", R.string.OpenInExternalApp, R.drawable.msg_openin, ChatActivity.OPTION_OPEN_IN_EXTERNAL_APP),
    FORWARD("forward", R.string.Forward, R.drawable.msg_forward, ChatActivity.OPTION_FORWARD),
    SAVE("save", R.string.Save, R.drawable.msg_saved, ChatActivity.OPTION_SAVE_MESSAGE),
    REPEAT("repeat", R.string.Repeat, R.drawable.msg_repeat, ChatActivity.OPTION_REPEAT),
    HISTORY("history", R.string.MessageHistory, R.drawable.msg_recent, ChatActivity.OPTION_HISTORY),
    PIN("pin", R.string.PinMessage, R.drawable.msg_pin, ChatActivity.OPTION_PIN, ChatActivity.OPTION_UNPIN),
    STATISTICS("stats", R.string.ViewStatistics, R.drawable.msg_stats, ChatActivity.OPTION_STATISTICS),
    TRANSLATE("translate", R.string.TranslateMessage, R.drawable.msg_translate, ChatActivity.OPTION_TRANSLATE),
    EDIT("edit", R.string.Edit, R.drawable.msg_edit, ChatActivity.OPTION_EDIT),
    REPORT("report", R.string.ReportChat, R.drawable.msg_report, ChatActivity.OPTION_REPORT_CHAT),
    DELETE("delete", R.string.Delete, R.drawable.msg_delete, ChatActivity.OPTION_DELETE),
    GENERATE("generate", R.string.Generate, R.drawable.ai_chat, ChatActivity.OPTION_GENERATE),
    DETAILS("details", R.string.Details, R.drawable.msg_info, ChatActivity.OPTION_DETAILS),
    COPY_MARKDOWN("markdown", R.string.WgCopyAsMarkdown, R.drawable.msg_copy, ChatActivity.OPTION_COPY_MARKDOWN),
    PRETTY_JSON("json", R.string.WgPrettyJson, R.drawable.msg_info, ChatActivity.OPTION_PRETTY_JSON),
    MARK_AS_READ("mark_read", R.string.WgGhostMarkAsRead, R.drawable.msg_markread, ChatActivity.OPTION_MARK_AS_READ),
    EDIT_HISTORY("edit_history", R.string.WgEditHistory, R.drawable.msg_edit, ChatActivity.OPTION_EDIT_HISTORY),
    DELETE_PERMANENTLY("delete_forever", R.string.WgDeletePermanently, R.drawable.msg_delete, ChatActivity.OPTION_DELETE_PERMANENTLY),
    SHADOWBAN("shadowban", R.string.WgShadowbanAdd, R.drawable.msg_block2, ChatActivity.OPTION_SHADOWBAN),
    QUICK_BAN("quick_ban", R.string.WgQuickBan, R.drawable.msg_block, ChatActivity.OPTION_QUICK_BAN),
    PLUGINS("plugins", R.string.Plugins, R.drawable.msg_plugins, ChatActivity.OPTION_PLUGINS_ITEMS);

    public final String id;
    public final int title;
    public final int icon;
    private final int[] options;

    MessageMenuItem(String id, int title, int icon, int... options) {
        this.id = id;
        this.title = title;
        this.icon = icon;
        this.options = options;
    }

    /** False for items switched off in the settings or missing in this mode of the app. */
    public boolean isShown() {
        return switch (this) {
            case COPY_PHOTO -> ExteraConfig.getShowCopyPhotoButton();
            case CLEAR -> ExteraConfig.getShowClearButton();
            case SAVE -> ExteraConfig.getShowSaveMessageButton();
            case REPEAT -> ExteraConfig.getShowRepeatMessageButton();
            case HISTORY -> ExteraConfig.getShowHistoryButton();
            case REPORT -> ExteraConfig.getShowReportButton();
            case GENERATE -> ExteraConfig.getShowGenerateButton() && AiController.canUseAI();
            case DETAILS -> ExteraConfig.getShowDetailsButton();
            case QUOTE_TRANSCRIPTION -> StealthMode.isUnlocked() && ExteraConfig.getShowQuoteTranscriptionButton();
            case COPY_MARKDOWN -> StealthMode.isUnlocked() && ExteraConfig.getShowCopyMarkdownButton();
            case PRETTY_JSON -> StealthMode.isUnlocked() && ExteraConfig.getShowPrettyJsonButton();
            case MARK_AS_READ -> StealthMode.isUnlocked() && ExteraConfig.getGhostMarkAsRead();
            case EDIT_HISTORY -> StealthMode.isUnlocked() && ExteraConfig.getShowEditHistoryButton();
            case QUICK_BAN -> StealthMode.isUnlocked() && ExteraConfig.getShowQuickBanButton();
            case DELETE_PERMANENTLY, SHADOWBAN -> StealthMode.isUnlocked();
            default -> true;
        };
    }

    private static List<String> defaults() {
        final ArrayList<String> out = new ArrayList<>();
        for (MessageMenuItem item : values()) {
            out.add(item.id);
        }
        return out;
    }

    public static List<MessageMenuItem> ordered() {
        final ArrayList<MessageMenuItem> out = new ArrayList<>();
        for (String id : MessageMenuOrder.parse(ExteraConfig.getMessageMenuOrder(), defaults())) {
            for (MessageMenuItem item : values()) {
                if (item.id.equals(id)) {
                    out.add(item);
                }
            }
        }
        return out;
    }

    public static boolean isCustom() {
        return !ExteraConfig.getMessageMenuOrder().isEmpty();
    }

    /** Takes the new order of the shown items; hidden ones keep their places. */
    public static void setOrder(List<MessageMenuItem> shown) {
        final ArrayList<String> ids = new ArrayList<>();
        for (MessageMenuItem item : MessageMenuOrder.move(ordered(), shown)) {
            ids.add(item.id);
        }
        ExteraConfig.setMessageMenuOrder(MessageMenuOrder.encode(ids, defaults()));
    }

    public static void resetOrder() {
        ExteraConfig.setMessageMenuOrder("");
    }

    /** Sorts the three parallel lists of a message menu; without a chosen order they are left untouched. */
    public static void arrange(ArrayList<Integer> options, ArrayList<CharSequence> items, ArrayList<Integer> icons) {
        if (!isCustom() || options.size() != items.size() || options.size() != icons.size()) {
            return;
        }
        final List<MessageMenuItem> order = ordered();
        final int[] ranks = new int[options.size()];
        for (int i = 0; i < ranks.length; i++) {
            ranks[i] = -1;
            for (int rank = 0; rank < order.size(); rank++) {
                if (order.get(rank).has(options.get(i))) {
                    ranks[i] = rank;
                }
            }
        }
        final int[] places = MessageMenuOrder.arrange(ranks);
        final ArrayList<Integer> oldOptions = new ArrayList<>(options);
        final ArrayList<CharSequence> oldItems = new ArrayList<>(items);
        final ArrayList<Integer> oldIcons = new ArrayList<>(icons);
        for (int i = 0; i < places.length; i++) {
            options.set(i, oldOptions.get(places[i]));
            items.set(i, oldItems.get(places[i]));
            icons.set(i, oldIcons.get(places[i]));
        }
    }

    private boolean has(int option) {
        for (int own : options) {
            if (own == option) {
                return true;
            }
        }
        return false;
    }

    /** Whether the row of main buttons can stand in for this option; other options may only share its icon. */
    public static boolean isRowOption(int option) {
        return REPLY.has(option) || DELETE.has(option) || COPY.has(option) || COPY_PHOTO.has(option)
                || EDIT.has(option) || COPY_LINK.has(option) || FORWARD.has(option);
    }
}
