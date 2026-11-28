package com.example.antigravity

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicInteger

object NotificationHelper {

    const val CHANNEL_KEEP_ALIVE = "antigravity_keepalive"
    const val CHANNEL_ALERTS = "antigravity_alerts"
    const val KEEP_ALIVE_NOTIFICATION_ID = 1001

    private val alertIdCounter = AtomicInteger(2000)

    @Volatile
    private var lastAlertSignature: String = ""

    @Volatile
    private var lastAlertTimestampMs: Long = 0L

    private const val DEDUP_WINDOW_MS = 4000L

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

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

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "任务与审批提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "接收 Antigravity 任务完成、等待输入、命令审批等系统级锁屏弹窗提醒"
            enableLights(true)
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannel(keepAliveChannel)
        manager.createNotificationChannel(alertsChannel)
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
            .setSmallIcon(R.mipmap.ic_launcher)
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

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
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
}
