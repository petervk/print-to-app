package com.spaceklippe.printtoapp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.print.PrintAttributes
import android.print.PrinterCapabilitiesInfo
import android.print.PrinterId
import android.print.PrinterInfo
import android.printservice.CustomPrinterIconCallback
import android.printservice.PrintJob
import android.printservice.PrintService
import android.printservice.PrinterDiscoverySession
import java.io.File
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * The print service. It publishes the "Print to App" printer plus one printer per pinned target.
 * Each job arrives as a PDF, which is copied to the app cache, after which a notification
 * offers to share it (or, for a pinned printer, send it straight to its app).
 */
class ShareSpoolerService : PrintService() {

    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private companion object {
        /** Size of a quick printer's icon in the print dialog. */
        const val ICON_DP = 48
    }

    // Public (widened from protected) so Robolectric tests can open a session.
    public override fun onCreatePrinterDiscoverySession(): PrinterDiscoverySession = SharePrinterSession(::printers, ::printerIcon)

    override fun onConnected() {
        PrintServiceStatus.recordConnected(this)
    }

    override fun onPrintJobQueued(job: PrintJob) {
        if (!job.isQueued) return
        job.start()

        // Without a notification the user wouldn't know the PDF was saved, so say so instead (FR-18).
        if (!Notifications.canShow(this)) {
            job.fail(getString(R.string.error_notifications_off))
            return
        }

        val label = job.info.label
        val pinned = pinnedFor(job.info.printerId)
        val data: ParcelFileDescriptor? = job.document.data
        if (data == null) {
            job.fail(getString(R.string.error_print_failed))
            return
        }

        // Copy off the main thread; PrintJob methods must be called back on the main thread.
        io.execute {
            val result: Result<File> = runCatching {
                PrintFiles.deleteExpired(this)
                ParcelFileDescriptor.AutoCloseInputStream(data).use { input ->
                    PrintFiles.save(this, input, pinned?.app)
                }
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
                        // Delete all may have removed it since it was saved.
                        if (file.isFile) Notifications.showReady(this, file, label, pinned)
                    },
                    onFailure = { error ->
                        job.fail(getString(PrintFiles.failureMessage(error)))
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

    /** The printers the discovery session publishes: Print to App first, then the pinned printers. */
    internal fun printers(): List<PrinterInfo> = listOf(sharePrinter()) + PrinterStore.all(this).map(::pinnedPrinter)

    /**
     * The icon the print dialog shows for [printerId]: the target app's icon for a pinned printer whose
     * target is installed, else null, and the dialog keeps the Print to App icon (#90).
     */
    internal fun printerIcon(printerId: PrinterId): Icon? {
        val pinned = pinnedFor(printerId) ?: return null
        val drawable = Targets.icon(this, pinned.component()) ?: return null
        // A fixed-size bitmap: the spooler caches it, and adaptive icons draw their own mask.
        val size = (ICON_DP * resources.displayMetrics.density).toInt()
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        drawable.mutate().setBounds(0, 0, size, size)
        drawable.draw(Canvas(bitmap))
        return Icon.createWithBitmap(bitmap)
    }

    /** The pinned printer a job was sent to, or null for Print to App (and for a printer deleted since). */
    internal fun pinnedFor(printerId: PrinterId?): PinnedPrinter? =
        PinnedPrinter.idFromLocal(printerId?.localId)?.let { PrinterStore.get(this, it) }

    private fun capabilities(id: PrinterId): PrinterCapabilitiesInfo {
        val letterDefault = PrinterConfig.letterIsDefault(Locale.getDefault().country)
        return PrinterCapabilitiesInfo.Builder(id)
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
    }

    private fun sharePrinter(): PrinterInfo {
        val id = generatePrinterId(PrinterConfig.SHARE_ID)
        return PrinterInfo.Builder(id, getString(R.string.printer_share), PrinterInfo.STATUS_IDLE)
            .setDescription(getString(R.string.printer_share_description))
            .setIconResourceId(R.drawable.ic_launcher)
            .setCapabilities(capabilities(id))
            .build()
    }

    /** A pinned printer; shown as unavailable while its target app is uninstalled or no longer takes PDFs (FR-3, #57). */
    private fun pinnedPrinter(pinned: PinnedPrinter): PrinterInfo {
        val id = generatePrinterId(pinned.localId)
        val status = PrinterStore.status(this, pinned)
        return PrinterInfo.Builder(
            id,
            pinned.name,
            if (status == TargetStatus.AVAILABLE) PrinterInfo.STATUS_IDLE else PrinterInfo.STATUS_UNAVAILABLE,
        )
            .setDescription(
                getString(
                    when (status) {
                        TargetStatus.AVAILABLE -> R.string.printer_pinned_description
                        TargetStatus.MISSING -> R.string.printer_unavailable_description
                        TargetStatus.NOT_ACCEPTING -> R.string.printer_refuses_pdf_description
                    },
                    pinned.app,
                ),
            )
            // The target app's icon (#90); the Print to App icon stays as the fallback while the app is gone.
            .setIconResourceId(R.drawable.ic_launcher)
            .setHasCustomPrinterIcon(status != TargetStatus.MISSING)
            .setCapabilities(capabilities(id))
            .build()
    }

    /** Publishes [printers] whenever the print dialog starts discovery, validates or tracks a printer. */
    internal class SharePrinterSession(
        private val printers: () -> List<PrinterInfo>,
        private val icon: (PrinterId) -> Icon?,
    ) : PrinterDiscoverySession() {
        /** Seam for tests: the framework's addPrinters needs a live connection to the print spooler. */
        internal var publish: (List<PrinterInfo>) -> Unit = { addPrinters(it) }
        internal var unpublish: (List<PrinterId>) -> Unit = { removePrinters(it) }

        override fun onStartPrinterDiscovery(priorityList: List<PrinterId>) {
            // The priority list holds the dialog's recent printers, which can include one deleted since (#64).
            publishDroppingDeleted(priorityList)
        }

        override fun onStopPrinterDiscovery() = Unit

        override fun onValidatePrinters(printerIds: List<PrinterId>) {
            if (printerIds.isEmpty()) return
            publishDroppingDeleted(printerIds)
        }

        override fun onStartPrinterStateTracking(printerId: PrinterId) {
            publishDroppingDeleted(listOf(printerId))
        }

        /** Publishes the current printers, first removing any of [known] that were deleted since the dialog saw them. */
        private fun publishDroppingDeleted(known: List<PrinterId>) {
            val current = printers()
            val gone = known.filter { id -> current.none { it.id == id } }
            if (gone.isNotEmpty()) unpublish(gone)
            publish(current)
        }

        override fun onStopPrinterStateTracking(printerId: PrinterId) = Unit

        /** Asked once per printer that set a custom icon; the spooler caches the answer (#90). */
        override fun onRequestCustomPrinterIcon(
            printerId: PrinterId,
            cancellationSignal: CancellationSignal,
            callback: CustomPrinterIconCallback,
        ) {
            callback.onCustomPrinterIconLoaded(icon(printerId))
        }

        override fun onDestroy() = Unit
    }
}
