package com.spaceklippe.printtoapp

import android.app.Notification
import android.app.NotificationManager
import com.spaceklippe.printtoapp.TestPrints.context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** FR-9 and FR-10: one "ready" notification per print, with Share, Open and dismiss. */
@RunWith(RobolectricTestRunner::class)
class NotificationsTest {
    private val manager get() = context.getSystemService(NotificationManager::class.java)

    private fun only(): Notification = shadowOf(manager).allNotifications.single()

    @Test
    fun channelIsHighImportance() {
        Notifications.ensureChannel(context)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, manager.getNotificationChannel("prints").importance)
    }

    @Test
    fun titleIsJobTitleAndFileNameIsOnlyAFallback() {
        val file = TestPrints.add()
        Notifications.showReady(context, file, "  Bank statement  ")
        assertEquals("Bank statement is ready", only().extras.getCharSequence(Notification.EXTRA_TITLE).toString())

        Notifications.cancelAll(context)
        Notifications.showReady(context, file, " ")
        assertEquals("${file.name} is ready", only().extras.getCharSequence(Notification.EXTRA_TITLE).toString())
    }

    /** #51: the title is cleaned before it is shown; a title with nothing printable falls back to the file name. */
    @Test
    fun titleIsCleanedOfLineBreaksAndControlCharacters() {
        val file = TestPrints.add()
        Notifications.showReady(context, file, "Bank\nstatement\u0007")
        assertEquals("Bank statement is ready", only().extras.getCharSequence(Notification.EXTRA_TITLE).toString())

        Notifications.cancelAll(context)
        Notifications.showReady(context, file, "\u0000\n")
        assertEquals("${file.name} is ready", only().extras.getCharSequence(Notification.EXTRA_TITLE).toString())
    }

    /** #50: the lock screen shows a generic version unless the user allows sensitive content. */
    @Test
    fun lockScreenVersionHidesJobTitleAndPrinterName() {
        val file = TestPrints.add()
        Notifications.showReady(context, file, "Bank statement", pinned())
        val notification = only()

        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        val lockScreen = notification.publicVersion
        assertNotNull(lockScreen)
        assertEquals("PDF ready", lockScreen.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        val shown = listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_SUB_TEXT)
            .mapNotNull { lockScreen.extras.getCharSequence(it)?.toString() }
            .joinToString(" ")
        assertFalse(shown, shown.contains("Bank statement"))
        assertFalse(shown, shown.contains("Work Claude"))
        assertFalse(shown, shown.contains(file.name))
    }

    @Test
    fun shareOpenAndDismissIntents() {
        val file = TestPrints.add()
        Notifications.showReady(context, file, "Page")
        val notification = only()

        assertEquals(listOf("Share", "Open"), notification.actions.map { it.title.toString() })

        assertTrue(notification.contentIntent.isActivity)
        val tap = shadowOf(notification.contentIntent)
        assertEquals(HandoffActivity::class.java.name, tap.savedIntent.component!!.className)
        assertEquals(file.name, tap.savedIntent.getStringExtra("file"))
        assertEquals(HandoffActivity.MODE_SHARE, tap.savedIntent.getStringExtra("mode"))

        val open = shadowOf(notification.actions[1].actionIntent).savedIntent
        assertEquals(HandoffActivity.MODE_OPEN, open.getStringExtra("mode"))
        assertEquals(file.name, open.getStringExtra("file"))

        assertTrue(notification.deleteIntent.isBroadcast)
        val dismiss = shadowOf(notification.deleteIntent)
        assertEquals(DismissReceiver::class.java.name, dismiss.savedIntent.component!!.className)
        assertEquals(file.name, dismiss.savedIntent.getStringExtra(DismissReceiver.EXTRA_FILE))
    }

    @Test
    fun eachPrintGetsItsOwnNotification() {
        repeat(3) { TestPrints.print() }
        assertEquals(3, TestPrints.notificationCount())
    }

    @Test
    fun cancelRemovesOnlyThatFilesNotification() {
        val first = TestPrints.print()
        TestPrints.print()
        Notifications.cancel(context, first.name)
        assertEquals(1, TestPrints.notificationCount())
    }

    /** These two names have the same String.hashCode() in its low 30 bits (#45). */
    @Test
    fun namesWithCollidingHashesGetTwoNotifications() {
        listOf("2026-12-10-182207-print-to-app.pdf", "2026-12-10-182231-print-to-app-claude.pdf")
            .forEach { Notifications.showReady(context, TestPrints.add(name = it), "Page") }
        assertEquals(2, TestPrints.notificationCount())
    }

    /** "file mode" for each of Share, Open and dismiss, as the system would deliver them. */
    private fun targets(notification: Notification): List<String> =
        listOf(notification.contentIntent, notification.actions[1].actionIntent, notification.deleteIntent)
            .map { shadowOf(it).savedIntent }
            .map { "${it.getStringExtra("file")} ${it.getStringExtra("mode") ?: "dismiss"}" }

    private fun assertOwnIntents(first: String, second: String) {
        listOf(first, second).forEach { Notifications.showReady(context, TestPrints.add(name = it), "Page") }
        assertEquals(
            setOf(first, second).map { listOf("$it share", "$it open", "$it dismiss") }.toSet(),
            shadowOf(manager).allNotifications.map { targets(it) }.toSet(),
        )
    }

    @Test
    fun namesWithTheSameHashKeepTheirOwnIntents() {
        assertOwnIntents("2026-12-10-182207-print-to-app.pdf", "2026-12-10-182231-print-to-app-claude.pdf")
    }

    /** Adjacent hashes: with request codes id and id + 1, one file's Open was the other's Share. */
    @Test
    fun namesWithAdjacentHashesKeepTheirOwnIntents() {
        assertOwnIntents("2026-12-12-024636-print-to-app.pdf", "2026-12-12-024511-print-to-app-drive.pdf")
    }

    private fun pinned(): PinnedPrinter {
        TestPrints.installShareTarget("com.example.claude", "Claude")
        return PrinterStore.add(context, "Work Claude", TestPrints.target("com.example.claude"))
    }

    @Test
    fun pinnedPrinterNotificationOffersSendTo() {
        val claude = pinned()
        val file = TestPrints.add()
        Notifications.showReady(context, file, "Page", claude)
        val notification = only()

        assertEquals(listOf("Send to Work Claude", "Open"), notification.actions.map { it.title.toString() })
        assertEquals("Tap to send the PDF to Work Claude", notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals("Page is ready", notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
    }

    @Test
    fun pinnedPrinterIntentsCarryThePrinterIdButOpenDoesNot() {
        val claude = pinned()
        val file = TestPrints.add()
        Notifications.showReady(context, file, "Page", claude)
        val notification = only()

        val tap = shadowOf(notification.contentIntent).savedIntent
        assertEquals(HandoffActivity.MODE_SHARE, tap.getStringExtra("mode"))
        assertEquals(claude.id, tap.getStringExtra("printer"))
        assertEquals(claude.id, shadowOf(notification.actions[0].actionIntent).savedIntent.getStringExtra("printer"))
        assertEquals(null, shadowOf(notification.actions[1].actionIntent).savedIntent.getStringExtra("printer"))
    }

    @Test
    fun shareNotificationHasNoPrinterId() {
        Notifications.showReady(context, TestPrints.add(), "Page")
        assertEquals(null, shadowOf(only().contentIntent).savedIntent.getStringExtra("printer"))
    }
}
