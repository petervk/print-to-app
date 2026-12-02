package com.spaceklippe.printtoapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Printer IDs (spec, Technical design) and FR-4 paper defaults. Plain JVM. */
class PrinterConfigTest {
    @Test
    fun shareIdIsStable() {
        // Changing this breaks Android's "last used printer" for every existing user.
        assertEquals("share", PrinterConfig.SHARE_ID)
    }

    @Test
    fun letterCountries() {
        listOf("US", "CA", "MX", "PH", "CL", "CO", "VE", "PR", "ca").forEach {
            assertTrue(it, PrinterConfig.letterIsDefault(it))
        }
    }

    @Test
    fun everywhereElseIsA4() {
        listOf("GB", "FR", "DE", "NL", "AU", "IN", "JP", "").forEach {
            assertFalse(it, PrinterConfig.letterIsDefault(it))
        }
    }
}
