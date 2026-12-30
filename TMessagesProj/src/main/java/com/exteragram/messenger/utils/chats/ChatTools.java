package com.exteragram.messenger.utils.chats;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.utils.StealthMode;

import org.telegram.messenger.MessageObject;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ChatActivity;

import java.util.ArrayList;
import java.util.List;

/** Local search never enters Telegram's server-side search field. */
public final class ChatTools {
    private final ChatActivity chat;
    private final int account;
    private final long owner;
    private final long dialog;
    private BottomSheet active;

    public ChatTools(ChatActivity chat) {
        this.chat = chat;
        account = chat.getCurrentAccount();
        owner = UserConfig.getInstance(account).getClientUserId();
        dialog = chat.getDialogId();
    }

    boolean live() {
        return !chat.isFinished && chat.getParentActivity() != null && !chat.isPaused() && ExteraConfig.getChatRegexSearch()
                && StealthMode.isUnlocked() && dialog == chat.getDialogId() && account == chat.getCurrentAccount()
                && UserConfig.selectedAccount == account && owner != 0 && UserConfig.getInstance(account).getClientUserId() == owner;
    }

    public void close() {
        if (active != null) active.dismiss();
        active = null;
    }

    public void search() {
        if (!live()) return;
        BottomSheet sheet = new RegexSearchSheet(chat.getContext(), chat.getResourceProvider(), this);
        active = sheet;
        if (chat.showDialog(sheet, ignored -> {
            if (active == sheet) active = null;
        }) == null) active = null;
    }

    record Row(int id, long peer, long sender, int date, String text) {}

    List<Row> loadedMessages() {
        List<Row> rows = new ArrayList<>();
        for (MessageObject m : chat.messages) {
            if (m == null || m.currentAccount != account || m.messageOwner == null || m.deleted || m.isSponsored()
                    || m.getId() == 0 || m.messageOwner.message == null || m.messageOwner.message.isEmpty()) continue;
            if (m.getDialogId() == dialog || m.getDialogId() == chat.getMergeDialogId()) {
                rows.add(new Row(m.getId(), m.getDialogId(), m.getSenderId(), m.messageOwner.date, m.messageOwner.message));
            }
        }
        return rows;
    }

    void open(Row row) {
        if (!live()) return;
        close();
        for (MessageObject message : chat.messages) {
            if (message != null && !message.deleted && message.getId() == row.id && message.getDialogId() == row.peer) {
                chat.scrollToMessageId(row.id, 0, true, row.peer == dialog ? 0 : 1, true, 0);
                break;
            }
        }
    }
}
