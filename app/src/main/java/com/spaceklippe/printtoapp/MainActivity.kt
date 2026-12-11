package com.spaceklippe.printtoapp

import com.google.android.material.color.MaterialColors
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings as SystemSettings
import android.text.format.Formatter
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.PopupMenu
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Setup screen: enable the print service and allow notifications, quick printers, and Saved PDFs
 * as a count with Share all and Delete all (FR-15, FR-17). Retention lives in [SettingsActivity].
 */
class MainActivity : Activity() {

    private lateinit var notifications: NotificationSetup
    private lateinit var printButton: Button
    private lateinit var printOn: View
    private lateinit var printLink: Button
    private lateinit var cacheSize: TextView
    private lateinit var shareAllButton: Button
    private lateinit var clearAllButton: Button
    private lateinit var pinnedList: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        Notifications.ensureChannel(this)

        printButton = findViewById(R.id.button_print_settings)
        printOn = findViewById(R.id.text_print_on)
        printLink = findViewById(R.id.button_print_settings_small)
        printButton.setOnClickListener { openPrintSettings() }
        printLink.setOnClickListener { openPrintSettings() }
        notifications = NotificationSetup(this)

        pinnedList = findViewById(R.id.list_pinned)
        findViewById<Button>(R.id.button_add_printer).setOnClickListener {
            startActivity(Intent(this, AddPrinterActivity::class.java))
        }

        val toolbar = ScreenChrome.setUp(this, R.string.app_name, up = false)
        toolbar.inflateMenu(R.menu.menu_main)
        toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_settings -> startActivity(Intent(this, SettingsActivity::class.java))
                R.id.action_about -> startActivity(Intent(this, AboutActivity::class.java))
            }
            true
        }
        ScreenChrome.limitWidth(this, findViewById<View>(R.id.content_main))

        cacheSize = findViewById(R.id.text_cache_size)
        shareAllButton = findViewById(R.id.button_share_all)
        shareAllButton.setOnClickListener { shareAll() }
        clearAllButton = findViewById(R.id.button_clear_all)
        clearAllButton.setOnClickListener { confirmClearAll() }
    }

    override fun onResume() {
        super.onResume()
        // App open: run cleanup and make sure the scheduled job matches the cache (FR-16).
        PrintFiles.deleteExpired(this)
        CleanupJobService.sync(this)
        notifications.update()
        updatePrintService()
        updateCacheState()
        updatePinned()
    }

    /** "On" shows only when [PrintServiceStatus] is sure (#83); otherwise the big button stays. */
    private fun updatePrintService() {
        val on = PrintServiceStatus.isOn(this)
        printButton.visibility = if (on) View.GONE else View.VISIBLE
        printOn.visibility = if (on) View.VISIBLE else View.GONE
        printLink.visibility = if (on) View.VISIBLE else View.GONE
    }

    /** Rebuilds the pinned printer rows; a printer whose app is uninstalled or no longer takes PDFs is flagged (FR-3, #57). */
    private fun updatePinned() {
        pinnedList.removeAllViews()
        val printers = PrinterStore.all(this)
        if (printers.isEmpty()) {
            pinnedList.addView(
                TextView(this).apply {
                    text = getString(R.string.pinned_none)
                    setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, 0))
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
            // The layout's Print to App icon stays when the target app is gone (#90).
            Targets.icon(this, printer.component())?.let { row.findViewById<ImageView>(R.id.image_pinned_icon).setImageDrawable(it) }
            row.findViewById<TextView>(R.id.text_pinned_status).text = getString(
                when (PrinterStore.status(this, printer)) {
                    TargetStatus.AVAILABLE -> R.string.pinned_sends_to
                    TargetStatus.MISSING -> R.string.pinned_app_missing
                    TargetStatus.NOT_ACCEPTING -> R.string.pinned_app_refuses_pdf
                },
                printer.app,
            )
            // TalkBack reads the printer name with the action (#56).
            val menuButton = row.findViewById<View>(R.id.button_pinned_menu)
            menuButton.contentDescription = getString(R.string.button_pinned_menu_named, printer.name)
            menuButton.setOnClickListener { showPinnedMenu(menuButton, printer) }
            pinnedList.addView(row)
        }
    }

    private fun showPinnedMenu(anchor: View, printer: PinnedPrinter) {
        val popup = PopupMenu(this, anchor)
        popup.inflate(R.menu.menu_pinned)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_rename -> renamePrinter(printer)
                R.id.action_delete -> confirmDeletePrinter(printer)
            }
            true
        }
        popup.show()
    }

    private fun renamePrinter(printer: PinnedPrinter) {
        NameDialog.show(this, R.string.title_rename_printer, printer.name) { name ->
            PrinterStore.rename(this, printer.id, name)
            updatePinned()
        }
    }

    private fun confirmDeletePrinter(printer: PinnedPrinter) {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.title_delete_printer, printer.name))
            .setPositiveButton(R.string.button_delete) { _, _ ->
                PrinterStore.delete(this, printer.id)
                updatePinned()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** Delete all asks first (#40): there is no undo. */
    private fun confirmClearAll() {
        val count = PrintFiles.files(this).size
        if (count == 0) return
        val size = Formatter.formatShortFileSize(this, PrintFiles.cacheSize(this))
        AlertDialog.Builder(this)
            .setTitle(resources.getQuantityString(R.plurals.title_delete_all, count, count))
            .setMessage(resources.getQuantityString(R.plurals.delete_all_body, count, size))
            .setPositiveButton(R.string.button_delete) { _, _ -> clearAll() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun clearAll() {
        PrintFiles.clearAll(this)
        CleanupJobService.sync(this)
        updateCacheState()
    }

    /**
     * Share all (#81): every saved PDF, in print order, to one app picked from the share sheet. One PDF
     * goes as a plain send, since some apps take one file but not several. Files and notifications stay:
     * the user may still back out of the share sheet.
     */
    private fun shareAll() {
        PrintFiles.deleteExpired(this)
        val files = PrintFiles.files(this).sortedBy { it.lastModified() }
        if (files.isEmpty()) {
            updateCacheState()
            return
        }
        val uris = files.map { PrintFiles.uri(this, it) }
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList<Uri>(uris))
        }
        send.setType(MIME_PDF).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(files[0].name, uris[0]).apply {
            uris.drop(1).forEach { addItem(ClipData.Item(it)) }
        }
        try {
            startActivity(Intent.createChooser(send, getString(R.string.button_share_all)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.error_open_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun updateCacheState() {
        val count = PrintFiles.files(this).size
        val actions = if (count == 0) View.GONE else View.VISIBLE
        shareAllButton.visibility = actions
        clearAllButton.visibility = actions
        cacheSize.text = if (count == 0) {
            getString(R.string.cache_empty)
        } else {
            val size = Formatter.formatShortFileSize(this, PrintFiles.cacheSize(this))
            resources.getQuantityString(R.plurals.cache_summary, count, count, size)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        notifications.onPermissionResult(requestCode)
    }

    private fun openPrintSettings() {
        try {
            startActivity(Intent(SystemSettings.ACTION_PRINT_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(SystemSettings.ACTION_SETTINGS))
        }
    }

    private companion object {
        const val MIME_PDF = "application/pdf"
    }
}
