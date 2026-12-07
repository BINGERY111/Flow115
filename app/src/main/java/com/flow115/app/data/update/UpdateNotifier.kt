package com.flow115.app.data.update

import android.Manifest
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
import com.flow115.app.MainActivity

object UpdateNotifier {

    const val CHANNEL_ID = "flow115_ota_updates"
    const val EXTRA_OPEN_UPDATE = "extra_open_update_dialog"
    private const val NOTIFICATION_ID = 11504

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Flow115 版本更新推送",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "发现 Flow115 新版本时及时推送更新提醒"
        }
        manager.createNotificationChannel(channel)
    }

    fun showUpdateNotification(context: Context, manifest: UpdateManifest) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        ensureChannel(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_UPDATE, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val summary = manifest.changelog.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: "点击立即打开 Flow115 自动下载并覆盖更新"
        val expanded = buildString {
            if (manifest.changelog.isNotEmpty()) {
                manifest.changelog.forEach { line -> append("• ").append(line).append("\n") }
            } else {
                append(summary)
            }
        }.trim()

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Flow115 新版本 v${manifest.versionName} 已就绪")
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expanded))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }
}
