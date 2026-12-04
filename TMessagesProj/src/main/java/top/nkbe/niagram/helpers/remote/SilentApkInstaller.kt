package top.nkbe.niagram.helpers.remote

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import java.io.File
import java.io.FileInputStream

object SilentApkInstaller {

    /**
     * 使用 PackageInstaller Session 安装同签名更新包
     * Android 12+ (API 31+) 支持设置 USER_ACTION_NOT_REQUIRED 实现免确认安装
     */
    fun installApk(context: Context, apkFile: File, receiverClass: Class<*>) {
        if (!apkFile.exists()) return

        val packageInstaller = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL
        ).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }

        var session: PackageInstaller.Session? = null
        try {
            val sessionId = packageInstaller.createSession(params)
            session = packageInstaller.openSession(sessionId)

            // 将 APK 流写入安装会话
            session.openWrite("update_package", 0, apkFile.length()).use { outStream ->
                FileInputStream(apkFile).use { inStream ->
                    inStream.copyTo(outStream)
                }
                session.fsync(outStream)
            }

            // 配置安装状态回调广播
            val intent = Intent(context, receiverClass)
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }

            val pendingIntent = PendingIntent.getBroadcast(
                context,
                sessionId,
                intent,
                flags
            )

            // 提交会话执行安装
            session.commit(pendingIntent.intentSender)
        } catch (e: Exception) {
            session?.abandon()
            e.printStackTrace()
        } finally {
            session?.close()
        }
    }
}
