package com.exteragram.messenger.simulator;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;

/** Alarm and boot entry point of the activity simulator. */
public class ActivitySimulatorReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            return;
        }
        PowerManager.WakeLock wakeLock = null;
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wg:simulator");
                wakeLock.acquire(15000L);
            }
            ApplicationLoader.postInitApplication();
            String action = intent.getAction();
            if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                    || "android.intent.action.QUICKBOOT_POWERON".equals(action)
                    || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
                ActivitySimulator.onBoot();
                return;
            }
            int account = intent.getIntExtra(ActivitySimulator.EXTRA_ACCOUNT, UserConfig.selectedAccount);
            if (account >= 0 && account < UserConfig.MAX_ACCOUNT_COUNT && UserConfig.getInstance(account).isClientActivated()) {
                ActivitySimulator.getInstance(account).onAlarm(intent);
            }
        } catch (Throwable t) {
            FileLog.e(t);
        } finally {
            if (wakeLock != null && wakeLock.isHeld()) {
                try {
                    wakeLock.release();
                } catch (Throwable ignore) {
                }
            }
        }
    }
}
