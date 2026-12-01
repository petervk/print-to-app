package com.petervk.printtoshare

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.TextView

/** One-screen setup: enable the print service and allow notifications. */
class MainActivity : Activity() {

    private lateinit var notificationsButton: Button
    private lateinit var notificationsOn: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        Notifications.ensureChannel(this)
        PrintFiles.deleteExpired(this)

        findViewById<Button>(R.id.button_print_settings).setOnClickListener { openPrintSettings() }
        notificationsButton = findViewById(R.id.button_notifications)
        notificationsOn = findViewById(R.id.text_notifications_on)
        notificationsButton.setOnClickListener { requestNotifications() }
    }

    override fun onResume() {
        super.onResume()
        updateNotificationState()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_NOTIFICATIONS && !notificationsEnabled()) {
            // Denied (or "don't ask again"): fall back to the system notification settings.
            openNotificationSettings()
        }
        updateNotificationState()
    }

    private fun openPrintSettings() {
        try {
            startActivity(Intent(Settings.ACTION_PRINT_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        } else {
            openNotificationSettings()
        }
    }

    private fun openNotificationSettings() {
        startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
        )
    }

    private fun notificationsEnabled() = getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    private fun updateNotificationState() {
        val enabled = notificationsEnabled()
        notificationsButton.visibility = if (enabled) View.GONE else View.VISIBLE
        notificationsOn.visibility = if (enabled) View.VISIBLE else View.GONE
    }

    private companion object {
        const val REQUEST_NOTIFICATIONS = 1
    }
}
