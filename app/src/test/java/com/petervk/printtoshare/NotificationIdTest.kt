package com.petervk.printtoshare

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** FR-9: each print gets its own, stable notification. Plain JVM. */
class NotificationIdTest {
    @Test
    fun idIsStablePerFile() {
        val name = "2026-11-30-161814-print-to-share.pdf"
        assertEquals(Notifications.idFor(name), Notifications.idFor(name))
    }

    @Test
    fun differentFilesGetDifferentIds() {
        assertNotEquals(
            Notifications.idFor("2026-11-30-161814-print-to-share.pdf"),
            Notifications.idFor("2026-11-30-161814-print-to-share-2.pdf"),
        )
    }

    @Test
    fun idLeavesRoomForTheOpenActionRequestCode() {
        // The Open action uses id + 1 as its PendingIntent request code; that must not overflow.
        listOf("a", "zzzz", "2026-11-30-161814-print-to-share.pdf", "x".repeat(200)).forEach {
            val id = Notifications.idFor(it)
            assertTrue(id >= 0)
            assertTrue(id < Int.MAX_VALUE)
        }
    }
}
