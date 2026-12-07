package com.spaceklippe.printtoapp

import android.print.PrintAttributes
import android.print.PrinterId
import android.print.PrinterInfo
import org.junit.After
import android.graphics.drawable.Icon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.util.ReflectionHelpers
import java.util.Locale

/** FR-1 to FR-6: the discovery session publishes Print to App and the pinned printers with the right capabilities. */
@RunWith(RobolectricTestRunner::class)
class DiscoverySessionTest {
    private val defaultLocale = Locale.getDefault()
    private lateinit var service: ShareSpoolerService
    private lateinit var session: ShareSpoolerService.SharePrinterSession
    private val published = mutableListOf<List<PrinterInfo>>()
    private val removed = mutableListOf<List<PrinterId>>()

    @Before
    fun setUp() {
        service = Robolectric.buildService(ShareSpoolerService::class.java).create().get()
        session = service.onCreatePrinterDiscoverySession() as ShareSpoolerService.SharePrinterSession
        session.publish = { published += it }
        session.unpublish = { removed += it }
    }

    @After
    fun restoreLocale() = Locale.setDefault(defaultLocale)

    private fun shareId(): PrinterId = service.printers().first().id

    @Test
    fun discoveryPublishesShareOnly() {
        session.onStartPrinterDiscovery(emptyList())

        val printer = published.single().single()
        assertEquals(PrinterConfig.SHARE_ID, printer.id.localId)
        assertEquals("Print to App", printer.name)
        assertEquals(PrinterInfo.STATUS_IDLE, printer.status)
    }

    @Test
    fun validateAndTrackingRepublish() {
        session.onValidatePrinters(emptyList())
        assertTrue("nothing to validate, nothing published", published.isEmpty())

        session.onValidatePrinters(listOf(shareId()))
        session.onStartPrinterStateTracking(shareId())
        assertEquals(2, published.size)
        published.forEach { assertEquals(PrinterConfig.SHARE_ID, it.single().id.localId) }
    }

    @Test
    fun capabilities() {
        Locale.setDefault(Locale.CANADA)
        val caps = service.printers().single().capabilities!!

        assertEquals(
            listOf(PrintAttributes.MediaSize.NA_LETTER.id, PrintAttributes.MediaSize.ISO_A4.id),
            caps.mediaSizes.map { it.id },
        )
        val resolution = caps.resolutions.single()
        assertEquals(300, resolution.horizontalDpi)
        assertEquals(300, resolution.verticalDpi)
        assertEquals(
            PrintAttributes.COLOR_MODE_COLOR or PrintAttributes.COLOR_MODE_MONOCHROME,
            caps.colorModes,
        )
        assertEquals(PrintAttributes.COLOR_MODE_COLOR, caps.defaults.colorMode)
        assertEquals(PrintAttributes.Margins.NO_MARGINS, caps.minMargins)
    }

    @Test
    fun letterIsDefaultInNorthAmerica() {
        Locale.setDefault(Locale.US)
        assertEquals(PrintAttributes.MediaSize.NA_LETTER.id, service.printers().single().capabilities!!.defaults.mediaSize!!.id)
    }

    @Test
    fun a4IsDefaultElsewhere() {
        Locale.setDefault(Locale.UK)
        assertEquals(PrintAttributes.MediaSize.ISO_A4.id, service.printers().single().capabilities!!.defaults.mediaSize!!.id)
    }

    private fun pin(name: String = "Claude", pkg: String = "com.example.claude"): PinnedPrinter {
        TestPrints.installShareTarget(pkg, name)
        return PrinterStore.add(TestPrints.context, name, TestPrints.target(pkg))
    }

    @Test
    fun pinnedPrintersFollowShareWithTheirOwnIds() {
        val claude = pin("Claude", "com.example.claude")
        val drive = pin("Drive", "com.example.drive")
        session.onStartPrinterDiscovery(emptyList())

        val printers = published.single()
        assertEquals(listOf("Print to App", "Claude", "Drive"), printers.map { it.name })
        assertEquals(listOf(PrinterConfig.SHARE_ID, claude.localId, drive.localId), printers.map { it.id.localId })
        assertTrue(printers.all { it.status == PrinterInfo.STATUS_IDLE })
        assertEquals("Send straight to Claude", printers[1].description)
    }

    @Test
    fun pinnedPrintersHaveTheSameCapabilitiesAsShare() {
        Locale.setDefault(Locale.US)
        pin()
        val (share, pinned) = service.printers()

        assertEquals(share.capabilities!!.mediaSizes.map { it.id }, pinned.capabilities!!.mediaSizes.map { it.id })
        assertEquals(share.capabilities!!.defaults.mediaSize!!.id, pinned.capabilities!!.defaults.mediaSize!!.id)
        assertEquals(PrintAttributes.Margins.NO_MARGINS, pinned.capabilities!!.minMargins)
    }

    @Test
    fun renamedPrinterKeepsItsId() {
        val claude = pin()
        PrinterStore.rename(TestPrints.context, claude.id, "Work Claude")

        val pinned = service.printers()[1]
        assertEquals("Work Claude", pinned.name)
        assertEquals(claude.localId, pinned.id.localId)
    }

    @Test
    fun uninstalledTargetIsPublishedAsUnavailable() {
        pin(pkg = "com.example.claude")
        TestPrints.uninstall("com.example.claude")

        val pinned = service.printers()[1]
        assertEquals(PrinterInfo.STATUS_UNAVAILABLE, pinned.status)
        assertEquals("Claude is not on this phone", pinned.description)
        assertEquals("Print to App stays available", PrinterInfo.STATUS_IDLE, service.printers()[0].status)
    }

    /** #57 */
    @Test
    fun targetThatStoppedTakingPdfsIsPublishedAsUnavailable() {
        val claude = pin(pkg = "com.example.claude")
        TestPrints.dropPdfFilter(claude.component())

        val pinned = service.printers()[1]
        assertEquals(PrinterInfo.STATUS_UNAVAILABLE, pinned.status)
        assertEquals("Claude no longer takes PDFs", pinned.description)
    }

    /** Hidden getter: the spooler reads it to decide whether to ask for a custom icon. */
    private fun PrinterInfo.hasCustomIcon(): Boolean = ReflectionHelpers.callInstanceMethod(this, "getHasCustomPrinterIcon")

    /** #90: each quick printer shows its target app's icon; Print to App keeps its own. */
    @Test
    fun pinnedPrinterShowsItsAppsIcon() {
        pin()
        val (share, pinned) = service.printers()

        assertFalse("Print to App keeps the app's icon", share.hasCustomIcon())
        assertTrue(pinned.hasCustomIcon())
        assertNull(service.printerIcon(share.id))
        val icon = service.printerIcon(pinned.id)
        assertNotNull(icon)
        assertEquals(Icon.TYPE_BITMAP, icon!!.type)
    }

    /** #90: an uninstalled target falls back to the Print to App icon. */
    @Test
    fun uninstalledTargetKeepsTheAppIcon() {
        pin(pkg = "com.example.claude")
        TestPrints.uninstall("com.example.claude")
        val pinned = service.printers()[1]

        assertFalse(pinned.hasCustomIcon())
        assertNull(service.printerIcon(pinned.id))
    }

    @Test
    fun validatingADeletedPrinterRemovesItFromTheDialog() {
        val claude = pin()
        val staleId = service.generatePrinterId(claude.localId)
        PrinterStore.delete(TestPrints.context, claude.id)

        session.onValidatePrinters(listOf(shareId(), staleId))

        assertEquals(listOf(staleId), removed.single())
        assertEquals(listOf(PrinterConfig.SHARE_ID), published.single().map { it.id.localId })
    }

    @Test
    fun validatingExistingPrintersRemovesNothing() {
        val claude = pin()
        session.onValidatePrinters(listOf(shareId(), service.generatePrinterId(claude.localId)))
        assertTrue(removed.isEmpty())
    }

    @Test
    fun discoveryRemovesADeletedPrinterTheDialogRemembers() {
        val claude = pin()
        val staleId = service.generatePrinterId(claude.localId)
        PrinterStore.delete(TestPrints.context, claude.id)

        session.onStartPrinterDiscovery(listOf(staleId))

        assertEquals(listOf(staleId), removed.single())
        assertEquals(listOf(PrinterConfig.SHARE_ID), published.single().map { it.id.localId })
    }

    @Test
    fun trackingADeletedPrinterRemovesIt() {
        val claude = pin()
        val staleId = service.generatePrinterId(claude.localId)
        PrinterStore.delete(TestPrints.context, claude.id)

        session.onStartPrinterStateTracking(staleId)

        assertEquals(listOf(staleId), removed.single())
    }

    @Test
    fun discoveryAndTrackingOfExistingPrintersRemoveNothing() {
        val claude = pin()
        val id = service.generatePrinterId(claude.localId)
        session.onStartPrinterDiscovery(listOf(shareId(), id))
        session.onStartPrinterStateTracking(id)
        assertTrue(removed.isEmpty())
    }

    @Test
    fun pinnedForFindsThePrinterAJobWasSentTo() {
        val claude = pin()

        assertEquals(claude, service.pinnedFor(service.generatePrinterId(claude.localId)))
        assertNull("Print to App has no pinned printer", service.pinnedFor(shareId()))
        assertNull(service.pinnedFor(null))

        PrinterStore.delete(TestPrints.context, claude.id)
        assertNull("deleted while the job was queued: treated like Print to App", service.pinnedFor(service.generatePrinterId(claude.localId)))
    }
}
