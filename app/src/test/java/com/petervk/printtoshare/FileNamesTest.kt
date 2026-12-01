package com.petervk.printtoshare

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/** FR-8: file naming, de-duplication, slugs and path safety. Plain JVM. */
class FileNamesTest {
    private val utc = TimeZone.getTimeZone("UTC")

    // 2026-11-30 16:18:14 UTC
    private val time = 1796055494000L

    @Test
    fun baseIsLocalTimestampPlusAppName() {
        assertEquals("2026-11-30-161814-print-to-share", FileNames.base(time, timeZone = utc))
    }

    @Test
    fun baseUsesTheGivenTimeZone() {
        val toronto = TimeZone.getTimeZone("America/Toronto")
        assertEquals("2026-11-30-111814-print-to-share", FileNames.base(time, timeZone = toronto))
    }

    @Test
    fun pinnedTargetIsSlugged() {
        assertEquals("2026-11-30-161814-print-to-share-claude", FileNames.base(time, "Claude", utc))
        assertEquals("2026-11-30-161814-print-to-share-google-drive", FileNames.base(time, "Google Drive", utc))
    }

    @Test
    fun unusableTargetIsLeftOut() {
        assertEquals("2026-11-30-161814-print-to-share", FileNames.base(time, "", utc))
        assertEquals("2026-11-30-161814-print-to-share", FileNames.base(time, "???", utc))
    }

    @Test
    fun uniqueAddsNumberedSuffixes() {
        val taken = mutableSetOf<String>()
        val first = FileNames.unique("base") { it in taken }.also { taken += it }
        val second = FileNames.unique("base") { it in taken }.also { taken += it }
        val third = FileNames.unique("base") { it in taken }
        assertEquals("base.pdf", first)
        assertEquals("base-2.pdf", second)
        assertEquals("base-3.pdf", third)
    }

    @Test
    fun slugRules() {
        assertEquals("claude", FileNames.slug("Claude"))
        assertEquals("google-drive", FileNames.slug("  Google   Drive! "))
        // Non-ASCII letters are dropped, not transliterated.
        assertEquals("caf-app", FileNames.slug("Café App"))
        assertEquals("a1-b2", FileNames.slug("A1_b2"))
        assertNull(FileNames.slug(null))
        assertNull(FileNames.slug("—"))
    }

    @Test
    fun slugIsCappedAt40CharactersWithoutTrailingDash() {
        val slug = FileNames.slug("a".repeat(39) + " bcd")!!
        assertEquals("a".repeat(39), slug)
        assertEquals(40, FileNames.slug("x".repeat(80))!!.length)
    }

    @Test
    fun onlyBareNamesAreSafe() {
        assertTrue(FileNames.isSafe("2026-11-30-161814-print-to-share.pdf"))
        assertFalse(FileNames.isSafe(""))
        assertFalse(FileNames.isSafe("../secret"))
        assertFalse(FileNames.isSafe("a/b.pdf"))
        assertFalse(FileNames.isSafe("a\\b.pdf"))
        assertFalse(FileNames.isSafe(".hidden"))
    }
}
