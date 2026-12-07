package com.spaceklippe.printtoapp

import android.content.Intent
import android.util.Log
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * The device checklist in docs/TESTING.md, automated where an emulator can do it (#85). Each test
 * names the checklist steps it covers. They print through the real print dialog with [PrintDriver],
 * then check what a user would see: notifications, the share sheet, the setup screen, and the
 * files in cache/prints (read directly, since the test runs in the app's process; no run-as).
 *
 * Emulator only, like [PrintToShareEndToEndTest]. Every setting a test changes is restored in tearDown.
 */
class DeviceChecklistTest {
    private val driver = PrintDriver()
    private val context = driver.context
    private val retention = Settings.retention(context)

    @get:Rule
    val diagnostics = driver.diagnostics

    @Before
    fun setUp() {
        driver.setUp()
        // Every expiry check below assumes the default 24 hours.
        Settings.setRetention(context, Retention.ONE_DAY)
    }

    @After
    fun tearDown() {
        restoreChannel()
        driver.tearDown()
        Settings.setRetention(context, retention)
    }

    /** Printing and hand-off 1; Safe saving 1: each print gets its own PDF and notification, and no .part file is left. */
    @Test
    fun eachPrintGetsItsOwnPdfAndNotification() {
        val long = driver.print("checklist-long", pages = 30)
        val short = driver.print("checklist-short")

        assertEquals(setOf(long.name, short.name), listing().toSet())
        waitUntil("both notifications show, tagged with their files", 10_000) {
            driver.notificationTags().toSet() == setOf(long.name, short.name)
        }
        driver.findNotification("checklist-long")
        driver.findNotification("checklist-short")
        driver.device.pressBack()
    }

    /** Printing and hand-off 3: Open hands the PDF to a viewer and clears the notification. */
    @Test
    fun openHandsThePdfToAViewer() {
        val pdf = driver.print(JOB)
        val viewer = driver.blockPdfViewer()

        driver.tapNotificationAction(JOB, "Open")

        assertTrue("Open should start a PDF viewer", driver.waitForHit(viewer, 10_000))
        waitUntil("the notification goes once the viewer starts", 10_000) { pdf.name !in driver.notificationTags() }
        assertTrue("Open keeps the file", pdf.exists())
    }

    /** Printing and hand-off 4: swiping the notification away deletes its PDF. */
    @Test
    fun swipingTheNotificationAwayDeletesThePdf() {
        val pdf = driver.print(JOB)

        driver.dismissNotification(JOB)

        waitUntil("${pdf.name} is deleted", 10_000) { !pdf.exists() }
        assertEquals(emptyList<String>(), listing())
    }

    /**
     * Cleanup and settings 8: a PDF past its time, which the cleanup job hasn't reached yet, is deleted
     * when its notification is tapped, and the user is told. Checked for Share, then for Open.
     */
    @Test
    fun anExpiredPdfIsDeletedWhenItsNotificationIsTapped() {
        listOf("Share", "Open").forEach { action ->
            val job = "checklist-late-${action.lowercase()}"
            val pdf = driver.print(job)
            assertTrue(pdf.setLastModified(AGED))
            val viewer = driver.blockPdfViewer()

            val toast = driver.toastShown("That PDF was deleted. Print it again.", 15_000) {
                driver.tapNotificationAction(job, action)
            }

            assertTrue("$action on an expired PDF should say it was deleted", toast)
            assertFalse("$action on an expired PDF must not open the share sheet", driver.shareSheetShown(3_000))
            assertEquals("$action on an expired PDF must not open a viewer", 0, viewer.hits)
            assertFalse("${pdf.name} should be deleted", pdf.exists())
            waitUntil("$job's notification goes", 10_000) { pdf.name !in driver.notificationTags() }
        }
    }

    /** Safe saving 2: a .part file left by a save that died is removed when the app opens. */
    @Test
    fun anOrphanedPartFileIsRemovedWhenTheAppOpens() {
        val orphan = File(PrintFiles.dir(context), "orphan.pdf.part").apply { writeText("half a PDF") }

        driver.openApp()
        scrollTo(By.text("No PDFs saved."), "the empty Saved PDFs section")

        assertFalse("the orphaned .part file should be gone", orphan.exists())
    }

    /**
     * Recovery and notifications off 1: after backing out of the share sheet, the PDF is listed under
     * Saved PDFs, where Share and Open work and Delete removes it.
     */
    @Test
    fun savedPdfsKeepsAPdfAfterTheShareSheetIsClosed() {
        val pdf = driver.print(JOB)
        driver.tapNotificationAction(JOB, "Share")
        assertTrue("the share sheet should open", driver.shareSheetShown(20_000))
        driver.closeShareSheet()

        driver.openApp()
        scrollTo(By.text(pdf.name), "${pdf.name} under Saved PDFs")

        driver.click(appButton("button_saved_share"), 5_000, "Share on the saved PDF")
        assertTrue("Share under Saved PDFs should open the share sheet", driver.shareSheetShown(20_000))
        driver.closeShareSheet()

        val viewer = driver.blockPdfViewer()
        tapOnSetupScreen(appButton("button_saved_open"), "Open on the saved PDF")
        assertTrue("Open under Saved PDFs should start a PDF viewer", driver.waitForHit(viewer, 10_000))

        tapOnSetupScreen(appButton("button_saved_delete"), "Delete on the saved PDF")
        assertTrue("Delete should remove the row", driver.device.wait(Until.gone(By.text(pdf.name)), 10_000))
        assertFalse("Delete should delete ${pdf.name}", pdf.exists())
    }

    /**
     * Recovery and notifications off 3 and 5: with the Print jobs channel turned off, the print job
     * fails with the notifications message and no PDF is saved. Turning off the whole app's
     * notifications (step 3) means revoking POST_NOTIFICATIONS, which stops the app's process and with
     * it this test, so that step stays manual; both take the same path in the app (Notifications.canShow).
     */
    @Test
    fun printingFailsWithThePrintJobsChannelOff() {
        Notifications.ensureChannel(context)
        setChannelSwitch(on = false)
        assertFalse("the Print jobs channel should be off", Notifications.canShow(context))

        val job = driver.startPrintAndConfirm("checklist-off")

        driver.waitForJobState(job, PrintDriver.FAILED, 30_000, "printing with the Print jobs channel off")
        val spooler = driver.device.executeShellCommand("dumpsys print")
        Log.i(PrintDriver.TAG, "channel off: dumpsys print\n$spooler")
        assertTrue(
            "the failed job should carry the notifications message",
            spooler.contains("Turn on notifications for Print to App, then print again."),
        )
        assertEquals(emptyList<String>(), listing())
    }

    /**
     * Flips the Print jobs channel in the system's channel settings, as a user would. The channel's
     * switch is the topmost one on that screen.
     */
    private fun setChannelSwitch(on: Boolean) {
        context.startActivity(Notifications.channelSettingsIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val switch = By.checkable(true)
        driver.waitFor(switch, 10_000, "the Print jobs channel settings")
        val top = driver.device.findObjects(switch).minBy { it.visibleBounds.top }
        if (top.isChecked != on) top.click()
        waitUntil("the Print jobs channel is ${if (on) "on" else "off"}", 10_000) { Notifications.canShow(context) == on }
        driver.device.pressBack()
    }

    /** Turns the channel back on if a test turned it off. Uninstalling the app after the run also resets it. */
    private fun restoreChannel() {
        if (Notifications.canShow(context)) return
        runCatching { setChannelSwitch(on = true) }.onFailure { Log.w(PrintDriver.TAG, "couldn't turn the Print jobs channel back on", it) }
    }

    /** The files in cache/prints, .part files included. */
    private fun listing(): List<String> = PrintFiles.dir(context).list()?.sorted() ?: emptyList()

    private fun appButton(id: String): BySelector = By.res(context.packageName, id)

    /** Scrolls the setup screen until [selector] is on screen. */
    private fun scrollTo(selector: BySelector, what: String) =
        driver.device.wait(Until.findObject(selector), 2_000)
            ?: driver.device.findObject(By.scrollable(true))?.scrollUntil(Direction.DOWN, Until.findObject(selector))
            ?: driver.waitFor(selector, 5_000, what)

    /**
     * Scrolls to [selector] and taps it. The setup screen rebuilds its lists in onResume, so a button
     * found just as the screen comes back can go stale before the tap; find it again and retry.
     */
    private fun tapOnSetupScreen(selector: BySelector, what: String) {
        repeat(STALE_ATTEMPTS) { attempt ->
            try {
                scrollTo(selector, what).click()
                return
            } catch (e: StaleObjectException) {
                Log.w(PrintDriver.TAG, "RETRY: $what went stale before the tap (attempt ${attempt + 1})")
            }
        }
        driver.captureDiagnostics("stale")
        throw AssertionError("$what kept going stale; tried $STALE_ATTEMPTS times")
    }

    private fun waitUntil(what: String, timeoutMs: Long, condition: () -> Boolean) {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            if (condition()) return
            Thread.sleep(200)
        }
        driver.captureDiagnostics("wait-until")
        throw AssertionError("Timed out after $timeoutMs ms waiting until $what")
    }

    private companion object {
        const val JOB = "checklist"
        const val STALE_ATTEMPTS = 3
        /** Jan 1, 2020: long past any retention period. */
        const val AGED = 1_577_836_800_000L
    }
}
