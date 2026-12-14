/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.messenger;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;
import android.os.SystemClock;

import top.nkbe.niagram.helpers.PushKeepAliveHelper;

public class AppStartReceiver extends BroadcastReceiver {

    @SuppressLint("WakelockTimeout")
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || context == null) {
            return;
        }
        String action = intent.getAction();
        boolean isBoot = Intent.ACTION_BOOT_COMPLETED.equals(action);
        boolean isKeepAlive = PushKeepAliveHelper.ACTION_KEEPALIVE.equals(action);
        if (!isBoot && !isKeepAlive) {
            return;
        }

        ApplicationLoader.postInitApplication();

        if (isBoot) {
            SharedConfig.loadConfig();
            if (SharedConfig.passcodeHash.length() > 0) {
                SharedConfig.appLocked = true;
                SharedConfig.saveConfig();
            }
        }

        final boolean deferImmediateRestart = isKeepAlive
            && !PushKeepAliveHelper.shouldRestartServiceImmediately(
                SystemClock.elapsedRealtime(),
                NotificationsService.getLastStartElapsedRealtime()
            );

        PowerManager.WakeLock wakeLock = null;
        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "niagram:keepalive");
                wakeLock.setReferenceCounted(false);
                wakeLock.acquire(10_000L);
            }
        } catch (Throwable ignore) {
            wakeLock = null;
        }

        final PowerManager.WakeLock finalWakeLock = wakeLock;
        final PendingResult pendingResult = goAsync();

        Utilities.stageQueue.postRunnable(() -> {
            try {
                ApplicationLoader.syncKeepAliveState(deferImmediateRestart);
                ApplicationLoader.wakeUpPushConnections();
            } finally {
                if (finalWakeLock != null && finalWakeLock.isHeld()) {
                    try {
                        finalWakeLock.release();
                    } catch (Throwable ignore) {
                    }
                }
                if (pendingResult != null) {
                    pendingResult.finish();
                }
            }
        });
    }
}
