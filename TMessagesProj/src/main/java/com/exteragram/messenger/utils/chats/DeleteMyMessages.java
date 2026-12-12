package com.exteragram.messenger.utils.chats;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;

import java.util.ArrayList;

/**
 * Deletes the messages you sent in one chat, 100 at a time, found with messages.search from "self".
 * It deletes for everyone where Telegram allows it, so it always asks first and can be stopped.
 */
public final class DeleteMyMessages {
    private static boolean running;
    private static int deleted;
    private static AlertDialog progress;

    private DeleteMyMessages() {}

    public static void show(BaseFragment fragment, long dialogId) {
        if (fragment == null || fragment.getParentActivity() == null || dialogId == 0 || DialogObject.isEncryptedDialog(dialogId)) return;
        if (running) {
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.WgDeleteMineBusy)).show();
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.WgDeleteMine));
        builder.setMessage(LocaleController.getString(R.string.WgDeleteMineAsk));
        builder.setPositiveButton(LocaleController.getString(R.string.Delete), (d, w) -> start(fragment, dialogId));
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        AlertDialog dialog = builder.create();
        fragment.showDialog(dialog);
        makeRed(dialog);
    }

    private static void makeRed(AlertDialog dialog) {
        android.view.View button = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (button instanceof android.widget.TextView) {
            ((android.widget.TextView) button).setTextColor(org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_text_RedBold));
        }
    }

    private static void start(BaseFragment fragment, long dialogId) {
        if (fragment.getParentActivity() == null) return;
        running = true;
        deleted = 0;
        AlertDialog.Builder builder = new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider());
        builder.setTitle(LocaleController.getString(R.string.WgDeleteMine));
        builder.setMessage(progressText());
        builder.setNegativeButton(LocaleController.getString(R.string.Stop), (d, w) -> finish(fragment, false));
        progress = builder.create();
        progress.setCanceledOnTouchOutside(false);
        progress.setOnCancelListener(d -> finish(fragment, false));
        fragment.showDialog(progress);
        request(fragment, dialogId, 0);
    }

    private static void request(BaseFragment fragment, long dialogId, int offsetId) {
        if (!running) return;
        int account = fragment.getCurrentAccount();
        TLRPC.TL_messages_search req = new TLRPC.TL_messages_search();
        req.peer = MessagesController.getInstance(account).getInputPeer(dialogId);
        if (req.peer == null) {
            finish(fragment, true);
            return;
        }
        req.flags |= 1;
        req.from_id = new TLRPC.TL_inputPeerSelf();
        req.filter = new TLRPC.TL_inputMessagesFilterEmpty();
        req.q = "";
        req.offset_id = offsetId;
        req.limit = 100;
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (!running) return;
            if (!(response instanceof TLRPC.messages_Messages)) {
                finish(fragment, true);
                return;
            }
            ArrayList<Integer> ids = new ArrayList<>();
            int minId = Integer.MAX_VALUE;
            ArrayList<TLRPC.Message> messages = ((TLRPC.messages_Messages) response).messages;
            if (messages != null) {
                for (TLRPC.Message message : messages) {
                    if (message != null && message.id > 0) {
                        ids.add(message.id);
                        minId = Math.min(minId, message.id);
                    }
                }
            }
            // An empty page or one that does not move back means there is nothing left to delete.
            if (ids.isEmpty() || offsetId != 0 && minId >= offsetId) {
                finish(fragment, false);
                return;
            }
            deleted += ids.size();
            MessagesController.getInstance(account).deleteMessages(ids, null, null, dialogId, 0, true, 0);
            if (progress != null) progress.setMessage(progressText());
            request(fragment, dialogId, minId);
        }));
    }

    private static CharSequence progressText() {
        return LocaleController.formatString(R.string.WgDeleteMineProgress, deleted);
    }

    private static void finish(BaseFragment fragment, boolean failed) {
        running = false;
        if (progress != null) {
            try {
                progress.dismiss();
            } catch (Throwable ignore) {
            }
            progress = null;
        }
        if (fragment == null || fragment.getParentActivity() == null) return;
        BulletinFactory factory = BulletinFactory.of(fragment);
        if (failed) {
            factory.createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.WgDeleteMineFailed)).show();
        } else if (deleted > 0) {
            factory.createSimpleBulletin(R.raw.ic_delete, LocaleController.formatString(R.string.WgDeleteMineDone, deleted)).show();
        } else {
            factory.createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.WgDeleteMineEmpty)).show();
        }
    }
}
