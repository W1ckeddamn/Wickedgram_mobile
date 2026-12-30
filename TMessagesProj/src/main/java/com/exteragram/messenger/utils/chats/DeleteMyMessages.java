package com.exteragram.messenger.utils.chats;

import com.exteragram.messenger.utils.StealthMode;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.UsersSelectActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Deletes the messages you sent in the chosen chats, 100 at a time, found with messages.search from "self".
 * It deletes for everyone where Telegram allows it, so the sheet always asks first, and the work can be stopped.
 * All methods run on the UI thread; the work goes on when the sheet is closed.
 */
public final class DeleteMyMessages {

    private static final int PAGE = 100;

    enum State {WAITING, RUNNING, DONE, FAILED}

    static final class Target {
        final long dialogId;
        /** -1 until the server has counted the messages. */
        int total = -1;
        int deleted;
        State state = State.WAITING;

        Target(long dialogId) {
            this.dialogId = dialogId;
        }
    }

    private static DeleteMyMessages active;

    final int account;
    final List<Target> targets = new ArrayList<>();
    private final long owner;
    private Runnable listener;
    private boolean started;
    private boolean stopped;
    private boolean finished;
    private int requestId;
    private Runnable retry;

    private DeleteMyMessages(int account, List<Long> dialogs) {
        this.account = account;
        owner = UserConfig.getInstance(account).getClientUserId();
        for (long dialogId : dialogs) {
            if (dialogId != 0 && dialogId != owner && !DialogObject.isEncryptedDialog(dialogId)) {
                targets.add(new Target(dialogId));
            }
        }
    }

    /** Opens the running deletion, or offers to delete own messages of this chat. */
    public static void show(BaseFragment fragment, long dialogId) {
        show(fragment, Collections.singletonList(dialogId));
    }

    private static void show(BaseFragment fragment, List<Long> dialogs) {
        if (fragment == null || fragment.getParentActivity() == null) return;
        DeleteMyMessages job = active;
        if (job == null) {
            job = new DeleteMyMessages(fragment.getCurrentAccount(), dialogs);
            if (job.targets.isEmpty()) return;
        }
        new DeleteMineSheet(fragment, job).show();
    }

    /** Chat selection; {@code selected} is marked in advance. */
    public static void pick(BaseFragment fragment, List<Long> selected) {
        if (fragment == null || fragment.getParentActivity() == null) return;
        if (active != null) {
            show(fragment, Collections.emptyList());
            return;
        }
        UsersSelectActivity picker = new UsersSelectActivity(true, new ArrayList<>(selected), 0)
                .asChatPicker(LocaleController.getString(R.string.WgDeleteMinePick));
        picker.setDelegate((ids, flags) -> AndroidUtilities.runOnUIThread(() -> show(fragment, ids), 350));
        fragment.presentFragment(picker);
    }

    void setListener(Runnable listener) {
        this.listener = listener;
    }

    boolean isStarted() {
        return started;
    }

    boolean isFinished() {
        return finished;
    }

    boolean isStopped() {
        return stopped;
    }

    boolean isCounted() {
        for (Target target : targets) {
            if (target.total < 0 && target.state != State.FAILED) return false;
        }
        return true;
    }

    boolean hasFailed() {
        for (Target target : targets) {
            if (target.state == State.FAILED) return true;
        }
        return false;
    }

    int total() {
        int sum = 0;
        for (Target target : targets) {
            sum += Math.max(target.total, target.deleted);
        }
        return sum;
    }

    int deleted() {
        int sum = 0;
        for (Target target : targets) {
            sum += target.deleted;
        }
        return sum;
    }

    /** Counts messages chat by chat, so a long selection does not hit the request limit. */
    void count() {
        count(0);
    }

    private void count(int index) {
        if (started || stopped || index >= targets.size()) return;
        final Target target = targets.get(index);
        search(target, 0, 1, result -> {
            if (started) return;
            if (result == null) {
                target.state = State.FAILED;
            } else {
                target.total = result instanceof TLRPC.TL_messages_messages ? result.messages.size() : result.count;
            }
            changed();
            count(index + 1);
        });
    }

    void start() {
        if (started || active != null) return;
        started = true;
        active = this;
        cancelRequest();
        next();
    }

    void stop() {
        if (stopped || finished) return;
        stopped = true;
        cancelRequest();
        if (started) {
            finish();
        }
    }

    private void next() {
        if (stopped || finished) return;
        for (Target target : targets) {
            if (target.state == State.WAITING) {
                if (target.total == 0) {
                    target.state = State.DONE;
                    continue;
                }
                target.state = State.RUNNING;
                changed();
                deletePage(target, 0);
                return;
            }
        }
        finish();
    }

    private void deletePage(Target target, int offsetId) {
        search(target, offsetId, PAGE, result -> {
            if (result == null) {
                target.state = State.FAILED;
                next();
                return;
            }
            final ArrayList<Integer> ids = new ArrayList<>();
            int oldest = Integer.MAX_VALUE;
            for (TLRPC.Message message : result.messages) {
                if (message == null || message.id <= 0) continue;
                oldest = Math.min(oldest, message.id);
                if (BulkDeletePolicy.isOwn(message.out, MessageObject.getPeerId(message.from_id), owner)) {
                    ids.add(message.id);
                }
            }
            if (oldest == Integer.MAX_VALUE || !BulkDeletePolicy.hasNextPage(result.messages.size(), oldest, offsetId)) {
                target.state = State.DONE;
                next();
                return;
            }
            if (!ids.isEmpty()) {
                target.deleted += ids.size();
                MessagesController.getInstance(account).deleteMessages(ids, null, null, target.dialogId, 0, true, 0);
            }
            changed();
            deletePage(target, oldest);
        });
    }

    /** {@code null} in the callback means the chat cannot be searched. A short flood wait is repeated here. */
    private void search(Target target, int offsetId, int limit, Utilities.Callback<TLRPC.messages_Messages> callback) {
        if (stopped || finished) return;
        if (owner == 0 || UserConfig.getInstance(account).getClientUserId() != owner) {
            stop();
            return;
        }
        final TLRPC.TL_messages_search req = new TLRPC.TL_messages_search();
        req.peer = MessagesController.getInstance(account).getInputPeer(target.dialogId);
        if (req.peer == null || req.peer instanceof TLRPC.TL_inputPeerEmpty) {
            callback.run(null);
            return;
        }
        req.flags |= 1;
        req.from_id = new TLRPC.TL_inputPeerSelf();
        req.filter = new TLRPC.TL_inputMessagesFilterEmpty();
        req.q = "";
        req.offset_id = offsetId;
        req.limit = limit;
        final boolean deleting = started;
        requestId = ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (stopped || finished || deleting != started) return;
            requestId = 0;
            if (response instanceof TLRPC.messages_Messages) {
                callback.run((TLRPC.messages_Messages) response);
                return;
            }
            final int wait = BulkDeletePolicy.retryAfterSeconds(error == null ? null : error.text);
            if (wait == 0) {
                callback.run(null);
                return;
            }
            retry = () -> {
                retry = null;
                if (deleting == started) {
                    search(target, offsetId, limit, callback);
                }
            };
            AndroidUtilities.runOnUIThread(retry, wait * 1000L);
        }));
    }

    private void cancelRequest() {
        if (requestId != 0) {
            ConnectionsManager.getInstance(account).cancelRequest(requestId, true);
            requestId = 0;
        }
        if (retry != null) {
            AndroidUtilities.cancelRunOnUIThread(retry);
            retry = null;
        }
    }

    private void changed() {
        if (listener != null) {
            listener.run();
        }
    }

    private void finish() {
        if (finished) return;
        finished = true;
        if (active == this) {
            active = null;
        }
        if (listener != null) {
            listener.run();
            return;
        }
        final BaseFragment fragment = LaunchActivity.getSafeLastFragment();
        if (fragment == null || !StealthMode.isUnlocked()) return;
        final BulletinFactory factory = BulletinFactory.of(fragment);
        if (hasFailed()) {
            factory.createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.WgDeleteMineFailed)).show();
        } else {
            factory.createSimpleBulletin(R.raw.ic_delete, LocaleController.formatString(R.string.WgDeleteMineDone, deleted())).show();
        }
    }
}
