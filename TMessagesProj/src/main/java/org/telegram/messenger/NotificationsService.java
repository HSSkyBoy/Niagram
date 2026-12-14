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
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import org.telegram.ui.LaunchActivity;

import top.nkbe.niagram.config.NyaConfig;
import top.nkbe.niagram.helpers.PushKeepAliveHelper;

public class NotificationsService extends Service {

    public static final String EXTRA_FOREGROUND = "extra_foreground";

    private static volatile long lastStartElapsedRealtime;

    public static long getLastStartElapsedRealtime() {
        return lastStartElapsedRealtime;
    }

    private static Notification buildPushServiceNotification(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager notificationManager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (notificationManager != null && notificationManager.getNotificationChannel(PushKeepAliveHelper.PUSH_SERVICE_CHANNEL_ID) == null) {
                NotificationChannel channel = new NotificationChannel(
                    PushKeepAliveHelper.PUSH_SERVICE_CHANNEL_ID,
                    LocaleController.getString(R.string.NiagramXPushService),
                    NotificationManager.IMPORTANCE_LOW
                );
                channel.setSound(null, null);
                channel.enableVibration(false);
                channel.setShowBadge(false);
                notificationManager.createNotificationChannel(channel);
            }
        }
        Intent launchIntent = new Intent(context, LaunchActivity.class);
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        return new NotificationCompat.Builder(context, PushKeepAliveHelper.PUSH_SERVICE_CHANNEL_ID)
                .setContentIntent(contentIntent)
                .setShowWhen(false)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setSmallIcon(NotificationsController.getNotificationIconResId())
                .setContentText(LocaleController.getString(R.string.NiagramXPushService))
                .build();
    }

    private boolean promoteForegroundIfNeeded(boolean forceForegroundExtra) {
        boolean useForeground = PushKeepAliveHelper.shouldUseForegroundService(
            Build.VERSION.SDK_INT,
            NyaConfig.INSTANCE.getPushServiceType().Int(),
            NyaConfig.INSTANCE.getPushServiceTypeInAppDialog().Bool(),
            forceForegroundExtra
        );
        if (!useForeground) {
            return false;
        }
        Notification notification = buildPushServiceNotification(this);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(PushKeepAliveHelper.PUSH_SERVICE_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING);
            } else {
                startForeground(PushKeepAliveHelper.PUSH_SERVICE_NOTIFICATION_ID, notification);
            }
            return true;
        } catch (Throwable e) {
            Log.e("TFOSS", "Failed to start push service", e);
            return false;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        lastStartElapsedRealtime = SystemClock.elapsedRealtime();
        ApplicationLoader.postInitApplication();
        boolean keepAliveEnabled = ApplicationLoader.shouldRunKeepAliveService();
        boolean foregroundPromoted = promoteForegroundIfNeeded(false);
        if (!keepAliveEnabled) {
            if (foregroundPromoted) {
                try {
                    stopForeground(true);
                } catch (Throwable ignore) {
                }
            }
            stopSelf();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        lastStartElapsedRealtime = SystemClock.elapsedRealtime();
        boolean forceForegroundExtra = intent != null && intent.getBooleanExtra(EXTRA_FOREGROUND, false);
        boolean keepAliveEnabled = ApplicationLoader.shouldRunKeepAliveService();
        boolean foregroundPromoted = promoteForegroundIfNeeded(forceForegroundExtra);
        if (!keepAliveEnabled) {
            if (foregroundPromoted) {
                try {
                    stopForeground(true);
                } catch (Throwable ignore) {
                }
            }
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        try {
            stopForeground(true);
        } catch (Throwable ignore) {
        }
        if (ApplicationLoader.shouldRunKeepAliveService()) {
            Intent intent = new Intent(this, AppStartReceiver.class);
            intent.setAction(PushKeepAliveHelper.ACTION_KEEPALIVE);
            intent.setPackage(getPackageName());
            try {
                sendBroadcast(intent);
            } catch (Exception ex) {
                // 辣鷄miui 就你事最多.jpg
            }
        }
    }

    public static void updateNotification(Context context) {
        if (context == null || !ApplicationLoader.shouldRunKeepAliveService()) {
            return;
        }
        boolean useForeground = PushKeepAliveHelper.shouldUseForegroundService(
            Build.VERSION.SDK_INT,
            NyaConfig.INSTANCE.getPushServiceType().Int(),
            NyaConfig.INSTANCE.getPushServiceTypeInAppDialog().Bool(),
            false
        );
        if (!useForeground) {
            return;
        }
        try {
            NotificationManager notificationManager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (notificationManager == null) {
                return;
            }
            Notification notification = buildPushServiceNotification(context);
            notificationManager.notify(PushKeepAliveHelper.PUSH_SERVICE_NOTIFICATION_ID, notification);
        } catch (Throwable ignore) {
        }
    }
}
