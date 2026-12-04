package top.nkbe.niagram.helpers.remote

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Receives [android.content.pm.PackageInstaller.Session.commit] status callbacks via an explicit
 * component PendingIntent. Declared non-exported in AndroidManifest.xml.
 */
class UpdateInstallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        SilentApkInstaller.onInstallStatus(context, intent)
    }
}
