package com.spaceklippe.printtoapp

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.provider.Settings as SystemSettings
import android.view.View
import android.widget.Button

/**
 * The notifications status and **Allow notifications** button (FR-18), shared by the setup and
 * Settings screens. Each screen's layout has `text_notifications_on`, `text_notifications_off`
 * and `button_notifications`.
 */
class NotificationSetup(private val activity: Activity) {

    private val button: Button = activity.findViewById(R.id.button_notifications)
    private val on: View = activity.findViewById(R.id.text_notifications_on)
    private val off: View = activity.findViewById(R.id.text_notifications_off)

    init {
        button.setOnClickListener { request() }
    }

    fun update() {
        val enabled = Notifications.canShow(activity)
        button.visibility = if (enabled) View.GONE else View.VISIBLE
        on.visibility = if (enabled) View.VISIBLE else View.GONE
        off.visibility = if (enabled) View.GONE else View.VISIBLE
    }

    /** Call from the activity's onRequestPermissionsResult. */
    fun onPermissionResult(requestCode: Int) {
        if (requestCode == REQUEST_NOTIFICATIONS && !Notifications.canShow(activity)) {
            // Denied (or "don't ask again"): fall back to the system notification settings.
            openAppSettings()
        }
        update()
    }

    private fun request() {
        if (activity.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) {
            // The button shows only when printing can't notify. With the app's notifications on, the Print jobs
            // channel is what's off, and asking for the permission again would do nothing (#47).
            activity.startActivity(Notifications.channelSettingsIntent(activity))
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        } else {
            openAppSettings()
        }
    }

    private fun openAppSettings() {
        activity.startActivity(
            Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(SystemSettings.EXTRA_APP_PACKAGE, activity.packageName),
        )
    }

    companion object {
        const val REQUEST_NOTIFICATIONS = 1
    }
}
