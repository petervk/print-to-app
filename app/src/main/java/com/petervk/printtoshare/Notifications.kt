package com.petervk.printtoshare

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.io.File

object Notifications {
    private const val CHANNEL_PRINTS = "prints"
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_PRINTS) != null) return
        val channel = NotificationChannel(
            CHANNEL_PRINTS,
            context.getString(R.string.channel_prints),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply { description = context.getString(R.string.channel_prints_description) }
        manager.createNotificationChannel(channel)
    }

    /**
     * Android blocks a background service from opening an activity, so the hand-off waits
     * for a tap on this notification.
     *
     * [jobTitle] is shown in the notification only, so the user can tell prints apart; it never goes into the file name.
     */
    @SuppressLint("MissingPermission")
    fun showReady(context: Context, file: File, jobTitle: String?) {
        ensureChannel(context)
        val id = idFor(file.name)

        val share = PendingIntent.getActivity(
            context, id,
            HandoffActivity.intent(context, file.name, HandoffActivity.MODE_SHARE), FLAGS,
        )
        val open = PendingIntent.getActivity(
            context, id + 1,
            HandoffActivity.intent(context, file.name, HandoffActivity.MODE_OPEN), FLAGS,
        )
        val dismissed = PendingIntent.getBroadcast(
            context, id,
            Intent(context, DismissReceiver::class.java).putExtra(DismissReceiver.EXTRA_FILE, file.name),
            FLAGS,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_PRINTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_ready, jobTitle?.trim()?.takeIf { it.isNotEmpty() } ?: file.name))
            .setContentText(context.getString(R.string.notification_tap_to_share))
            .setContentIntent(share)
            .setDeleteIntent(dismissed)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .addAction(0, context.getString(R.string.action_share), share)
            .addAction(0, context.getString(R.string.action_open), open)
            .build()

        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        try {
            manager.notify(id, notification)
        } catch (e: SecurityException) {
            // Notification permission revoked between the check and the post; nothing to show.
        }
    }

    fun cancel(context: Context, fileName: String) {
        NotificationManagerCompat.from(context).cancel(idFor(fileName))
    }

    private fun idFor(fileName: String): Int = fileName.hashCode() and 0x3fffffff
}
