package com.spaceklippe.printtoapp

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.provider.Settings
import java.io.File

internal object Notifications {
    private const val CHANNEL_PRINTS = "prints"
    /** One ID for every "ready" notification; the file name, used as the tag, tells them apart. */
    private const val ID_READY = 1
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
     * True when a "ready" notification would show: the app's notifications are on and the user hasn't
     * blocked the Print jobs channel. Printing needs this (FR-18).
     */
    fun canShow(context: Context): Boolean {
        val manager = notificationManager(context)
        return manager.areNotificationsEnabled() && !isChannelBlocked(manager)
    }

    private fun isChannelBlocked(manager: NotificationManager): Boolean =
        manager.getNotificationChannel(CHANNEL_PRINTS)?.importance == NotificationManager.IMPORTANCE_NONE

    /** Opens the system settings for the Print jobs channel, where the user can turn it back on. */
    fun channelSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_PRINTS)

    /**
     * Android blocks a background service from opening an activity, so the hand-off waits
     * for a tap on this notification.
     *
     * [jobTitle] is cleaned by [JobTitles] and shown in the notification only, so the user can tell prints apart; it never goes into the file name.
     * For a [pinned] printer, Share becomes "Send to <name>" and goes straight to that app (FR-10, FR-11).
     */
    @SuppressLint("MissingPermission")
    fun showReady(context: Context, file: File, jobTitle: String?, pinned: PinnedPrinter? = null) {
        ensureChannel(context)
        // Request codes can all be 0: each intent's data names its file (see [intentData]).
        val share = PendingIntent.getActivity(
            context, 0,
            HandoffActivity.intent(context, file.name, HandoffActivity.MODE_SHARE, pinned?.id), FLAGS,
        )
        val open = PendingIntent.getActivity(
            context, 0,
            HandoffActivity.intent(context, file.name, HandoffActivity.MODE_OPEN), FLAGS,
        )
        val dismissed = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, DismissReceiver::class.java)
                .setData(intentData("dismiss", file.name))
                .putExtra(DismissReceiver.EXTRA_FILE, file.name),
            FLAGS,
        )

        val notification = Notification.Builder(context, CHANNEL_PRINTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.brand))
            .setContentTitle(context.getString(R.string.notification_ready, JobTitles.clean(jobTitle) ?: file.name))
            .setContentText(
                if (pinned != null) context.getString(R.string.notification_tap_to_send, pinned.name)
                else context.getString(R.string.notification_tap_to_share),
            )
            .setContentIntent(share)
            .setDeleteIntent(dismissed)
            .setAutoCancel(true)
            // No setPriority: on API 26+ the channel's IMPORTANCE_HIGH decides.
            .setCategory(Notification.CATEGORY_STATUS)
            // The title can hold account names (FR-8), so a secure lock screen gets a generic version (#50).
            // A user who allows sensitive content on the lock screen still sees the full one.
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(
                Notification.Builder(context, CHANNEL_PRINTS)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(context.getString(R.string.notification_ready_public))
                    .setCategory(Notification.CATEGORY_STATUS)
                    .build(),
            )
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
        if (!canShow(context)) return
        try {
            manager.notify(file.name, ID_READY, notification)
        } catch (e: SecurityException) {
            // Notification permission revoked between the check and the post; nothing to show.
        }
    }

    fun cancel(context: Context, fileName: String) {
        notificationManager(context).cancel(fileName, ID_READY)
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

    /**
     * Makes each file's intents distinct. PendingIntents are matched without their extras, so the file
     * must be in the data. Never opened as a URI; the receiving component reads the extras.
     */
    fun intentData(action: String, fileName: String): Uri =
        Uri.Builder().scheme("printtoapp").authority(action).appendPath(fileName).build()
}
