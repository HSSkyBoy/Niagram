package top.nkbe.niagram.helpers.remote

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import android.app.PendingIntent
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.FileLog
import java.io.File
import java.io.FileInputStream

object SilentApkInstaller {

    interface Callback {
        fun onSuccess()
        fun onPendingUserAction(intent: Intent)
        fun onFailure(status: Int, message: String?)
    }

    private const val ACTION_PREFIX = "top.nkbe.niagram.UPDATE_STATUS."

    fun installSilently(context: Context, apkFile: File, callback: Callback): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        if (!apkFile.exists()) return false
        if (!context.packageManager.canRequestPackageInstalls()) return false
        if (!ApkDownloader.verifyApkSignature(context, apkFile)) return false

        val packageInstaller = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL
        ).apply {
            setAppPackageName(context.packageName)
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            setSize(apkFile.length())
        }

        var sessionId = -1
        var session: PackageInstaller.Session? = null
        try {
            sessionId = packageInstaller.createSession(params)
            session = packageInstaller.openSession(sessionId)
            session.openWrite("base.apk", 0, apkFile.length()).use { out ->
                FileInputStream(apkFile).use { input ->
                    input.copyTo(out)
                }
                session.fsync(out)
            }
        } catch (e: Exception) {
            FileLog.e(e)
            try {
                if (sessionId != -1) packageInstaller.abandonSession(sessionId)
            } catch (ignored: Exception) {
            }
            session?.close()
            return false
        }

        val action = ACTION_PREFIX + sessionId
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                when (status) {
                    PackageInstaller.STATUS_SUCCESS -> {
                        try { ctx.unregisterReceiver(this) } catch (ignored: Exception) {}
                        callback.onSuccess()
                    }
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        val confirm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(Intent.EXTRA_INTENT)
                        }
                        if (confirm != null) {
                            callback.onPendingUserAction(confirm)
                        } else {
                            try { ctx.unregisterReceiver(this) } catch (ignored: Exception) {}
                            callback.onFailure(status, message)
                        }
                    }
                    else -> {
                        try { ctx.unregisterReceiver(this) } catch (ignored: Exception) {}
                        callback.onFailure(status, message)
                    }
                }
            }
        }
        ApplicationLoader.registerReceiverNotExported(context, receiver, IntentFilter(action))

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            sessionId,
            Intent(action).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        try {
            session.commit(pendingIntent.intentSender)
        } catch (e: Exception) {
            FileLog.e(e)
            try { context.unregisterReceiver(receiver) } catch (ignored: Exception) {}
            session.abandon()
            return false
        } finally {
            session.close()
        }
        return true
    }
}
