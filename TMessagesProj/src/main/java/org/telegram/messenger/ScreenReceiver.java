/*
 * This is the source code of Telegram for Android v. 1.3.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.messenger;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import org.telegram.tgnet.ConnectionsManager;

public class ScreenReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();
        boolean screenOff;
        if (Intent.ACTION_SCREEN_OFF.equals(action)) {
            if (BuildVars.LOGS_ENABLED) {
                FileLog.d("screen off");
            }
            screenOff = true;
            ApplicationLoader.isScreenOn = false;
        } else if (Intent.ACTION_SCREEN_ON.equals(action)) {
            if (BuildVars.LOGS_ENABLED) {
                FileLog.d("screen on");
            }
            screenOff = false;
            ApplicationLoader.isScreenOn = true;
        } else {
            return;
        }
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (a == UserConfig.selectedAccount || UserConfig.getInstance(a).isClientActivated()) {
                ConnectionsManager.getInstance(a).setAppPaused(screenOff, true);
            }
        }
        if (!screenOff) {
            Utilities.stageQueue.postRunnable(ApplicationLoader::wakeUpPushConnections);
        }
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.screenStateChanged);
    }
}
