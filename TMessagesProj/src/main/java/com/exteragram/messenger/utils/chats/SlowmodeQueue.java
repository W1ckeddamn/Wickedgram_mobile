package com.exteragram.messenger.utils.chats;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.BulletinFactory;

import java.util.ArrayDeque;
import java.util.HashMap;

/**
 * Keeps text typed during a group's slow mode and sends it when the delay ends, instead of
 * showing the "wait" hint. The queue is in memory only: leaving the chat or closing the app drops it.
 */
public final class SlowmodeQueue {
    private static final SlowmodeQueue[] INSTANCES = new SlowmodeQueue[UserConfig.MAX_ACCOUNT_COUNT];

    public static SlowmodeQueue get(int account) {
        synchronized (INSTANCES) {
            if (INSTANCES[account] == null) INSTANCES[account] = new SlowmodeQueue(account);
            return INSTANCES[account];
        }
    }

    private final int account;
    private final HashMap<Long, ArrayDeque<Runnable>> queues = new HashMap<>();
    private final HashMap<Long, Runnable> timers = new HashMap<>();

    private SlowmodeQueue(int account) {
        this.account = account;
    }

    public static boolean enabled() {
        return ExteraConfig.getSlowmodeQueue();
    }

    public int remainingSeconds(long dialogId) {
        TLRPC.ChatFull full = MessagesController.getInstance(account).getChatFull(-dialogId);
        if (full == null || full.slowmode_seconds <= 0) return 0;
        int now = ConnectionsManager.getInstance(account).getCurrentTime();
        return Math.max(0, full.slowmode_next_send_date - now);
    }

    /** Runs the send action now when the chat is free, otherwise queues it behind earlier messages. */
    public void submit(BaseFragment fragment, long dialogId, Runnable send) {
        int wait = remainingSeconds(dialogId);
        ArrayDeque<Runnable> queue = queues.get(dialogId);
        if (wait <= 0 && (queue == null || queue.isEmpty())) {
            send.run();
            return;
        }
        if (queue == null) {
            queue = new ArrayDeque<>();
            queues.put(dialogId, queue);
        }
        queue.add(send);
        try {
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.timer_3,
                    LocaleController.formatString(R.string.WgSlowmodeQueued, LocaleController.formatPluralString("Seconds", Math.max(1, wait)), queue.size())).show();
        } catch (Exception e) {
            FileLog.e(e);
        }
        schedule(dialogId);
    }

    public int size(long dialogId) {
        ArrayDeque<Runnable> queue = queues.get(dialogId);
        return queue == null ? 0 : queue.size();
    }

    public void clear(long dialogId) {
        Runnable timer = timers.remove(dialogId);
        if (timer != null) AndroidUtilities.cancelRunOnUIThread(timer);
        queues.remove(dialogId);
    }

    private void schedule(long dialogId) {
        if (timers.containsKey(dialogId)) return;
        ArrayDeque<Runnable> queue = queues.get(dialogId);
        if (queue == null || queue.isEmpty()) {
            queues.remove(dialogId);
            return;
        }
        long delay = Math.max(500L, remainingSeconds(dialogId) * 1000L + 500L);
        Runnable timer = () -> {
            timers.remove(dialogId);
            ArrayDeque<Runnable> current = queues.get(dialogId);
            Runnable next = current == null ? null : current.poll();
            if (next != null) {
                try {
                    next.run();
                } catch (Exception e) {
                    FileLog.e(e);
                }
            }
            schedule(dialogId);
        };
        timers.put(dialogId, timer);
        AndroidUtilities.runOnUIThread(timer, delay);
    }
}
