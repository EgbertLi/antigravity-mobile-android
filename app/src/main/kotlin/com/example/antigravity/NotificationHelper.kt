package com.example.antigravity

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicInteger

object NotificationHelper {

    const val CHANNEL_KEEP_ALIVE = "antigravity_keepalive"
    private const val LEGACY_CHANNEL_ALERTS = "antigravity_alerts"
    const val CHANNEL_ALERTS = "antigravity_alerts_v2"
    const val KEEP_ALIVE_NOTIFICATION_ID = 1001
    private const val BRAND_ACCENT_COLOR = 0xFF1A73E8.toInt()

    private val alertIdCounter = AtomicInteger(2000)
    private val ALERT_VIBRATION_PATTERN = longArrayOf(0L, 220L, 120L, 220L)

    @Volatile
    private var lastAlertSignature: String = ""

    @Volatile
    private var lastAlertTimestampMs: Long = 0L

    private const val DEDUP_WINDOW_MS = 4000L

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        // Clean up legacy channel so users only see one high-priority alert channel in system settings
        try {
            if (manager.getNotificationChannel(LEGACY_CHANNEL_ALERTS) != null) {
                manager.deleteNotificationChannel(LEGACY_CHANNEL_ALERTS)
            }
        } catch (_: Exception) {}

        val keepAliveChannel = NotificationChannel(
            CHANNEL_KEEP_ALIVE,
            "后台保活状态",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "保持 Antigravity 网页连接活跃，避免切后台断开并支持接收实时系统通知"
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
        }

        val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "任务与审批悬浮提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "接收 Antigravity 任务完成、等待输入、命令审批等顶部悬浮横幅与锁屏提醒"
            enableLights(true)
            enableVibration(true)
            vibrationPattern = ALERT_VIBRATION_PATTERN
            setSound(defaultSoundUri, audioAttributes)
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannel(keepAliveChannel)
        manager.createNotificationChannel(alertsChannel)
    }

    fun openAlertChannelSettings(context: Context): Boolean {
        ensureChannels(context)
        return try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_ALERTS)
                }
            } else {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
                context.startActivity(fallback)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun buildKeepAliveNotification(context: Context): Notification {
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(context, KeepAliveService::class.java).apply {
            action = KeepAliveService.ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            context,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_KEEP_ALIVE)
            .setSmallIcon(R.drawable.ic_stat_antigravity)
            .setColor(BRAND_ACCENT_COLOR)
            .setContentTitle("Antigravity 后台运行中")
            .setContentText("保持连接以接收实时任务与审批通知")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPendingIntent)
            .addAction(0, "停止保活", stopPendingIntent)
            .build()
    }

    fun showAlertNotification(
        context: Context,
        rawTitle: String?,
        rawBody: String?,
        tag: String? = null,
        bypassDedup: Boolean = false
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)

        val title = rawTitle?.trim().takeUnless { it.isNullOrBlank() } ?: "Antigravity 提醒"
        val body = rawBody?.trim().takeUnless { it.isNullOrBlank() } ?: "有新的进展或待确认操作，点击查看"

        val now = System.currentTimeMillis()
        val signature = "$title|$body"
        if (!bypassDedup && signature == lastAlertSignature && (now - lastAlertTimestampMs) < DEDUP_WINDOW_MS) {
            return false
        }
        lastAlertSignature = signature
        lastAlertTimestampMs = now

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            201,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_antigravity)
            .setColor(BRAND_ACCENT_COLOR)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSound(defaultSoundUri)
            .setVibrate(ALERT_VIBRATION_PATTERN)
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
            .setWhen(now)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(pendingIntent)
            .build()

        val notificationId = if (!tag.isNullOrBlank()) {
            2000 + (tag.hashCode() and 0x0FFF)
        } else {
            alertIdCounter.incrementAndGet()
        }

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    const val ACTION_OPEN_DOWNLOADED_APK = "com.example.antigravity.ACTION_OPEN_DOWNLOADED_APK"
    const val EXTRA_APK_URI = "extra_apk_uri"
    const val EXTRA_APK_MIME = "extra_apk_mime"

    fun showDownloadCompleteNotification(
        context: Context,
        filename: String,
        fileUri: android.net.Uri?,
        mimeType: String
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val isApk = mimeType == "application/vnd.android.package-archive" ||
            filename.endsWith(".apk", ignoreCase = true)

        val openIntent = if (fileUri != null && isApk) {
            Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_DOWNLOADED_APK
                putExtra(EXTRA_APK_URI, fileUri.toString())
                putExtra(EXTRA_APK_MIME, mimeType)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            }
        } else if (fileUri != null) {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(fileUri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            300 + (filename.hashCode() and 0xFF),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_antigravity)
            .setColor(BRAND_ACCENT_COLOR)
            .setContentTitle("下载完成：$filename")
            .setContentText("已保存到手机 Download（下载）目录，点击直接打开")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(
                3000 + (filename.hashCode() and 0x0FFF),
                notification
            )
        } catch (_: SecurityException) {}
    }
}
