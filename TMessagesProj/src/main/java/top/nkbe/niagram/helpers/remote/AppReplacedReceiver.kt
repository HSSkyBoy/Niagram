package top.nkbe.niagram.helpers.remote

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.telegram.messenger.BuildConfig
import org.telegram.messenger.FileLog
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.Utilities

/**
 * Cleans up cached update APKs after the app finishes replacing itself and posts a relaunch
 * notification when the replacement was triggered by [SilentApkInstaller].
 */
class AppReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val appContext = context.applicationContext
        Utilities.globalQueue.postRunnable {
            try {
                ApkDownloader.cleanStaleFiles(null)
            } catch (e: Exception) {
                FileLog.e(e)
            }
        }
        try {
            if (SharedConfig.pendingAppUpdate != null
                && SharedConfig.pendingAppUpdateBuildVersion != BuildConfig.VERSION_CODE
            ) {
                UpdateHelper.cleanAppUpdate()
            }
        } catch (e: Exception) {
            FileLog.e(e)
        }
        SilentApkInstaller.onPackageReplaced(appContext)
    }
}
