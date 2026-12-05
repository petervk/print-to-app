package com.spaceklippe.printtoapp

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import java.io.File

internal object Notifications {
    private const val CHANNEL_PRINTS = "prints"
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    fun ensureChannel(context: Context) {
        val manager = notificationManager(context)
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
     * For a [pinned] printer, Share becomes "Send to <name>" and goes straight to that app (FR-10, FR-11).
     */
    @SuppressLint("MissingPermission")
    fun showReady(context: Context, file: File, jobTitle: String?, pinned: PinnedPrinter? = null) {
        ensureChannel(context)
        val id = idFor(file.name)

        val share = PendingIntent.getActivity(
            context, id,
            HandoffActivity.intent(context, file.name, HandoffActivity.MODE_SHARE, pinned?.id), FLAGS,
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

        val notification = Notification.Builder(context, CHANNEL_PRINTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_ready, jobTitle?.trim()?.takeIf { it.isNotEmpty() } ?: file.name))
            .setContentText(
                if (pinned != null) context.getString(R.string.notification_tap_to_send, pinned.name)
                else context.getString(R.string.notification_tap_to_share),
            )
            .setContentIntent(share)
            .setDeleteIntent(dismissed)
            .setAutoCancel(true)
            // No setPriority: on API 26+ the channel's IMPORTANCE_HIGH decides.
            .setCategory(Notification.CATEGORY_STATUS)
            .addAction(
                action(
                    if (pinned != null) context.getString(R.string.action_send_to, pinned.name)
                    else context.getString(R.string.action_share),
                    share,
                ),
            )
            .addAction(action(context.getString(R.string.action_open), open))
            .build()

        val manager = notificationManager(context)
        if (!manager.areNotificationsEnabled()) return
        try {
            manager.notify(file.name, id, notification)
        } catch (e: SecurityException) {
            // Notification permission revoked between the check and the post; nothing to show.
        }
    }

    fun cancel(context: Context, fileName: String) {
        notificationManager(context).cancel(fileName, idFor(fileName))
    }

    /** Removes every notification this app has posted; all of them are "ready" notifications. */
    fun cancelAll(context: Context) {
        notificationManager(context).cancelAll()
    }

    private fun notificationManager(context: Context): NotificationManager =
        context.getSystemService(NotificationManager::class.java)

    /** Text-only action. The icon is unused on current Android; the int-icon constructor is deprecated. */
    private fun action(title: String, intent: PendingIntent): Notification.Action =
        Notification.Action.Builder(null as Icon?, title, intent).build()

    /** Stable notification ID per file; non-negative, leaving room for the Open action's request code (+1). */
    internal fun idFor(fileName: String): Int = fileName.hashCode() and 0x3fffffff
}
