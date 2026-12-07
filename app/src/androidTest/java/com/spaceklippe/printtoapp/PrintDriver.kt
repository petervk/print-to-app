package com.spaceklippe.printtoapp

import android.Manifest
import android.app.Activity
import android.app.Instrumentation
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintJob
import android.print.PrintJobInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeoutException
import java.util.regex.Pattern

/**
 * Drives the real system print dialog and notification shade for the tier 4 tests (spec, Testing).
 * The app's own MainActivity calls PrintManager.print(), the dialog picks a printer and prints, and
 * the PDF lands in cache/prints through ShareSpoolerService as it would from Chrome.
 *
 * Emulator only: [setUp] refuses a real phone, since it clears the disabled print services list.
 */
class PrintDriver {
    val instrumentation: Instrumentation = InstrumentationRegistry.getInstrumentation()
    val device: UiDevice = UiDevice.getInstance(instrumentation)
    val context: Context = instrumentation.targetContext
    private val activities = mutableListOf<Activity>()
    private val monitors = mutableListOf<Instrumentation.ActivityMonitor>()
    private var diagnosed = false
    private var captures = 0
    /** The disabled print services list before [setUp] cleared it; "null" when it wasn't set. */
    private var savedDisabledServices: String? = null

    /** Saves diagnostics when a test fails, unless a timed-out step already did. */
    val diagnostics = object : TestWatcher() {
        override fun failed(e: Throwable, description: Description) {
            if (!diagnosed) captureDiagnostics("after-failure-${description.methodName}")
        }
    }

    /**
     * Saves a screenshot for the workflow to pull, and logs the print spooler's job state and the
     * UI tree. Called where a step times out, before tearDown closes the activity and with it the job.
     */
    fun captureDiagnostics(label: String) {
        diagnosed = true
        device.executeShellCommand("mkdir -p $OUTPUT_DIR")
        // Numbered, so a later capture with the same label doesn't overwrite this one.
        device.executeShellCommand("screencap -p $OUTPUT_DIR/${++captures}-$label.png")
        Log.i(TAG, "=== dumpsys print ($label)")
        device.executeShellCommand("dumpsys print").lines().forEach { Log.i(TAG, "print: $it") }
        Log.i(TAG, "=== UI tree ($label)")
        val tree = ByteArrayOutputStream().also { device.dumpWindowHierarchy(it) }.toString()
        tree.chunked(3000).forEach { Log.i(TAG, "ui: $it") }
    }

    fun setUp() {
        // These tests change system settings (print services, animation scales), so refuse to run on a real phone.
        assertTrue(
            "Tier 4 changes system settings: run it on an emulator only, never on a personal phone.",
            isEmulator(),
        )
        // Enable every print service (ours included) and allow notifications, as a user would.
        // The list is put back in tearDown (#66).
        savedDisabledServices = device.executeShellCommand("settings get secure $DISABLED_SERVICES").trim()
        device.executeShellCommand("settings delete secure $DISABLED_SERVICES")
        allowNotifications()
        PrintFiles.clearAll(context)
        device.pressHome()
    }

    fun tearDown() {
        monitors.forEach { instrumentation.removeMonitor(it) }
        device.pressBack()
        activities.forEach { it.finish() }
        allowNotifications()
        PrintFiles.clearAll(context)
        CleanupJobService.sync(context)
        restoreDisabledServices()
    }

    /**
     * Puts back the disabled print services list that [setUp] cleared. The notification permission
     * isn't revoked again: a revoke stops the app's process, which is this test's process, and
     * Gradle uninstalls the app after the run, which drops the grant anyway.
     */
    private fun restoreDisabledServices() {
        val saved = savedDisabledServices ?: return
        if (saved.isEmpty() || saved == "null") {
            device.executeShellCommand("settings delete secure $DISABLED_SERVICES")
        } else {
            // Component names joined by ':' have no spaces, so this needs no shell quoting.
            device.executeShellCommand("settings put secure $DISABLED_SERVICES $saved")
        }
    }

    private fun allowNotifications() {
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun isEmulator(): Boolean =
        Build.HARDWARE in setOf("ranchu", "goldfish") ||
            device.executeShellCommand("getprop ro.kernel.qemu").trim() == "1"

    /**
     * Prints a document of [pages] pages named [jobName] to [printer], as a user would from Chrome,
     * and returns the new PDF once it is complete in cache/prints.
     */
    fun print(jobName: String, printer: String = SHARE, pages: Int = 1): File {
        val before = PrintFiles.files(context).map { it.name }.toSet()
        startPrintAndConfirm(jobName, printer, pages)
        return waitForPdf(before)
    }

    /** Opens the print dialog from the app, picks [printer] and taps Print. Returns the job. */
    fun startPrintAndConfirm(jobName: String, printer: String = SHARE, pages: Int = 1): PrintJob {
        val job = startPrint(jobName, pages)
        Log.i(TAG, "print dialog requested for $jobName")
        choosePrinter(printer)
        Log.i(TAG, "$printer selected")
        // Let the dialog lay out the preview for the new printer before tapping print.
        waitFor(By.res(SPOOLER, "print_button").enabled(true), 30_000, "an enabled print button")
        tapPrint()
        return job
    }

    /** Opens the print dialog from the app for a one-page job, without choosing a printer. */
    fun openPrintDialog(jobName: String): PrintJob = startPrint(jobName, 1)

    private fun startPrint(jobName: String, pages: Int): PrintJob {
        // A fresh task each time: with NEW_TASK alone, a second print's intent goes to the first
        // print's MainActivity, still on top, and no new activity starts.
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val started = instrumentation.startActivitySync(intent)
        activities += started
        var job: PrintJob? = null
        instrumentation.runOnMainSync {
            job = started.getSystemService(PrintManager::class.java).print(jobName, TestDocument(started, jobName, pages), null)
        }
        return job!!
    }

    /** Waits until [job] reaches [state] (a PrintJobInfo state), as the spooler reports it to the app. */
    fun waitForJobState(job: PrintJob, state: Int, timeoutMs: Long, what: String) {
        val start = System.currentTimeMillis()
        var last = -1
        while (System.currentTimeMillis() - start < timeoutMs) {
            instrumentation.runOnMainSync { last = job.info.state }
            if (last == state) return
            Thread.sleep(250)
        }
        captureDiagnostics("job-state")
        fail("$what: the print job stayed in state $last, expected $state (PrintJobInfo.STATE_*)")
    }

    private fun choosePrinter(name: String) {
        val spinner = waitFor(By.res(SPOOLER, "destination_spinner"), 90_000, "the print dialog")
        if (spinner.hasObject(By.text(name))) return
        click(By.res(SPOOLER, "destination_spinner"), 30_000, "the printer list")
        if (device.wait(Until.hasObject(By.text(name)), 10_000)) {
            click(By.text(name), 10_000, "$name in the printer list")
        } else {
            // Not among the recent printers: go through "All printers…".
            click(By.text(Pattern.compile("All printers.*")), 5_000, "All printers")
            click(By.text(name), 30_000, "$name in All printers")
        }
        waitFor(By.res(SPOOLER, "destination_spinner").hasDescendant(By.text(name)), 15_000, "$name selected")
    }

    /**
     * Taps the print dialog's Print button. Once the dialog confirms a job it hides the button
     * (and then closes when the job is queued), so a vanished button means the tap landed.
     *
     * If the button is still showing after a tap, the tap was dropped; the test then clicks the
     * same button through accessibility. Each path is logged, so CI shows which one was needed.
     */
    private fun tapPrint() {
        waitFor(By.res(SPOOLER, "preview_page"), 60_000, "the print preview")
        device.waitForIdle()
        click(By.res(SPOOLER, "print_button").enabled(true), 30_000, "an enabled print button")
        approveServiceIfAsked()
        if (printConfirmed()) {
            Log.i(TAG, "print dialog confirmed the job after a tap")
            return
        }
        repeat(PRINT_TAP_ATTEMPTS) { attempt ->
            Log.w(TAG, "FALLBACK: print button still showing; accessibility click ${attempt + 1}")
            accessibilityClick("$SPOOLER:id/print_button")
            approveServiceIfAsked()
            if (printConfirmed()) {
                Log.i(TAG, "print dialog confirmed the job after accessibility click ${attempt + 1}")
                return
            }
        }
        captureDiagnostics("print-not-confirmed")
        fail("the print dialog didn't confirm the job after a tap and $PRINT_TAP_ATTEMPTS accessibility clicks")
    }

    /**
     * Until a print service is approved, the spooler asks "Use Print to App? Your document may pass
     * through one or more servers…" after Print is tapped, and holds the job in CREATED until OK is
     * tapped. The approval is lost when the app is reinstalled, so every fresh install (every CI run)
     * sees it; some Android versions (the local API 37 image) don't ask. Taps OK if the dialog shows.
     */
    private fun approveServiceIfAsked() {
        if (!device.wait(Until.hasObject(APPROVAL_TITLE), APPROVAL_WAIT_MS)) return
        Log.i(TAG, "APPROVAL: tapped OK on the print service warning")
        click(APPROVAL_OK, 5_000, "OK on the print service warning")
        device.wait(Until.gone(APPROVAL_TITLE), 10_000)
    }

    /**
     * True once the Print button is gone and no approval dialog is showing, checked twice to ride
     * out a momentarily stale UI tree. The approval dialog also hides the button, so the button
     * alone can't tell a confirmed job from one waiting on that dialog.
     */
    private fun printConfirmed(): Boolean {
        val gone = Until.gone(By.res(SPOOLER, "print_button"))
        if (!device.wait(gone, 15_000)) return false
        Thread.sleep(1_000)
        return device.wait(gone, 1_000) && !device.hasObject(APPROVAL_TITLE)
    }

    private fun accessibilityClick(resourceId: String): Boolean {
        val root = instrumentation.uiAutomation.rootInActiveWindow ?: return false
        val node = root.findAccessibilityNodeInfosByViewId(resourceId).firstOrNull() ?: return false
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    /** Waits for a PDF that isn't in [before] to appear, complete, in cache/prints. */
    private fun waitForPdf(before: Set<String>): File {
        val start = System.currentTimeMillis()
        var loggedSlow = false
        while (System.currentTimeMillis() - start < PDF_TIMEOUT_MS) {
            PrintFiles.files(context).firstOrNull { it.name !in before && it.length() > 0 }?.let {
                Log.i(TAG, "PDF arrived after ${System.currentTimeMillis() - start} ms")
                return it
            }
            // A passing run gets the PDF within a few seconds. Log the job state early, while the
            // spooler is still active: Android can freeze an idle spooler process, which hides
            // where a stalled job stopped by the time the timeout's diagnostics run.
            if (!loggedSlow && System.currentTimeMillis() - start > SLOW_PDF_MS) {
                loggedSlow = true
                Log.w(TAG, "SLOW: no PDF ${SLOW_PDF_MS / 1000} s after confirm")
                device.executeShellCommand("dumpsys print").lines().forEach { Log.i(TAG, "print-slow: $it") }
            }
            Thread.sleep(250)
        }
        captureDiagnostics("no-pdf")
        // Ask scripts/run-e2e.sh to take thread dumps while the job is still stalled, before
        // tearDown closes the activity and cancels it.
        device.executeShellCommand("mkdir -p $OUTPUT_DIR")
        device.executeShellCommand("touch $OUTPUT_DIR/stalled")
        Thread.sleep(20_000)
        fail("no PDF reached cache/prints within ${PDF_TIMEOUT_MS / 1000} s")
        error("unreachable")
    }

    /**
     * The "ready" notifications now showing, by tag: each is tagged with its file name. Android's own
     * group summary (tag ranker_group), added when the app has several notifications, is left out.
     */
    fun notificationTags(): List<String> =
        context.getSystemService(NotificationManager::class.java).activeNotifications
            .mapNotNull { it.tag }
            .filter { it.endsWith(".pdf") }

    /** Opens the shade and returns the notification row whose title is "[jobName] is ready". */
    fun findNotification(jobName: String): UiObject2 {
        device.openNotification()
        val title = By.text("$jobName is ready")
        waitFor(title, 20_000, "the ready notification for $jobName")
        return device.findObject(By.res(SYSTEM_UI, "expandableNotificationRow").hasDescendant(title))
            ?: waitFor(title, 5_000, "the ready notification for $jobName")
    }

    /**
     * Taps the [action] button (Share or Open) on [jobName]'s notification. The shade shows a
     * notification's actions only when it is expanded, so expand it first if they're hidden.
     * A swipe on the row to expand it is taken as a tap on its body, so use the row's expand button.
     */
    fun tapNotificationAction(jobName: String, action: String) {
        val title = By.text("$jobName is ready")
        val button = By.text(Pattern.compile(Pattern.quote(action), Pattern.CASE_INSENSITIVE)).clickable(true)
        val rowWithButton = By.res(SYSTEM_UI, "expandableNotificationRow").hasDescendant(title).hasDescendant(button)
        repeat(STALE_ATTEMPTS) { attempt ->
            try {
                val collapsed = findNotification(jobName)
                if (!device.hasObject(rowWithButton)) {
                    val expand = collapsed.findObject(By.res("android", "expand_button"))
                    if (expand != null) {
                        expand.click()
                        Log.i(TAG, "expanding $jobName's notification with its expand button")
                    } else {
                        Log.i(TAG, "expanding $jobName's notification through accessibility: ${expandNotification(jobName)}")
                    }
                }
                val row = device.wait(Until.findObject(rowWithButton), 5_000) ?: run {
                    captureDiagnostics("no-action")
                    error("No $action action on the notification for $jobName")
                }
                row.findObject(button).click()
                return
            } catch (e: StaleObjectException) {
                Log.w(TAG, "RETRY: $jobName's notification went stale (attempt ${attempt + 1})")
            }
        }
        fail("$jobName's notification kept going stale")
    }

    /** Expands [jobName]'s notification row in the open shade with the accessibility expand action. */
    private fun expandNotification(jobName: String): Boolean {
        val automation = instrumentation.uiAutomation
        val roots = automation.windows.mapNotNull { it.root }.ifEmpty { listOfNotNull(automation.rootInActiveWindow) }
        val row = roots.asSequence()
            .flatMap { it.findAccessibilityNodeInfosByViewId("$SYSTEM_UI:id/expandableNotificationRow").asSequence() }
            .firstOrNull { it.findAccessibilityNodeInfosByText("$jobName is ready").isNotEmpty() }
            ?: return false
        return row.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_EXPAND.id)
    }

    /** Swipes [jobName]'s notification away, as a user would. */
    fun dismissNotification(jobName: String) {
        repeat(STALE_ATTEMPTS) { attempt ->
            try {
                findNotification(jobName).swipe(Direction.RIGHT, 0.9f)
                if (device.wait(Until.gone(By.text("$jobName is ready")), 10_000)) {
                    device.pressBack()
                    return
                }
            } catch (e: StaleObjectException) {
                Log.w(TAG, "RETRY: $jobName's notification went stale (attempt ${attempt + 1})")
            }
        }
        captureDiagnostics("not-dismissed")
        fail("$jobName's notification didn't go away when swiped")
    }

    /** True if the system share sheet opens within [timeoutMs]. */
    fun shareSheetShown(timeoutMs: Long): Boolean = device.wait(Until.hasObject(SHARE_SHEET), timeoutMs)

    fun closeShareSheet() {
        device.pressBack()
        device.wait(Until.gone(SHARE_SHEET), 10_000)
    }

    /**
     * Catches PDF viewer launches (ACTION_VIEW of application/pdf) from the app without opening a
     * viewer, so Open can be checked on emulators that have no PDF app. Count them with `hits`.
     */
    fun blockPdfViewer(): Instrumentation.ActivityMonitor =
        instrumentation.addMonitor(IntentFilter(Intent.ACTION_VIEW, "application/pdf"), null, true).also { monitors += it }

    /** Waits until [monitor] has caught at least one launch. */
    fun waitForHit(monitor: Instrumentation.ActivityMonitor, timeoutMs: Long): Boolean {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            if (monitor.hits > 0) return true
            Thread.sleep(100)
        }
        return false
    }

    /** Runs [action] and returns true if a toast containing [text] shows within [timeoutMs]. */
    fun toastShown(text: String, timeoutMs: Long, action: () -> Unit): Boolean =
        try {
            instrumentation.uiAutomation.executeAndWaitForEvent(
                { action() },
                { event ->
                    event.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED &&
                        event.text.any { it?.contains(text) == true }
                },
                timeoutMs,
            )
            true
        } catch (e: TimeoutException) {
            false
        }

    /** Opens the app's setup screen, as a user tapping its icon would. */
    fun openApp(): Activity {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        return instrumentation.startActivitySync(intent).also { activities += it }
    }

    /**
     * Finds and clicks [selector]. The print dialog redraws its lists while printers are discovered,
     * so a found view can go stale before the click lands; find it again and retry, logging it.
     */
    fun click(selector: BySelector, timeoutMs: Long, what: String) {
        repeat(STALE_ATTEMPTS) { attempt ->
            try {
                waitFor(selector, timeoutMs, what).click()
                return
            } catch (e: StaleObjectException) {
                Log.w(TAG, "RETRY: $what went stale before the click (attempt ${attempt + 1})")
            }
        }
        captureDiagnostics("stale")
        fail("$what kept going stale; tried $STALE_ATTEMPTS times")
    }

    fun waitFor(selector: BySelector, timeoutMs: Long, what: String): UiObject2 =
        device.wait(Until.findObject(selector), timeoutMs) ?: run {
            captureDiagnostics("timeout")
            error("Timed out after $timeoutMs ms waiting for $what")
        }

    /** A document of [pages] pages, each with a line of text, laid out at whatever size the dialog picks. */
    private class TestDocument(
        private val context: Context,
        private val name: String,
        private val pages: Int,
    ) : PrintDocumentAdapter() {
        private var attributes: PrintAttributes? = null

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?,
        ) {
            Log.i(TAG, "adapter onLayout")
            attributes = newAttributes
            val info = PrintDocumentInfo.Builder("$name.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(pages)
                .build()
            callback.onLayoutFinished(info, newAttributes != oldAttributes)
        }

        override fun onWrite(
            pageRanges: Array<out PageRange>,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback,
        ) {
            Log.i(TAG, "adapter onWrite ${pageRanges.joinToString()}")
            val pdf = PrintedPdfDocument(context, attributes!!)
            try {
                val paint = Paint().apply { textSize = 14f }
                repeat(pages) { index ->
                    val page = pdf.startPage(index)
                    page.canvas.drawText("Print to App end-to-end test, page ${index + 1}", 72f, 72f, paint)
                    pdf.finishPage(page)
                }
                FileOutputStream(destination.fileDescriptor).use { pdf.writeTo(it) }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                Log.i(TAG, "adapter onWrite finished")
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            } finally {
                pdf.close()
            }
        }
    }

    companion object {
        const val TAG = "PrintToShareE2E"
        const val SPOOLER = "com.android.printspooler"
        const val SYSTEM_UI = "com.android.systemui"
        const val SHARE = "Print to App"
        const val OUTPUT_DIR = "/data/local/tmp/e2e"
        const val DISABLED_SERVICES = "disabled_print_services"
        const val PRINT_TAP_ATTEMPTS = 3
        const val STALE_ATTEMPTS = 3
        const val PDF_TIMEOUT_MS = 60_000L
        const val SLOW_PDF_MS = 8_000L
        const val APPROVAL_WAIT_MS = 10_000L
        val APPROVAL_TITLE: BySelector = By.pkg(SPOOLER).res("android", "alertTitle").textContains(SHARE)
        val APPROVAL_OK: BySelector = By.pkg(SPOOLER).res("android", "button1")
        val SHARE_SHEET: BySelector = By.pkg(Pattern.compile("com\\.android\\.intentresolver|android"))

        /** A print job's failed state, for [waitForJobState]. */
        const val FAILED = PrintJobInfo.STATE_FAILED
    }
}
