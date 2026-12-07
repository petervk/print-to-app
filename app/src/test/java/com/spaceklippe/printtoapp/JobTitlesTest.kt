package com.spaceklippe.printtoapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** #51: job titles shown in the "ready" notification. Plain JVM. */
class JobTitlesTest {
    @Test
    fun ordinaryTitleIsTrimmed() {
        assertEquals("Bank statement", JobTitles.clean("  Bank statement  "))
    }

    @Test
    fun lineBreaksAndTabsBecomeOneSpace() {
        assertEquals("Bank statement December", JobTitles.clean("Bank\nstatement\r\n\t December"))
    }

    @Test
    fun unicodeSpacesAndSeparatorsCollapse() {
        assertEquals("Bank statement", JobTitles.clean("Bank  　statement"))
    }

    @Test
    fun otherControlCharactersAreRemoved() {
        assertEquals("Bank statement", JobTitles.clean("Ba\u0000nk\u0007 state\u001Bment\u007F"))
    }

    @Test
    fun ordinaryUnicodeIsKept() {
        assertEquals("Relevé de compte – Müller 日本 👩‍💻", JobTitles.clean("Relevé de compte – Müller 日本 👩‍💻"))
    }

    @Test
    fun blankOrControlOnlyTitleGivesNull() {
        assertNull(JobTitles.clean(null))
        assertNull(JobTitles.clean(""))
        assertNull(JobTitles.clean(" \n\t "))
        assertNull(JobTitles.clean("\u0000\u0007"))
    }

    @Test
    fun titleOfExactlyTheMaximumIsKept() {
        val title = "a".repeat(80)
        assertEquals(title, JobTitles.clean(title))
    }

    @Test
    fun longTitleIsCutWithAnEllipsis() {
        assertEquals("a".repeat(79) + "…", JobTitles.clean("a".repeat(200)))
    }

    @Test
    fun cutDoesNotSplitASurrogatePair() {
        // Each emoji is two chars; a cut at 79 would leave half of the 40th.
        assertEquals("😀".repeat(39) + "…", JobTitles.clean("😀".repeat(50)))
    }

    @Test
    fun cutTrimsTrailingSpaceBeforeTheEllipsis() {
        assertEquals("a".repeat(78) + "…", JobTitles.clean("a".repeat(78) + " " + "b".repeat(50)))
    }
}
