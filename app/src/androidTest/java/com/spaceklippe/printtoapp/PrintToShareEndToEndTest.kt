package com.spaceklippe.printtoapp

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.regex.Pattern

/**
 * Tier 4 (spec, Testing): prints through the real system print dialog on an emulator.
 * The app's own MainActivity calls PrintManager.print() with a one-page document, UI Automator
 * picks the Print to App printer and taps print, then the test checks that the PDF reached
 * cache/prints, that the "ready" notification appears, and that tapping Share opens the chooser.
 *
 * Runs from .github/workflows/e2e.yml by hand for now (not on PRs, not scheduled): see docs/TESTING.md, "Tier 4 status".
 */
class PrintToShareEndToEndTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context: Context = instrumentation.targetContext
    private var activity: Activity? = null

    private var diagnosed = false

    @get:Rule
    val diagnostics = object : TestWatcher() {
        override fun failed(e: Throwable, description: Description) {
            if (!diagnosed) captureDiagnostics("after-failure")
        }
    }

    /**
     * Saves a screenshot for the workflow to pull, and logs the print spooler's job state and the
     * UI tree. Called where a step times out, before tearDown closes the activity and with it the job.
     */
    private fun captureDiagnostics(label: String) {
        diagnosed = true
        device.executeShellCommand("mkdir -p $OUTPUT_DIR")
        device.executeShellCommand("screencap -p $OUTPUT_DIR/$label.png")
        Log.i(TAG, "=== dumpsys print ($label)")
        device.executeShellCommand("dumpsys print").lines().forEach { Log.i(TAG, "print: $it") }
        Log.i(TAG, "=== UI tree ($label)")
        val tree = ByteArrayOutputStream().also { device.dumpWindowHierarchy(it) }.toString()
        tree.chunked(3000).forEach { Log.i(TAG, "ui: $it") }
    }

    @Before
    fun setUp() {
        // This test changes system settings (print services, animation scales), so refuse to run on a real phone.
        assertTrue(
            "Tier 4 changes system settings: run it on an emulator only, never on a personal phone.",
            isEmulator(),
        )
        // Enable every print service (ours included) and allow notifications, as a user would.
        device.executeShellCommand("settings delete secure disabled_print_services")
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        PrintFiles.clearAll(context)
        device.pressHome()
    }

    private fun isEmulator(): Boolean =
        Build.HARDWARE in setOf("ranchu", "goldfish") ||
            device.executeShellCommand("getprop ro.kernel.qemu").trim() == "1"

    @After
    fun tearDown() {
        device.pressBack()
        activity?.finish()
        PrintFiles.clearAll(context)
        CleanupJobService.sync(context)
    }

    @Test
    fun printToShareSavesPdfNotifiesAndOpensChooser() {
        startPrint()
        Log.i(TAG, "print dialog requested")
        choosePrinter(SHARE)
        Log.i(TAG, "$SHARE selected")
        // Let the dialog lay out the preview for the new printer before tapping print.
        waitFor(By.res(SPOOLER, "print_button").enabled(true), 30_000, "an enabled print button")
        tapPrint()

        val pdf = waitForPdf()
        assertTrue("${pdf.name} should look like a PDF", pdf.readBytes().copyOfRange(0, 5).decodeToString() == "%PDF-")
        assertTrue(pdf.name, pdf.name.matches(Regex("""\d{4}-\d{2}-\d{2}-\d{6}-print-to-app\.pdf""")))
        assertEquals(listOf(pdf), PrintFiles.files(context))

        device.openNotification()
        val title = waitFor(By.text("$JOB_NAME is ready"), 20_000, "the ready notification")
        // The notification's Share action and its body both open the chooser; prefer the action.
        val shareAction = By.text(Pattern.compile("Share", Pattern.CASE_INSENSITIVE)).clickable(true)
        if (device.hasObject(shareAction)) click(shareAction, 5_000, "the Share action") else title.click()

        waitFor(By.pkg(Pattern.compile("com\\.android\\.intentresolver|android")), 20_000, "the share sheet")
        assertTrue("the file stays until the notification is dismissed or it expires", pdf.exists())
    }

    private fun startPrint() {
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val started = instrumentation.startActivitySync(intent)
        activity = started
        instrumentation.runOnMainSync {
            started.getSystemService(PrintManager::class.java).print(JOB_NAME, OnePageAdapter(started), null)
        }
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

    private fun waitForPdf(): File {
        val start = System.currentTimeMillis()
        var loggedSlow = false
        while (System.currentTimeMillis() - start < PDF_TIMEOUT_MS) {
            PrintFiles.files(context).firstOrNull { it.length() > 0 }?.let {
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
     * Finds and clicks [selector]. The print dialog redraws its lists while printers are discovered,
     * so a found view can go stale before the click lands; find it again and retry, logging it.
     */
    private fun click(selector: BySelector, timeoutMs: Long, what: String) {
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

    private fun waitFor(selector: BySelector, timeoutMs: Long, what: String): UiObject2 =
        device.wait(Until.findObject(selector), timeoutMs) ?: run {
            captureDiagnostics("timeout")
            error("Timed out after $timeoutMs ms waiting for $what")
        }

    /** A one-page document with a line of text, laid out at whatever size the dialog picks. */
    private class OnePageAdapter(private val context: Context) : PrintDocumentAdapter() {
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
            val info = PrintDocumentInfo.Builder("$JOB_NAME.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(1)
                .build()
            callback.onLayoutFinished(info, newAttributes != oldAttributes)
        }

        override fun onWrite(
            pages: Array<out PageRange>,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback,
        ) {
            Log.i(TAG, "adapter onWrite ${pages.joinToString()}")
            val pdf = PrintedPdfDocument(context, attributes!!)
            try {
                val page = pdf.startPage(0)
                page.canvas.drawText("Print to Share end-to-end test", 72f, 72f, Paint().apply { textSize = 14f })
                pdf.finishPage(page)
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

    private companion object {
        const val TAG = "PrintToShareE2E"
        const val SPOOLER = "com.android.printspooler"
        const val SHARE = "Print to App"
        const val JOB_NAME = "e2e-test"
        const val OUTPUT_DIR = "/data/local/tmp/e2e"
        const val PRINT_TAP_ATTEMPTS = 3
        const val STALE_ATTEMPTS = 3
        const val PDF_TIMEOUT_MS = 60_000L
        const val SLOW_PDF_MS = 8_000L
        const val APPROVAL_WAIT_MS = 10_000L
        val APPROVAL_TITLE: BySelector = By.pkg(SPOOLER).res("android", "alertTitle").textContains(SHARE)
        val APPROVAL_OK: BySelector = By.pkg(SPOOLER).res("android", "button1")
    }
}
