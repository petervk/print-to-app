package com.petervk.printtoshare

import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.print.PrintAttributes
import android.print.PrinterCapabilitiesInfo
import android.print.PrinterId
import android.print.PrinterInfo
import android.printservice.PrintJob
import android.printservice.PrintService
import android.printservice.PrinterDiscoverySession
import java.io.File
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * The print service. It publishes one virtual printer, "Share…". Each job arrives as a PDF,
 * which is copied to the app cache, after which a notification offers to share it.
 */
class ShareSpoolerService : PrintService() {

    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    override fun onCreatePrinterDiscoverySession(): PrinterDiscoverySession = SharePrinterSession()

    override fun onPrintJobQueued(job: PrintJob) {
        if (!job.isQueued) return
        job.start()

        val label = job.info.label
        val data: ParcelFileDescriptor? = job.document.data
        if (data == null) {
            job.fail(getString(R.string.error_print_failed))
            return
        }

        // Copy off the main thread; PrintJob methods must be called back on the main thread.
        io.execute {
            val result: Result<File> = runCatching {
                PrintFiles.deleteExpired(this)
                val file = PrintFiles.newFile(this)
                ParcelFileDescriptor.AutoCloseInputStream(data).use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                }
                file
            }
            // Make sure the cleanup job is running now that the cache has a file (FR-16).
            runCatching { CleanupJobService.sync(this) }
            main.post {
                if (job.isCancelled) {
                    result.getOrNull()?.delete()
                    return@post
                }
                result.fold(
                    onSuccess = { file ->
                        job.complete()
                        Notifications.showReady(this, file, label)
                    },
                    onFailure = { error ->
                        job.fail(error.message ?: getString(R.string.error_print_failed))
                    },
                )
            }
        }
    }

    override fun onRequestCancelPrintJob(job: PrintJob) {
        if (job.isQueued || job.isStarted || job.isBlocked) job.cancel()
    }

    override fun onDestroy() {
        io.shutdown()
        super.onDestroy()
    }

    private fun sharePrinter(): PrinterInfo {
        val id = generatePrinterId(PRINTER_SHARE)
        val letterDefault = Locale.getDefault().country in LETTER_COUNTRIES
        val capabilities = PrinterCapabilitiesInfo.Builder(id)
            .addMediaSize(PrintAttributes.MediaSize.NA_LETTER, letterDefault)
            .addMediaSize(PrintAttributes.MediaSize.ISO_A4, !letterDefault)
            .addResolution(PrintAttributes.Resolution("r300", "300 dpi", 300, 300), true)
            .setColorModes(
                PrintAttributes.COLOR_MODE_COLOR or PrintAttributes.COLOR_MODE_MONOCHROME,
                PrintAttributes.COLOR_MODE_COLOR,
            )
            // Zero minimum margins: apps that honour it print edge to edge.
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        return PrinterInfo.Builder(id, getString(R.string.printer_share), PrinterInfo.STATUS_IDLE)
            .setDescription(getString(R.string.printer_share_description))
            .setIconResourceId(R.drawable.ic_launcher)
            .setCapabilities(capabilities)
            .build()
    }

    private inner class SharePrinterSession : PrinterDiscoverySession() {
        override fun onStartPrinterDiscovery(priorityList: List<PrinterId>) {
            addPrinters(listOf(sharePrinter()))
        }

        override fun onStopPrinterDiscovery() = Unit

        override fun onValidatePrinters(printerIds: List<PrinterId>) {
            if (printerIds.isNotEmpty()) addPrinters(listOf(sharePrinter()))
        }

        override fun onStartPrinterStateTracking(printerId: PrinterId) {
            addPrinters(listOf(sharePrinter()))
        }

        override fun onStopPrinterStateTracking(printerId: PrinterId) = Unit

        override fun onDestroy() = Unit
    }

    private companion object {
        const val PRINTER_SHARE = "share"
        val LETTER_COUNTRIES = setOf("US", "CA", "MX", "PH", "CL", "CO", "VE", "PR")
    }
}
