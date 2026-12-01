package com.petervk.printtoshare

import android.app.Notification
import android.app.NotificationManager
import com.petervk.printtoshare.TestPrints.context
import org.junit.Assert.assertEquals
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
        assertEquals("Bank statement ready", only().extras.getCharSequence(Notification.EXTRA_TITLE).toString())

        Notifications.cancelAll(context)
        Notifications.showReady(context, file, " ")
        assertEquals("${file.name} ready", only().extras.getCharSequence(Notification.EXTRA_TITLE).toString())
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
}
