/*
 * This is the source code of Telegram for Android v. 1.3.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.messenger;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;

import com.exteragram.messenger.ExteraConfig;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.ui.LaunchActivity;

public class NotificationsService extends Service {

    private static final String BACKGROUND_CHANNEL_ID = "wickedgram_background";
    private static final int BACKGROUND_NOTIFICATION_ID = 1001;

    private boolean isForeground;

    @Override
    public void onCreate() {
        super.onCreate();
        ApplicationLoader.postInitApplication();
        updateForeground();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        updateForeground();
        return START_STICKY;
    }

    private void updateForeground() {
        if (ExteraConfig.getPersistentBackground()) {
            startForegroundInternal();
        } else if (isForeground) {
            stopForeground(true);
            isForeground = false;
        }
    }

    private void startForegroundInternal() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                final NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                if (manager != null && manager.getNotificationChannel(BACKGROUND_CHANNEL_ID) == null) {
                    final NotificationChannel channel = new NotificationChannel(
                            BACKGROUND_CHANNEL_ID,
                            LocaleController.getString(R.string.PersistentBackground),
                            NotificationManager.IMPORTANCE_MIN);
                    channel.enableLights(false);
                    channel.enableVibration(false);
                    channel.setSound(null, null);
                    channel.setShowBadge(false);
                    manager.createNotificationChannel(channel);
                }
            }

            final Intent launchIntent = new Intent(this, LaunchActivity.class)
                    .setAction(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER);
            final PendingIntent contentIntent = PendingIntent.getActivity(
                    this,
                    0,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            final Notification notification = new NotificationCompat.Builder(this, BACKGROUND_CHANNEL_ID)
                    .setSmallIcon(R.drawable.notification)
                    .setContentTitle(LocaleController.getString(R.string.AppName))
                    .setContentText(LocaleController.getString(R.string.PersistentBackgroundRunning))
                    .setContentIntent(contentIntent)
                    .setOngoing(true)
                    .setShowWhen(false)
                    .setPriority(NotificationCompat.PRIORITY_MIN)
                    .setCategory(NotificationCompat.CATEGORY_SERVICE)
                    .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                    .build();

            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(BACKGROUND_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING);
            } else {
                startForeground(BACKGROUND_NOTIFICATION_ID, notification);
            }
            isForeground = true;

            for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                if (UserConfig.getInstance(a).isClientActivated()) {
                    ConnectionsManager.getInstance(a).setPushConnectionEnabled(true);
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        isForeground = false;
        SharedPreferences preferences = MessagesController.getGlobalNotificationsSettings();
        if (preferences.getBoolean("pushService", true) || ExteraConfig.getPersistentBackground()) {
            Intent intent = new Intent("org.telegram.start");
            intent.setPackage(getPackageName());
            sendBroadcast(intent);
        }
    }
}
