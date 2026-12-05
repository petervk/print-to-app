package com.spaceklippe.printtoapp

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import java.io.File

/**
 * Invisible activity started from the notification. It hands the PDF to the share sheet
 * (or a PDF viewer) and closes straight away.
 */
class HandoffActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handOff()
        finish()
    }

    private fun handOff() {
        val name = intent.getStringExtra(EXTRA_FILE) ?: return
        val file = PrintFiles.resolve(this, name)?.let { unlessExpired(it) }
        if (file == null) {
            Notifications.cancel(this, name)
            toast(R.string.error_file_missing)
            return
        }
        val uri = PrintFiles.uri(this, file)

        when (intent.getStringExtra(EXTRA_MODE)) {
            MODE_OPEN -> {
                val view = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, MIME_PDF)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                launch(name, view, R.string.error_no_viewer)
            }
            else -> {
                val send = Intent(Intent.ACTION_SEND)
                    .setType(MIME_PDF)
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                send.clipData = ClipData.newRawUri(file.name, uri)
                val pinned = intent.getStringExtra(EXTRA_PRINTER)?.let { PrinterStore.get(this, it) }
                if (pinned != null && sendDirect(send, pinned)) {
                    Notifications.cancel(this, name)
                    return
                }
                // Print to App, or a pinned printer whose target is gone: the chooser still works (FR-11).
                launch(name, Intent.createChooser(send, getString(R.string.share_chooser_title, file.name)), R.string.error_open_failed)
            }
        }
    }

    /** The cleanup job can run late (#46): a file past its time is deleted here and reported as gone. */
    private fun unlessExpired(file: File): File? {
        if (!Settings.retention(this).isExpired(file.lastModified(), System.currentTimeMillis())) return file
        file.delete()
        CleanupJobService.sync(this)
        return null
    }

    /** The notification goes only once something has started, so a failed launch loses nothing (#44). */
    private fun launch(name: String, target: Intent, notFound: Int) {
        try {
            startActivity(target)
            Notifications.cancel(this, name)
        } catch (e: ActivityNotFoundException) {
            toast(notFound)
        } catch (e: SecurityException) {
            toast(R.string.error_open_failed)
        }
    }

    /** Sends straight to a pinned printer's app. False if it is no longer installed or won't take the PDF. */
    private fun sendDirect(send: Intent, pinned: PinnedPrinter): Boolean {
        if (!PrinterStore.isAvailable(this, pinned)) return false
        return try {
            startActivity(Intent(send).setComponent(pinned.component()))
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    private fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    companion object {
        const val MODE_SHARE = "share"
        const val MODE_OPEN = "open"
        private const val EXTRA_FILE = "file"
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_PRINTER = "printer"
        private const val MIME_PDF = "application/pdf"

        /** [printerId] is a pinned printer's ID (not its local ID); null for Print to App and Open. */
        fun intent(context: Context, fileName: String, mode: String, printerId: String? = null): Intent =
            Intent(context, HandoffActivity::class.java)
                .setData(Notifications.intentData(mode, fileName))
                .putExtra(EXTRA_FILE, fileName)
                .putExtra(EXTRA_MODE, mode)
                .apply { if (printerId != null) putExtra(EXTRA_PRINTER, printerId) }
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
