package top.nkbe.niagram.helpers.remote

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.BuildConfig
import org.telegram.messenger.FileLog
import org.telegram.messenger.LocaleController
import org.telegram.messenger.NotificationsController
import org.telegram.messenger.R
import org.telegram.ui.Components.ForegroundDetector
import org.telegram.ui.LaunchActivity
import top.nkbe.niagram.NekoXConfig
import java.io.File
import java.io.FileInputStream
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Performs self-updates on Android 12+ (API 31+) using [PackageInstaller] with
 * [PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED], backed by a static
 * manifest-declared receiver ([UpdateInstallStatusReceiver]) to avoid receiver/Activity leaks
 * and to properly handle process termination on self-update completion.
 */
object SilentApkInstaller {

    private const val PREFS_NAME = "niagram_silent_update"
    private const val KEY_PENDING_SILENT_TS = "pending_silent_update_ts"
    private const val PENDING_MARKER_TTL_MS = 5 * 60 * 1000L

    private const val SESSION_IDLE_TIMEOUT_MS = 2 * 60 * 1000L
    private const val SESSION_PROMPT_TIMEOUT_MS = 5 * 60 * 1000L

    private const val NOTIFICATION_TAG_CONFIRM = "NiagramUpdateConfirm"
    private const val NOTIFICATION_TAG_COMPLETE = "NiagramUpdateComplete"
    private const val NOTIFICATION_ID_COMPLETE = 0x4E494101

    private data class PendingSession(
        val sessionId: Int,
        val activityRef: WeakReference<Activity>,
        val apkFile: File,
        val createdAtMs: Long,
        @Volatile var lastActivityMs: Long = createdAtMs,
        @Volatile var userActionPrompted: Boolean = false
    )

    private val activeSessions = ConcurrentHashMap<Int, PendingSession>()
    private val installInProgress = AtomicBoolean(false)
    private val installStartedAtMs = AtomicLong(0L)

    private val installExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "Niagram-SilentApkInstaller").apply { isDaemon = true }
    }

    @JvmStatic
    fun isEligible(context: Context?): Boolean {
        if (context == null) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return try {
            context.packageManager.canRequestPackageInstalls()
        } catch (e: Exception) {
            FileLog.e(e)
            false
        }
    }

    /**
     * Starts an asynchronous silent self-update session for an APK that has already passed
     * package/signature/downgrade verification.
     *
     * @return true if the installation request was accepted (or already in progress), false if
     *         this device/config is ineligible and caller should use the ACTION_VIEW flow.
     */
    @JvmStatic
    fun installSilently(activity: Activity, apkFile: File): Boolean {
        val appContext = ApplicationLoader.applicationContext ?: activity.applicationContext
        if (!isEligible(appContext)) {
            return false
        }
        if (!apkFile.exists() || !apkFile.isFile) {
            return false
        }

        reclaimExpiredSessionsIfNeeded()

        if (!installInProgress.compareAndSet(false, true)) {
            AndroidUtilities.runOnUIThread {
                Toast.makeText(
                    appContext,
                    LocaleController.getString(R.string.UpdateInstallInProgress),
                    Toast.LENGTH_SHORT
                ).show()
            }
            return true
        }
        installStartedAtMs.set(SystemClock.elapsedRealtime())

        val activityRef = WeakReference(activity)
        AndroidUtilities.runOnUIThread {
            Toast.makeText(
                appContext,
                LocaleController.getString(R.string.UpdateInstalling),
                Toast.LENGTH_SHORT
            ).show()
        }

        installExecutor.execute {
            commitSession(appContext, activityRef, apkFile)
        }
        return true
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun commitSession(
        appContext: Context,
        activityRef: WeakReference<Activity>,
        apkFile: File
    ) {
        // Re-verify defensively in case the file changed between UI check and background write.
        val verifyResult = ApkDownloader.verifyAndDeleteIfInvalid(appContext, apkFile)
        if (verifyResult != ApkDownloader.VerifyResult.VALID) {
            releaseInstallLock()
            AndroidUtilities.runOnUIThread {
                Toast.makeText(
                    appContext,
                    LocaleController.getString(R.string.UpdateInstallVerificationFailed),
                    Toast.LENGTH_LONG
                ).show()
            }
            return
        }

        val packageInstaller = appContext.packageManager.packageInstaller
        abandonStaleUncommittedSessions(packageInstaller)

        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL
        ).apply {
            setAppPackageName(appContext.packageName)
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            setSize(apkFile.length())
        }

        var sessionId = -1
        var session: PackageInstaller.Session? = null
        var committed = false
        try {
            sessionId = packageInstaller.createSession(params)
            session = packageInstaller.openSession(sessionId)

            session.openWrite("base.apk", 0, apkFile.length()).use { out ->
                FileInputStream(apkFile).use { input ->
                    input.copyTo(out)
                }
                session.fsync(out)
            }

            // Use an explicit component Intent with FLAG_MUTABLE:
            // - API 34+ requires explicit intents for FLAG_MUTABLE PendingIntents.
            // - API 35+ throws IllegalArgumentException if commit() receives an immutable PendingIntent.
            val callbackIntent = Intent(appContext, UpdateInstallStatusReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                appContext,
                sessionId,
                callbackIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )

            val now = SystemClock.elapsedRealtime()
            activeSessions[sessionId] = PendingSession(
                sessionId = sessionId,
                activityRef = activityRef,
                apkFile = apkFile,
                createdAtMs = now
            )
            markSilentUpdatePending(appContext)

            session.commit(pendingIntent.intentSender)
            committed = true
        } catch (e: Exception) {
            FileLog.e("SilentApkInstaller: Failed to stage or commit session", e)
            if (sessionId != -1) {
                activeSessions.remove(sessionId)
            }
            clearSilentUpdatePending(appContext)
            try {
                session?.abandon()
            } catch (ignored: Exception) {
            }
            try {
                if (sessionId != -1) {
                    packageInstaller.abandonSession(sessionId)
                }
            } catch (ignored: Exception) {
            }
            releaseInstallLock()
            fallbackToActionView(appContext, activityRef, apkFile)
        } finally {
            try {
                session?.close()
            } catch (ignored: Exception) {
            }
            if (!committed) {
                releaseInstallLock()
            }
        }
    }

    internal fun onInstallStatus(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

        val pending = if (sessionId != -1) activeSessions[sessionId] else null

        if (status == PackageInstaller.STATUS_SUCCESS) {
            if (sessionId != -1) {
                activeSessions.remove(sessionId)
                cancelConfirmNotification(appContext, sessionId)
            }
            releaseInstallLock()
            UpdateHelper.cleanAppUpdate()
            FileLog.d("SilentApkInstaller: Update installed successfully (session=$sessionId)")
            return
        }

        if (pending == null) {
            FileLog.d("SilentApkInstaller: Ignoring untracked install broadcast status=$status session=$sessionId")
            return
        }

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = extractExtraIntent(intent)
                if (confirmIntent == null) {
                    FileLog.e("SilentApkInstaller: STATUS_PENDING_USER_ACTION without EXTRA_INTENT")
                    finishSession(appContext, sessionId)
                    fallbackToActionView(appContext, pending.activityRef, pending.apkFile)
                    return
                }
                pending.userActionPrompted = true
                pending.lastActivityMs = SystemClock.elapsedRealtime()
                launchUserConfirmation(appContext, pending, confirmIntent)
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                // User cancelled confirmation or system verification declined the install.
                // Never re-open ACTION_VIEW after an explicit abort.
                FileLog.d("SilentApkInstaller: Install aborted (session=$sessionId): $statusMessage")
                finishSession(appContext, sessionId)
            }

            PackageInstaller.STATUS_FAILURE_INVALID -> {
                FileLog.e("SilentApkInstaller: Invalid APK (session=$sessionId): $statusMessage")
                finishSession(appContext, sessionId)
                if (ApkDownloader.isInUpdateDir(pending.apkFile)) {
                    try {
                        pending.apkFile.delete()
                    } catch (ignored: Exception) {
                    }
                }
                showFailureToast(appContext, statusMessage ?: "Invalid APK")
            }

            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
            PackageInstaller.STATUS_FAILURE_STORAGE,
            PackageInstaller.STATUS_FAILURE_BLOCKED -> {
                FileLog.e("SilentApkInstaller: Terminal install failure status=$status (session=$sessionId): $statusMessage")
                finishSession(appContext, sessionId)
                showFailureToast(appContext, statusMessage ?: "Error code $status")
            }

            else -> {
                // STATUS_FAILURE / STATUS_FAILURE_TIMEOUT: fall back to ACTION_VIEW only if the
                // system failed before showing confirmation (e.g. OEM ROM broke PackageInstaller).
                FileLog.e("SilentApkInstaller: Install failed status=$status (session=$sessionId): $statusMessage")
                val alreadyPrompted = pending.userActionPrompted
                finishSession(appContext, sessionId)
                if (!alreadyPrompted
                    && pending.apkFile.exists()
                    && ApkDownloader.verifyApkForSelfUpdate(appContext, pending.apkFile) == ApkDownloader.VerifyResult.VALID
                ) {
                    fallbackToActionView(appContext, pending.activityRef, pending.apkFile)
                } else {
                    showFailureToast(appContext, statusMessage ?: "Error code $status")
                }
            }
        }
    }

    internal fun onPackageReplaced(context: Context) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val pendingTs = prefs.getLong(KEY_PENDING_SILENT_TS, 0L)
        if (pendingTs <= 0L) {
            return
        }
        prefs.edit().remove(KEY_PENDING_SILENT_TS).apply()

        val ageMs = System.currentTimeMillis() - pendingTs
        if (ageMs < 0 || ageMs > PENDING_MARKER_TTL_MS) {
            return
        }
        showUpdateCompletedNotification(appContext)
    }

    private fun launchUserConfirmation(
        appContext: Context,
        pending: PendingSession,
        confirmIntent: Intent
    ) {
        AndroidUtilities.runOnUIThread {
            val isBackground = ForegroundDetector.getInstance()?.isBackground() ?: false
            val activity = pending.activityRef.get()
            if (!isBackground && activity != null && !activity.isFinishing && !activity.isDestroyed) {
                try {
                    activity.startActivity(confirmIntent)
                    return@runOnUIThread
                } catch (e: Exception) {
                    FileLog.e("SilentApkInstaller: Direct startActivity for confirmation failed, falling back to notification", e)
                }
            }
            showConfirmNotification(appContext, pending.sessionId, confirmIntent)
        }
    }

    private fun fallbackToActionView(
        appContext: Context,
        activityRef: WeakReference<Activity>,
        apkFile: File
    ) {
        AndroidUtilities.runOnUIThread {
            val activity = activityRef.get()
            if (activity != null && !activity.isFinishing && !activity.isDestroyed && apkFile.exists()) {
                val loader = ApplicationLoader.applicationLoaderInstance
                if (loader != null && loader.installApkViaActionView(activity, apkFile)) {
                    return@runOnUIThread
                }
            }
            FileLog.e("SilentApkInstaller: Unable to fall back to ACTION_VIEW (activity unavailable or file missing)")
        }
    }

    private fun finishSession(appContext: Context, sessionId: Int) {
        if (sessionId != -1) {
            activeSessions.remove(sessionId)
            cancelConfirmNotification(appContext, sessionId)
        }
        clearSilentUpdatePending(appContext)
        releaseInstallLock()
    }

    private fun releaseInstallLock() {
        installInProgress.set(false)
        installStartedAtMs.set(0L)
    }

    private fun reclaimExpiredSessionsIfNeeded() {
        val now = SystemClock.elapsedRealtime()
        val iterator = activeSessions.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val session = entry.value
            val limit = if (session.userActionPrompted) SESSION_PROMPT_TIMEOUT_MS else SESSION_IDLE_TIMEOUT_MS
            if (now - session.lastActivityMs > limit) {
                FileLog.d("SilentApkInstaller: Reclaiming timed-out session ${session.sessionId}")
                iterator.remove()
            }
        }
        if (activeSessions.isEmpty() && installInProgress.get()) {
            val started = installStartedAtMs.get()
            if (started > 0L && now - started > SESSION_IDLE_TIMEOUT_MS) {
                releaseInstallLock()
            }
        }
    }

    private fun abandonStaleUncommittedSessions(packageInstaller: PackageInstaller) {
        try {
            for (info in packageInstaller.mySessions) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && info.isCommitted) {
                    continue
                }
                if (!activeSessions.containsKey(info.sessionId)) {
                    try {
                        packageInstaller.abandonSession(info.sessionId)
                    } catch (ignored: Exception) {
                    }
                }
            }
        } catch (e: Exception) {
            FileLog.e(e)
        }
    }

    private fun extractExtraIntent(intent: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }
    }

    private fun markSilentUpdatePending(context: Context) {
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_PENDING_SILENT_TS, System.currentTimeMillis())
                .apply()
        } catch (e: Exception) {
            FileLog.e(e)
        }
    }

    private fun clearSilentUpdatePending(context: Context) {
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_PENDING_SILENT_TS)
                .apply()
        } catch (e: Exception) {
            FileLog.e(e)
        }
    }

    private fun showFailureToast(context: Context, detail: String) {
        AndroidUtilities.runOnUIThread {
            val text = try {
                LocaleController.formatString(R.string.UpdateInstallFailed, detail)
            } catch (e: Exception) {
                "Failed to install update: $detail"
            }
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        }
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    @SuppressLint("MissingPermission")
    private fun showConfirmNotification(context: Context, sessionId: Int, confirmIntent: Intent) {
        if (!canPostNotifications(context)) {
            FileLog.d("SilentApkInstaller: Cannot post confirmation notification (notifications disabled)")
            return
        }
        try {
            NotificationsController.checkOtherNotificationsChannel()
            val launchIntent = Intent(confirmIntent).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val contentIntent = PendingIntent.getActivity(
                context,
                sessionId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(
                context,
                NotificationsController.OTHER_NOTIFICATIONS_CHANNEL
            )
                .setSmallIcon(R.drawable.notification_niagram)
                .setColor(NekoXConfig.getNotificationColor())
                .setContentTitle(LocaleController.getString(R.string.UpdateInstallConfirmTitle))
                .setContentText(LocaleController.getString(R.string.UpdateInstallConfirmText))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                .build()
            NotificationManagerCompat.from(context).notify(NOTIFICATION_TAG_CONFIRM, sessionId, notification)
        } catch (e: Exception) {
            FileLog.e(e)
        }
    }

    private fun cancelConfirmNotification(context: Context, sessionId: Int) {
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_TAG_CONFIRM, sessionId)
        } catch (ignored: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun showUpdateCompletedNotification(context: Context) {
        if (!canPostNotifications(context)) {
            return
        }
        try {
            NotificationsController.checkOtherNotificationsChannel()
            val launchIntent = Intent(context, LaunchActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val contentIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID_COMPLETE,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val versionLabel = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
            val contentText = try {
                LocaleController.formatString(R.string.UpdateInstalledText, versionLabel)
            } catch (e: Exception) {
                "Updated to $versionLabel. Tap to open."
            }
            val title = try {
                LocaleController.getString(R.string.UpdateInstalledTitle)
            } catch (e: Exception) {
                "Niagram Updated"
            }
            val notification = NotificationCompat.Builder(
                context,
                NotificationsController.OTHER_NOTIFICATIONS_CHANNEL
            )
                .setSmallIcon(R.drawable.notification_niagram)
                .setColor(NekoXConfig.getNotificationColor())
                .setContentTitle(title)
                .setContentText(contentText)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                .build()
            NotificationManagerCompat.from(context).notify(NOTIFICATION_TAG_COMPLETE, NOTIFICATION_ID_COMPLETE, notification)
        } catch (e: Exception) {
            FileLog.e(e)
        }
    }
}
