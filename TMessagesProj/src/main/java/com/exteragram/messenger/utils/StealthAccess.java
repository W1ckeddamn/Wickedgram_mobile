package com.exteragram.messenger.utils;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.view.inputmethod.EditorInfo;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.exteragram.messenger.vault.StealthAccessPolicy;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.LayoutHelper;

import static org.telegram.messenger.AndroidUtilities.dp;

/**
 * Stealth unlock PIN storage and prompts. Kept outside ExteraConfig on purpose: it must not follow
 * backup/restore, settings reset or the masked-value mechanism.
 */
public final class StealthAccess {

    private static final String PREFS = "wg_stealth_access";
    private static final String KEY_SALT = "salt";
    private static final String KEY_HASH = "hash";
    private static final String KEY_FAILURES = "failures";
    private static final String KEY_AUTO_LOCK = "auto_lock";

    /** Wall clock is unreliable for a lockout; elapsed realtime resets on reboot, so reboot clears a lockout start. */
    private static long lockedAtElapsed;

    private StealthAccess() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean hasPin() {
        SharedPreferences p = prefs();
        return p.getString(KEY_SALT, null) != null && p.getString(KEY_HASH, null) != null;
    }

    /** Default on: minimizing the app returns to the plain Telegram look. */
    public static boolean isAutoLockEnabled() {
        return prefs().getBoolean(KEY_AUTO_LOCK, true);
    }

    public static void setAutoLockEnabled(boolean enabled) {
        prefs().edit().putBoolean(KEY_AUTO_LOCK, enabled).apply();
    }

    private static void storePin(String pin) {
        byte[] salt = StealthAccessPolicy.newSalt();
        prefs().edit()
                .putString(KEY_SALT, StealthAccessPolicy.toHex(salt))
                .putString(KEY_HASH, StealthAccessPolicy.toHex(StealthAccessPolicy.hash(pin, salt)))
                .putInt(KEY_FAILURES, 0)
                .apply();
    }

    private static boolean checkPin(String pin) {
        SharedPreferences p = prefs();
        return StealthAccessPolicy.verify(pin,
                StealthAccessPolicy.fromHex(p.getString(KEY_SALT, null)),
                StealthAccessPolicy.fromHex(p.getString(KEY_HASH, null)));
    }

    private static long waitMillis() {
        int failures = prefs().getInt(KEY_FAILURES, 0);
        if (failures < StealthAccessPolicy.FREE_ATTEMPTS) {
            return 0L;
        }
        if (lockedAtElapsed == 0L) {
            // Process restarted during a lockout: restart the full wait instead of forgetting it.
            lockedAtElapsed = SystemClock.elapsedRealtime();
        }
        return StealthAccessPolicy.remainingMillis(failures, lockedAtElapsed, SystemClock.elapsedRealtime());
    }

    private static void registerFailure() {
        SharedPreferences p = prefs();
        int failures = p.getInt(KEY_FAILURES, 0) + 1;
        p.edit().putInt(KEY_FAILURES, failures).apply();
        if (failures >= StealthAccessPolicy.FREE_ATTEMPTS) {
            lockedAtElapsed = SystemClock.elapsedRealtime();
        }
    }

    private static void clearFailures() {
        prefs().edit().putInt(KEY_FAILURES, 0).apply();
        lockedAtElapsed = 0L;
    }

    /** Asks for the PIN (creating one on first use) and runs {@code onSuccess} once access is granted. */
    public static void requestUnlock(Activity activity, Runnable onSuccess) {
        if (activity == null) {
            return;
        }
        if (!hasPin()) {
            promptNewPin(activity, onSuccess);
        } else {
            promptVerify(activity, getString(R.string.WgStealthPinEnter), onSuccess);
        }
    }

    /** Verifies the current PIN, then asks for a new one. */
    public static void requestChangePin(Activity activity, Runnable onDone) {
        if (activity == null) {
            return;
        }
        if (!hasPin()) {
            promptNewPin(activity, onDone);
            return;
        }
        promptVerify(activity, getString(R.string.WgStealthPinCurrent), () -> promptNewPin(activity, onDone));
    }

    private static void promptVerify(Activity activity, String title, Runnable onSuccess) {
        long wait = waitMillis();
        if (wait > 0L) {
            toast(activity, LocaleController.formatString(R.string.WgStealthPinWait, (wait + 999L) / 1000L));
            return;
        }
        showPinDialog(activity, title, null, getString(R.string.OK), pin -> {
            if (checkPin(pin)) {
                clearFailures();
                onSuccess.run();
                return true;
            }
            registerFailure();
            long again = waitMillis();
            toast(activity, again > 0L
                    ? LocaleController.formatString(R.string.WgStealthPinWait, (again + 999L) / 1000L)
                    : getString(R.string.WgStealthPinWrong));
            return again > 0L;
        });
    }

    private static void promptNewPin(Activity activity, Runnable onSuccess) {
        showPinDialog(activity, getString(R.string.WgStealthPinCreate), getString(R.string.WgStealthPinCreateInfo),
                getString(R.string.WgStealthPinNext), first -> {
                    showPinDialog(activity, getString(R.string.WgStealthPinRepeat), null, getString(R.string.OK), second -> {
                        if (!first.equals(second)) {
                            toast(activity, getString(R.string.WgStealthPinMismatch));
                            return false;
                        }
                        storePin(first);
                        onSuccess.run();
                        return true;
                    });
                    return true;
                });
    }

    private interface PinHandler {
        /** Returns true when the dialog should close. */
        boolean accept(String pin);
    }

    private static void showPinDialog(Activity activity, String title, String info, String positive, PinHandler handler) {
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle(title);
        if (info != null) {
            builder.setMessage(info);
        }

        AlertsCreator.ThemedCursorEditText editText = new AlertsCreator.ThemedCursorEditText(activity);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        ThemeBind.textColor(editText, Theme.key_dialogTextBlack, null);
        editText.setSingleLine(true);
        editText.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        editText.setImeOptions(EditorInfo.IME_ACTION_DONE);
        editText.setPadding(dp(16), dp(11), dp(16), dp(11));
        editText.setCursorWidth(1.5f);
        editText.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(StealthAccessPolicy.MAX_PIN_LENGTH)});
        ThemeBind.fillBackground(editText, Theme.createRoundRectDrawable(dp(22), Theme.multAlpha(Theme.getColor(Theme.key_dialogTextBlack), 0.06f)), ThemeBind.multAlpha(Theme.key_dialogTextBlack, 0.06f), null);

        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 20, 9, 20, 9));
        builder.makeCustomMaxHeight();
        builder.setView(container);
        builder.setWidth(Math.min(dp(320), AndroidUtilities.displaySize.x * 85 / 100));

        final AlertDialog[] dialog = new AlertDialog[1];
        Runnable submit = () -> {
            String pin = editText.getText().toString();
            if (!StealthAccessPolicy.isValidPin(pin)) {
                AndroidUtilities.shakeView(editText);
                return;
            }
            if (handler.accept(pin) && dialog[0] != null) {
                dialog[0].dismiss();
            } else if (dialog[0] != null && dialog[0].isShowing()) {
                editText.setText("");
                AndroidUtilities.shakeView(editText);
            }
        };
        editText.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit.run();
                return true;
            }
            return false;
        });
        builder.setPositiveButton(positive, (d, which) -> submit.run());
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), (d, which) -> d.dismiss());

        dialog[0] = builder.create();
        dialog[0].setOnShowListener(d -> {
            editText.requestFocus();
            AndroidUtilities.showKeyboard(editText);
        });
        dialog[0].show();
        // Keep the dialog open on a rejected PIN: the positive button must not auto-dismiss.
        android.view.View positiveButton = dialog[0].getButton(AlertDialog.BUTTON_POSITIVE);
        if (positiveButton != null) {
            positiveButton.setOnClickListener(v -> submit.run());
        }
    }

    private static String getString(int res) {
        return LocaleController.getString(res);
    }

    private static void toast(Activity activity, String text) {
        try {
            Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
        } catch (Exception ignore) {
        }
    }
}
