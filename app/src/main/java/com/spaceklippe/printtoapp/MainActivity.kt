package com.spaceklippe.printtoapp

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings as SystemSettings
import android.text.format.Formatter
import android.app.AlertDialog
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import java.io.File

/**
 * One-screen setup: enable the print service and allow notifications, then the retention
 * setting (FR-13) and Clear all with the current cache size (FR-15).
 */
class MainActivity : Activity() {

    private lateinit var notificationsButton: Button
    private lateinit var notificationsOn: TextView
    private lateinit var cacheSize: TextView
    private lateinit var clearAllButton: Button
    private lateinit var pinnedList: LinearLayout
    private lateinit var savedList: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        Notifications.ensureChannel(this)

        findViewById<Button>(R.id.button_print_settings).setOnClickListener { openPrintSettings() }
        notificationsButton = findViewById(R.id.button_notifications)
        notificationsOn = findViewById(R.id.text_notifications_on)
        notificationsButton.setOnClickListener { requestNotifications() }

        pinnedList = findViewById(R.id.list_pinned)
        findViewById<Button>(R.id.button_add_printer).setOnClickListener {
            startActivity(Intent(this, AddPrinterActivity::class.java))
        }

        findViewById<Button>(R.id.button_about).setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }

        setUpRetention()
        cacheSize = findViewById(R.id.text_cache_size)
        savedList = findViewById(R.id.list_saved)
        clearAllButton = findViewById(R.id.button_clear_all)
        clearAllButton.setOnClickListener { clearAll() }
    }

    override fun onResume() {
        super.onResume()
        // App open: run cleanup and make sure the scheduled job matches the cache (FR-16).
        PrintFiles.deleteExpired(this)
        CleanupJobService.sync(this)
        updateNotificationState()
        updateCacheState()
        updatePinned()
    }

    /** Rebuilds the pinned printer rows; a printer whose app is uninstalled is flagged (FR-3). */
    private fun updatePinned() {
        pinnedList.removeAllViews()
        val printers = PrinterStore.all(this)
        if (printers.isEmpty()) {
            pinnedList.addView(
                TextView(this).apply {
                    text = getString(R.string.pinned_none)
                    setTextColor(getColor(R.color.text_secondary))
                    textSize = 16f
                    setPadding(0, (12 * resources.displayMetrics.density).toInt(), 0, 0)
                },
            )
            return
        }
        val inflater = LayoutInflater.from(this)
        printers.forEach { printer ->
            val row = inflater.inflate(R.layout.item_pinned, pinnedList, false)
            row.findViewById<TextView>(R.id.text_pinned_name).text = printer.name
            row.findViewById<TextView>(R.id.text_pinned_status).text = getString(
                if (PrinterStore.isAvailable(this, printer)) R.string.pinned_sends_to else R.string.pinned_app_missing,
                printer.app,
            )
            row.findViewById<Button>(R.id.button_pinned_rename).setOnClickListener {
                NameDialog.show(this, R.string.title_rename_printer, printer.name) { name ->
                    PrinterStore.rename(this, printer.id, name)
                    updatePinned()
                }
            }
            row.findViewById<Button>(R.id.button_pinned_delete).setOnClickListener {
                AlertDialog.Builder(this)
                    .setTitle(getString(R.string.title_delete_printer, printer.name))
                    .setPositiveButton(R.string.button_delete) { _, _ ->
                        PrinterStore.delete(this, printer.id)
                        updatePinned()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
            pinnedList.addView(row)
        }
    }

    private fun setUpRetention() {
        val group = findViewById<RadioGroup>(R.id.radio_retention)
        // Check the saved option before adding the listener, so restoring it doesn't count as a change.
        group.check(RETENTION_BUTTONS.getValue(Settings.retention(this)))
        group.setOnCheckedChangeListener { _, checkedId ->
            val retention = RETENTION_BUTTONS.entries.firstOrNull { it.value == checkedId }?.key
                ?: return@setOnCheckedChangeListener
            Settings.setRetention(this, retention)
            // A shorter period applies straight away; the job picks up the new check interval.
            PrintFiles.deleteExpired(this)
            CleanupJobService.sync(this)
            updateCacheState()
        }
    }

    private fun delete(file: File) {
        file.delete()
        Notifications.cancel(this, file.name)
        CleanupJobService.sync(this)
        updateCacheState()
    }

    private fun clearAll() {
        PrintFiles.clearAll(this)
        CleanupJobService.sync(this)
        updateCacheState()
    }

    /** Rebuilds the saved PDF rows, newest first: the way back to a PDF without its notification (FR-17). */
    private fun updateSaved(files: List<File>) {
        savedList.removeAllViews()
        val inflater = LayoutInflater.from(this)
        files.sortedByDescending { it.lastModified() }.forEach { file ->
            val row = inflater.inflate(R.layout.item_saved, savedList, false)
            row.findViewById<TextView>(R.id.text_saved_name).text = file.name
            // Same hand-off as the notification. No printer is passed, so Share opens the app list.
            row.findViewById<Button>(R.id.button_saved_share).setOnClickListener {
                startActivity(HandoffActivity.intent(this, file.name, HandoffActivity.MODE_SHARE))
            }
            row.findViewById<Button>(R.id.button_saved_open).setOnClickListener {
                startActivity(HandoffActivity.intent(this, file.name, HandoffActivity.MODE_OPEN))
            }
            row.findViewById<Button>(R.id.button_saved_delete).setOnClickListener { delete(file) }
            savedList.addView(row)
        }
    }

    private fun updateCacheState() {
        updateSaved(PrintFiles.files(this))
        val count = PrintFiles.files(this).size
        if (count == 0) {
            cacheSize.text = getString(R.string.cache_empty)
            clearAllButton.visibility = View.GONE
        } else {
            val size = Formatter.formatShortFileSize(this, PrintFiles.cacheSize(this))
            cacheSize.text = resources.getQuantityString(R.plurals.cache_summary, count, count, size)
            clearAllButton.visibility = View.VISIBLE
        }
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
            startActivity(Intent(SystemSettings.ACTION_PRINT_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(SystemSettings.ACTION_SETTINGS))
        }
    }

    private fun requestNotifications() {
        if (getSystemService(NotificationManager::class.java).areNotificationsEnabled()) {
            // The button shows only when printing can't notify. With the app's notifications on, the Print jobs
            // channel is what's off, and asking for the permission again would do nothing (#47).
            startActivity(Notifications.channelSettingsIntent(this))
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        } else {
            openNotificationSettings()
        }
    }

    private fun openNotificationSettings() {
        startActivity(
            Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(SystemSettings.EXTRA_APP_PACKAGE, packageName),
        )
    }

    private fun notificationsEnabled() = Notifications.canShow(this)

    private fun updateNotificationState() {
        val enabled = notificationsEnabled()
        notificationsButton.visibility = if (enabled) View.GONE else View.VISIBLE
        notificationsOn.visibility = if (enabled) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.text_notifications_off).visibility = if (enabled) View.GONE else View.VISIBLE
    }

    private companion object {
        const val REQUEST_NOTIFICATIONS = 1
        val RETENTION_BUTTONS = mapOf(
            Retention.ONE_HOUR to R.id.retention_1h,
            Retention.ONE_DAY to R.id.retention_24h,
            Retention.ONE_WEEK to R.id.retention_7d,
        )
    }
}
