package com.exteragram.messenger.utils.chats;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.utils.StealthMode;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.DeleteMessagesBottomSheet;

import java.util.ArrayList;
import java.util.List;

/**
 * Ban the author of a message and delete everything they wrote (MSG32). The standard admin sheet does the work:
 * it opens with both actions already marked and nothing happens until its button is pressed.
 */
public final class QuickBan {

    private QuickBan() {
    }

    public static boolean canUse(int account, TLRPC.Chat chat, MessageObject message) {
        if (!StealthMode.isUnlocked() || !ExteraConfig.getShowQuickBanButton() || !ChatObject.isMegagroup(chat) || ChatObject.isMonoForum(chat)
                || !ChatObject.canBlockUsers(chat) || !ChatObject.canUserDoAdminAction(chat, ChatObject.ACTION_DELETE_MESSAGES)) {
            return false;
        }
        if (message == null || message.getId() <= 0 || message.contentType != 0 || message.isSponsored() || message.isEphemeral()
                || message.isOut() || message.isForwardedChannelPost() || message.getDialogId() != -chat.id) {
            return false;
        }
        return author(account, chat, message) != null;
    }

    private static TLObject author(int account, TLRPC.Chat chat, MessageObject message) {
        final long id = message.getFromChatId();
        final MessagesController controller = MessagesController.getInstance(account);
        if (id == 0 || id == org.telegram.messenger.UserConfig.getInstance(account).getClientUserId() || id == -chat.id) {
            return null;
        }
        if (id > 0) {
            return controller.getUser(id);
        }
        final TLRPC.Chat sender = controller.getChat(-id);
        return ChatObject.hasAdminRights(sender) ? null : sender;
    }

    public static void show(BaseFragment fragment, TLRPC.Chat chat, MessageObject message, List<MessageObject> group,
                            long mergeDialogId, int topicId, int mode, Runnable onDelete) {
        final int account = fragment.getCurrentAccount();
        if (fragment.getParentActivity() == null || !canUse(account, chat, message)) return;
        final TLObject author = author(account, chat, message);
        final ArrayList<MessageObject> messages = new ArrayList<>();
        if (group != null && !group.isEmpty()) {
            messages.addAll(group);
        } else {
            messages.add(message);
        }
        final ArrayList<TLObject> participants = new ArrayList<>();
        participants.add(author);

        final AlertDialog spinner = new AlertDialog(fragment.getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER, fragment.getResourceProvider());
        final boolean[] cancelled = new boolean[1];
        final TLRPC.TL_channels_getParticipant req = new TLRPC.TL_channels_getParticipant();
        req.channel = MessagesController.getInputChannel(chat);
        req.participant = MessagesController.getInputPeer(author);
        final int requestId = ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (cancelled[0]) return;
            cancelled[0] = true;
            spinner.dismiss();
            if (fragment.getParentActivity() == null || fragment.isFinished) return;
            final TLRPC.ChannelParticipant[] loaded = new TLRPC.ChannelParticipant[1];
            if (response instanceof TLRPC.TL_channels_channelParticipant) {
                loaded[0] = ((TLRPC.TL_channels_channelParticipant) response).participant;
            }
            final DeleteMessagesBottomSheet sheet = new DeleteMessagesBottomSheet(fragment, chat, messages, participants, loaded,
                    mergeDialogId, topicId, mode, false, onDelete);
            sheet.preselectBanAndDeleteAll();
            sheet.show();
        }));
        spinner.setOnCancelListener(d -> {
            if (!cancelled[0]) {
                cancelled[0] = true;
                ConnectionsManager.getInstance(account).cancelRequest(requestId, true);
            }
        });
        spinner.showDelayed(400);
    }
}
