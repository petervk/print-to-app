package com.spaceklippe.printtoapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** FR-2: pinned printer IDs, names and the stored text form. Plain JVM tests. */
class PinnedPrinterTest {
    private val claude = PinnedPrinter("11111111-aaaa", "Claude", "Claude", "com.anthropic.claude", "com.anthropic.claude.ShareActivity")

    @Test
    fun localIdUsesPinPrefix() {
        assertEquals("pin:11111111-aaaa", claude.localId)
    }

    @Test
    fun idFromLocalIdentifiesPinnedPrintersOnly() {
        assertEquals("11111111-aaaa", PinnedPrinter.idFromLocal("pin:11111111-aaaa"))
        assertNull("Print to App is not a pinned printer", PinnedPrinter.idFromLocal(PrinterConfig.SHARE_ID))
        assertNull(PinnedPrinter.idFromLocal("pin:"))
        assertNull(PinnedPrinter.idFromLocal(null))
    }

    @Test
    fun cleanNameTrimsLimitsAndFallsBack() {
        assertEquals("Claude", PinnedPrinter.cleanName("  Claude  ", "Other"))
        assertEquals("Other", PinnedPrinter.cleanName("   ", "Other"))
        assertEquals("Other", PinnedPrinter.cleanName(null, "Other"))
        assertEquals(40, PinnedPrinter.cleanName("x".repeat(100), "Other").length)
    }

    @Test
    fun defaultNameIsTheAppUnlessItHasSeveralTargets() {
        assertEquals("Gmail", PinnedPrinter.defaultName("Gmail", "Compose", appHasSeveralTargets = false))
        assertEquals("Compose", PinnedPrinter.defaultName("Gmail", "Compose", appHasSeveralTargets = true))
        assertEquals("Gmail", PinnedPrinter.defaultName("Gmail", " ", appHasSeveralTargets = true))
    }

    @Test
    fun codecRoundTripsPrintersInOrder() {
        val drive = PinnedPrinter("22", "Drive: save", "Google Drive", "com.google.android.apps.docs", "com.google.android.apps.docs.UploadSharedItemActivity")
        assertEquals(listOf(claude, drive), PinnedPrinterCodec.decode(PinnedPrinterCodec.encode(listOf(claude, drive))))
    }

    @Test
    fun codecKeepsSpacesNewlinesAndUnicodeInNames() {
        val odd = claude.copy(name = "Mum & Dad\n+ 100% ✓", app = "A B")
        assertEquals(listOf(odd), PinnedPrinterCodec.decode(PinnedPrinterCodec.encode(listOf(odd))))
    }

    @Test
    fun codecHandlesEmptyAndMissingText() {
        assertEquals("", PinnedPrinterCodec.encode(emptyList()))
        assertEquals(emptyList<PinnedPrinter>(), PinnedPrinterCodec.decode(""))
        assertEquals(emptyList<PinnedPrinter>(), PinnedPrinterCodec.decode(null))
    }

    @Test
    fun codecSkipsMalformedLinesAndKeepsTheRest() {
        val good = PinnedPrinterCodec.encode(listOf(claude))
        val text = "garbage\n$good\n a b c d e f\n  com.x com.x.A"
        assertEquals(listOf(claude), PinnedPrinterCodec.decode(text))
    }
}
