package com.exteragram.messenger.security;

import android.app.KeyguardManager;
import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.os.Build;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;

import com.exteragram.messenger.ExteraConfig;
import com.exteragram.messenger.vault.ChatLockPolicy;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RLottieImageView;
import org.telegram.ui.LaunchActivity;

import java.util.Set;

/**
 * Chat locks (PRIV22/PRIV23): the device credential or biometrics guard chosen chats, Saved Messages,
 * secret chats, the archive and chat deletion. One unlock opens a grace window.
 * Rules live in {@link ChatLockPolicy}; the PIN of the Stealth disguise is a separate mechanism.
 */
public final class ChatLocks {

    /** The credential screen resumes the host activity right after success; do not re-lock inside that moment. */
    private static final long SETTLE_MS = 2500L;

    private static long lastUnlockElapsed;

    /** Screen the user unlocked last: its profile and media open from it without a second request. */
    private static java.lang.ref.WeakReference<BaseFragment> unlockedScreen;
    private static long unlockedDialogId;

    private static boolean contentShown;
    private static int session;

    /** Parsed locked set of one owner; chat lists and notifications read it from different threads. */
    private record LockedSet(String raw, long owner, Set<Long> ids) {
    }

    private static volatile LockedSet cachedLocked;

    private ChatLocks() {
    }

    public static boolean isDeviceSecure() {
        try {
            KeyguardManager km = (KeyguardManager) ApplicationLoader.applicationContext.getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null && km.isDeviceSecure()) {
                return true;
            }
        } catch (Throwable ignore) {
        }
        try {
            return BiometricManager.from(ApplicationLoader.applicationContext)
                    .canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS;
        } catch (Throwable ignore) {
            return false;
        }
    }

    public static boolean shouldAsk() {
        if (com.exteragram.messenger.utils.StealthMode.isMasked() && !ExteraConfig.getLockMasked()) {
            return false;
        }
        return ChatLockPolicy.shouldAsk(isDeviceSecure(), ExteraConfig.getLockGraceSeconds(),
                lastUnlockElapsed, SystemClock.elapsedRealtime());
    }

    /** Called when the app goes to the background: the next protected action asks again. */
    public static void resetGrace() {
        lastUnlockElapsed = 0L;
        unlockedScreen = null;
        contentShown = false;
        session++;
    }

    /** Changes each time the app goes to the background; an unlock remembered with an older value is over. */
    public static int session() {
        return session;
    }

    /** Called when something guarded is on screen: the system must not keep a picture of it in the recent apps. */
    public static void onContentShown() {
        contentShown = true;
        updateRecentsPicture(LaunchActivity.instance);
    }

    public static void updateRecentsPicture(LaunchActivity activity) {
        if (activity != null && Build.VERSION.SDK_INT >= 33) {
            activity.setRecentsScreenshotEnabled(!contentShown);
        }
    }

    private static long ownerId(int account) {
        return UserConfig.getInstance(account).getClientUserId();
    }

    public static Set<Long> lockedChats(int account) {
        return ChatLockPolicy.parse(ExteraConfig.getLockedChats(), ownerId(account));
    }

    private static Set<Long> cachedLockedChats(int account) {
        final String raw = ExteraConfig.getLockedChats();
        final long owner = ownerId(account);
        LockedSet cached = cachedLocked;
        if (cached == null || cached.owner() != owner || !cached.raw().equals(raw)) {
            cached = new LockedSet(raw, owner, ChatLockPolicy.parse(raw, owner));
            cachedLocked = cached;
        }
        return cached.ids();
    }

    /**
     * True when text and media of this chat must not appear outside it: chat list, search, notifications, widgets.
     * An unlock opens the chat only, so previews stay hidden during the grace window too.
     */
    public static boolean hidesContent(int account, long dialogId) {
        if (com.exteragram.messenger.utils.StealthMode.isMasked() && !ExteraConfig.getLockMasked()) {
            return false;
        }
        return isChatLocked(account, dialogId);
    }

    public static boolean hasAnyLock() {
        return ChatLockPolicy.hasAnyLock(ExteraConfig.getLockedChats(), ExteraConfig.getLockArchive(),
                ExteraConfig.getLockSecret(), ExteraConfig.getLockSaved(), ExteraConfig.getLockDelete());
    }

    /** Redraws chat lists and widgets after a lock changed. */
    public static void refreshPreviews() {
        com.exteragram.messenger.streamer.StreamerController.refreshUi();
        try {
            Context context = ApplicationLoader.applicationContext;
            android.appwidget.AppWidgetManager manager = android.appwidget.AppWidgetManager.getInstance(context);
            int[] ids = manager.getAppWidgetIds(new android.content.ComponentName(context, org.telegram.messenger.ChatsWidgetProvider.class));
            if (ids != null && ids.length > 0) {
                manager.notifyAppWidgetViewDataChanged(ids, R.id.list_view);
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    public static boolean isChatLocked(int account, long dialogId) {
        return ChatLockPolicy.isLocked(cachedLockedChats(account), ExteraConfig.getLockSecret(), ExteraConfig.getLockSaved(),
                dialogId, DialogObject.isEncryptedDialog(dialogId), ownerId(account));
    }

    public static boolean isExplicitlyLocked(int account, long dialogId) {
        return lockedChats(account).contains(dialogId);
    }

    public static void setChatLocked(int account, long dialogId, boolean locked) {
        Set<Long> set = lockedChats(account);
        if (locked) {
            set.add(dialogId);
        } else {
            set.remove(dialogId);
        }
        ExteraConfig.setLockedChats(ChatLockPolicy.serialize(ExteraConfig.getLockedChats(), ownerId(account), set));
        refreshPreviews();
    }

    /** Shows the system prompt; {@code onSuccess} runs only after a successful unlock. */
    public static void authenticate(CharSequence title, CharSequence subtitle, Runnable onSuccess) {
        final LaunchActivity activity = LaunchActivity.instance;
        if (activity == null) {
            return;
        }
        BiometricPrompt.PromptInfo.Builder builder = new BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle);
        if (Build.VERSION.SDK_INT >= 30) {
            builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK
                    | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
        } else {
            builder.setDeviceCredentialAllowed(true);
        }
        try {
            new BiometricPrompt(activity, ContextCompat.getMainExecutor(activity),
                    new BiometricPrompt.AuthenticationCallback() {
                        @Override
                        public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                            lastUnlockElapsed = SystemClock.elapsedRealtime();
                            onSuccess.run();
                        }
                    }).authenticate(builder.build());
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    /** Runs {@code action} now when nothing is guarded, otherwise after authentication. */
    public static void runProtected(boolean guarded, CharSequence title, CharSequence subtitle, Runnable action) {
        if (!guarded || !shouldAsk()) {
            action.run();
            return;
        }
        authenticate(title, subtitle, action);
    }

    private static boolean justUnlocked() {
        return lastUnlockElapsed > 0L && SystemClock.elapsedRealtime() - lastUnlockElapsed < SETTLE_MS;
    }

    /** True while the screen where this chat was unlocked is still open, here or under this one. */
    private static boolean isOpenedFromUnlocked(BaseFragment fragment, long dialogId) {
        final BaseFragment screen = unlockedScreen == null ? null : unlockedScreen.get();
        return screen != null && unlockedDialogId == dialogId && screen.getCurrentAccount() == fragment.getCurrentAccount()
                && screen.getParentLayout() != null && screen.getParentLayout().getFragmentStack().contains(screen);
    }

    private static void rememberUnlocked(BaseFragment fragment, long dialogId) {
        unlockedScreen = new java.lang.ref.WeakReference<>(fragment);
        unlockedDialogId = dialogId;
        onContentShown();
    }

    /** Guards every screen with the content of one chat: the chat itself, its profile and its media. */
    public static void guardChat(BaseFragment fragment, long dialogId) {
        if (fragment == null || !isChatLocked(fragment.getCurrentAccount(), dialogId) || isOpenedFromUnlocked(fragment, dialogId)) {
            return;
        }
        if (justUnlocked()) {
            rememberUnlocked(fragment, dialogId);
            return;
        }
        if (!shouldAsk()) {
            if (hidesContent(fragment.getCurrentAccount(), dialogId)) {
                onContentShown();
            }
            return;
        }
        showOverlay(fragment, LocaleController.getString(R.string.WgLockChatLocked), () -> rememberUnlocked(fragment, dialogId));
    }

    public static void guardArchive(BaseFragment fragment) {
        if (fragment == null || justUnlocked() || !ExteraConfig.getLockArchive() || !shouldAsk()) {
            return;
        }
        showOverlay(fragment, LocaleController.getString(R.string.WgLockArchiveLocked), ChatLocks::onContentShown);
    }

    private static void showOverlay(BaseFragment fragment, CharSequence text, Runnable onUnlock) {
        if (fragment.getParentActivity() == null || !(fragment.getFragmentView() instanceof ViewGroup)) {
            return;
        }
        ViewGroup parent = (ViewGroup) fragment.getFragmentView();
        for (int i = 0; i < parent.getChildCount(); i++) {
            if (parent.getChildAt(i) instanceof LockOverlay) {
                return;
            }
        }
        final int previousActionBarVisibility = fragment.getActionBar() != null ? fragment.getActionBar().getVisibility() : View.VISIBLE;
        if (fragment.getActionBar() != null) {
            fragment.getActionBar().setVisibility(View.INVISIBLE);
        }
        LockOverlay overlay = new LockOverlay(fragment.getParentActivity(), fragment, text, previousActionBarVisibility, onUnlock);
        parent.addView(overlay, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        overlay.requestUnlock();
    }

    private static final class LockOverlay extends FrameLayout {

        private final BaseFragment fragment;
        private final int actionBarVisibility;
        private final Runnable onUnlock;
        private final ImageView back;
        /** What lies under the overlay, with the accessibility mode to give back: screen readers must not read it. */
        private final java.util.LinkedHashMap<View, Integer> covered = new java.util.LinkedHashMap<>();

        LockOverlay(Context context, BaseFragment fragment, CharSequence text, int actionBarVisibility, Runnable onUnlock) {
            super(context);
            this.fragment = fragment;
            this.actionBarVisibility = actionBarVisibility;
            this.onUnlock = onUnlock;
            // The profile raises some of its views above later children.
            setTranslationZ(AndroidUtilities.dp(64));
            setOutlineProvider(null);
            setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite, fragment.getResourceProvider()));
            setClickable(true);
            setFocusable(true);

            back = new ImageView(context);
            back.setContentDescription(LocaleController.getString(R.string.AccDescrGoBack));
            back.setScaleType(ImageView.ScaleType.CENTER);
            back.setImageResource(R.drawable.ic_ab_back);
            back.setColorFilter(new PorterDuffColorFilter(
                    Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, fragment.getResourceProvider()), PorterDuff.Mode.SRC_IN));
            back.setOnClickListener(v -> fragment.finishFragment());
            addView(back, LayoutHelper.createFrame(54, 54, Gravity.TOP | Gravity.LEFT, 3, 3, 0, 0));

            LinearLayout box = new LinearLayout(context);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER_HORIZONTAL);

            RLottieImageView icon = new RLottieImageView(context);
            icon.setAutoRepeat(false);
            icon.setAnimation(R.raw.passcode_lock_close, 112, 112);
            icon.setColorFilter(new PorterDuffColorFilter(
                    Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon, fragment.getResourceProvider()), PorterDuff.Mode.SRC_IN));
            icon.playAnimation();
            box.addView(icon, LayoutHelper.createLinear(112, 112, Gravity.CENTER_HORIZONTAL));

            TextView title = new TextView(context);
            title.setTextSize(16);
            title.setTypeface(AndroidUtilities.bold());
            title.setGravity(Gravity.CENTER);
            title.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, fragment.getResourceProvider()));
            title.setText(text);
            box.addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                    Gravity.CENTER_HORIZONTAL, 24, 10, 24, 0));

            TextView button = new TextView(context);
            button.setTextSize(15);
            button.setTypeface(AndroidUtilities.bold());
            button.setGravity(Gravity.CENTER);
            button.setText(LocaleController.getString(R.string.WgLockUnlock));
            button.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText, fragment.getResourceProvider()));
            button.setBackground(Theme.createSimpleSelectorRoundRectDrawable(AndroidUtilities.dp(8),
                    Theme.getColor(Theme.key_featuredStickers_addButton, fragment.getResourceProvider()),
                    Theme.getColor(Theme.key_featuredStickers_addButtonPressed, fragment.getResourceProvider())));
            button.setPadding(AndroidUtilities.dp(24), 0, AndroidUtilities.dp(24), 0);
            button.setOnClickListener(v -> requestUnlock());
            box.addView(button, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 44, Gravity.CENTER_HORIZONTAL, 24, 16, 24, 0));

            addView(box, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            final ViewGroup parent = (ViewGroup) getParent();
            for (int i = 0; i < parent.getChildCount(); i++) {
                final View child = parent.getChildAt(i);
                if (child != this && !covered.containsKey(child)) {
                    covered.put(child, child.getImportantForAccessibility());
                    child.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                }
            }
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            // Most screens start behind the status bar, some below it.
            final int[] location = new int[2];
            getLocationInWindow(location);
            back.setTranslationY(Math.max(0, AndroidUtilities.statusBarHeight - location[1]));
        }

        void requestUnlock() {
            authenticate(LocaleController.getString(R.string.WgLockUnlockTitle), null, this::dismiss);
        }

        private void dismiss() {
            if (onUnlock != null) {
                onUnlock.run();
            }
            for (java.util.Map.Entry<View, Integer> entry : covered.entrySet()) {
                entry.getKey().setImportantForAccessibility(entry.getValue());
            }
            covered.clear();
            if (getParent() instanceof ViewGroup) {
                ((ViewGroup) getParent()).removeView(this);
            }
            if (fragment.getActionBar() != null) {
                fragment.getActionBar().setVisibility(actionBarVisibility);
            }
        }
    }
}
