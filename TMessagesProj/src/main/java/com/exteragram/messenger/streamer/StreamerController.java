package com.exteragram.messenger.streamer;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;

/** Reads Streamer Mode settings for the screens that mask content (STR01-STR10). */
public final class StreamerController {

    private StreamerController() {
    }

    /** Off in the masked Telegram view, so the stock look shows no fake name or masks; the saved toggle is kept. */
    public static boolean isActive() {
        return ExteraConfig.getStreamerMode() && !com.exteragram.messenger.utils.StealthMode.isMasked();
    }

    public static boolean toggle() {
        boolean next = !ExteraConfig.getStreamerMode();
        ExteraConfig.setStreamerMode(next);
        return next;
    }

    /** Flips the master switch and asks the visible lists and headers to redraw with or without the masks. */
    public static boolean toggleAndRefresh() {
        boolean next = toggle();
        refreshUi();
        return next;
    }

    /** Redraws chat lists, drawer header and settings so masks appear or disappear at once. */
    public static void refreshUi() {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated()) {
                NotificationCenter center = NotificationCenter.getInstance(a);
                center.postNotificationName(NotificationCenter.dialogsNeedReload);
                center.postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
                center.postNotificationName(NotificationCenter.mainUserInfoChanged);
            }
        }
    }

    public static String fakeName() {
        return StreamerPolicy.fakeName(ExteraConfig.getStreamerFakeName());
    }

    /** STR02 for the account owner's own number: the old "hide my number" switch or Streamer Mode. */
    public static boolean hidesOwnPhone() {
        return ExteraConfig.getHidePhoneNumber() || hidesPhones();
    }

    public static boolean hidesPhones() {
        return StreamerPolicy.active(isActive(), ExteraConfig.getStreamerPhones());
    }

    public static boolean hidesUsernames() {
        return StreamerPolicy.active(isActive(), ExteraConfig.getStreamerUsernames());
    }

    public static boolean hidesAvatars() {
        return StreamerPolicy.active(isActive(), ExteraConfig.getStreamerAvatars());
    }

    public static boolean hidesPreviews() {
        return StreamerPolicy.active(isActive(), ExteraConfig.getStreamerPreviews());
    }

    public static boolean hidesNotificationPreviews() {
        return StreamerPolicy.active(isActive(), ExteraConfig.getStreamerNotifications());
    }

    public static boolean hidesIds() {
        return StreamerPolicy.active(isActive(), ExteraConfig.getStreamerIds());
    }

    public static boolean hidesOtherAccounts() {
        return StreamerPolicy.active(isActive(), ExteraConfig.getStreamerAccounts());
    }

    public static boolean guardsCalls() {
        return StreamerPolicy.needsConfirmation(isActive(), ExteraConfig.getStreamerGuardCalls());
    }

    public static boolean guardsDeletion() {
        return StreamerPolicy.needsConfirmation(isActive(), ExteraConfig.getStreamerGuardDelete());
    }

    /** Changes whenever the visible masking changes, so cached cells know they must rebuild. */
    public static int maskHash() {
        int h = 0;
        if (hidesAvatars()) h |= 1;
        if (hidesPreviews()) h |= 2;
        if (hidesUsernames()) h |= 4;
        if (hidesPhones()) h |= 8;
        return h;
    }
}
