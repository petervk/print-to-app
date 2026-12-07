package com.spaceklippe.printtoapp

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Tier 4 (spec, Testing): prints through the real system print dialog on an emulator.
 * The app's own MainActivity calls PrintManager.print() with a one-page document, UI Automator
 * picks the Print to App printer and taps print, then the test checks that the PDF reached
 * cache/prints, that the "ready" notification appears, and that tapping Share opens the chooser.
 *
 * Runs from .github/workflows/e2e.yml nightly and by hand: see docs/TESTING.md, "Tier 4 status".
 * [DeviceChecklistTest] covers the device checklist steps that build on this flow.
 */
class PrintToShareEndToEndTest {
    private val driver = PrintDriver()

    @get:Rule
    val diagnostics = driver.diagnostics

    @Before
    fun setUp() = driver.setUp()

    @After
    fun tearDown() = driver.tearDown()

    @Test
    fun printToShareSavesPdfNotifiesAndOpensChooser() {
        val pdf = driver.print(JOB_NAME)
        assertTrue("${pdf.name} should look like a PDF", pdf.readBytes().copyOfRange(0, 5).decodeToString() == "%PDF-")
        assertTrue(pdf.name, pdf.name.matches(Regex("""\d{4}-\d{2}-\d{2}-\d{6}-print-to-app\.pdf""")))
        assertEquals(listOf(pdf), PrintFiles.files(driver.context))

        driver.tapNotificationAction(JOB_NAME, "Share")
        assertTrue("the share sheet should open", driver.shareSheetShown(20_000))
        assertTrue("the file stays until the notification is dismissed or it expires", pdf.exists())
    }

    private companion object {
        const val JOB_NAME = "e2e-test"
    }
}
