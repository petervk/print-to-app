package com.petervk.printtoshare

import android.print.PrintAttributes
import android.print.PrinterId
import android.print.PrinterInfo
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.util.Locale

/** FR-1, FR-4 to FR-6: the discovery session publishes Share… with the right capabilities. */
@RunWith(RobolectricTestRunner::class)
class DiscoverySessionTest {
    private val defaultLocale = Locale.getDefault()
    private lateinit var service: ShareSpoolerService
    private lateinit var session: ShareSpoolerService.SharePrinterSession
    private val published = mutableListOf<List<PrinterInfo>>()

    @Before
    fun setUp() {
        service = Robolectric.buildService(ShareSpoolerService::class.java).create().get()
        session = service.onCreatePrinterDiscoverySession() as ShareSpoolerService.SharePrinterSession
        session.publish = { published += it }
    }

    @After
    fun restoreLocale() = Locale.setDefault(defaultLocale)

    private fun shareId(): PrinterId = service.printers().single().id

    @Test
    fun discoveryPublishesShareOnly() {
        session.onStartPrinterDiscovery(emptyList())

        val printer = published.single().single()
        assertEquals(PrinterConfig.SHARE_ID, printer.id.localId)
        assertEquals("Share…", printer.name)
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
}
