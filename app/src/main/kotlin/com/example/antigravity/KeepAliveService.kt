package com.example.antigravity

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

class KeepAliveService : Service() {

    companion object {
        const val ACTION_START = "com.example.antigravity.action.START_KEEP_ALIVE"
        const val ACTION_STOP = "com.example.antigravity.action.STOP_KEEP_ALIVE"

        fun start(context: Context) {
            if (!NotificationHelper.hasNotificationPermission(context)) return
            val intent = Intent(context, KeepAliveService::class.java).apply {
                action = ACTION_START
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                // Gracefully ignore background FGS start restrictions on newer Android versions
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, KeepAliveService::class.java))
            } catch (_: Exception) {}
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(MainActivity.KEY_KEEP_ALIVE_ENABLED, false)
                .apply()
            stopForegroundAndSelf()
            return START_NOT_STICKY
        }

        val notification = NotificationHelper.buildKeepAliveNotification(this)
        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }

        try {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.KEEP_ALIVE_NOTIFICATION_ID,
                notification,
                foregroundType
            )
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Stop keep-alive cleanly if the user explicitly swipes the app away from recents
        stopForegroundAndSelf()
        super.onTaskRemoved(rootIntent)
    }

    private fun stopForegroundAndSelf() {
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {}
        stopSelf()
    }
}
