package com.spaceklippe.printtoapp

import android.Manifest
import android.app.NotificationManager
import android.view.View
import android.widget.Button
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputLayout
import com.spaceklippe.printtoapp.TestPrints.HOUR
import com.spaceklippe.printtoapp.TestPrints.cleanupJob
import com.spaceklippe.printtoapp.TestPrints.context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The Settings screen (#84): how long to keep PDFs as a drop-down (FR-13, #82) and the notifications status. */
@RunWith(RobolectricTestRunner::class)
class SettingsActivityTest {

    private fun open(): SettingsActivity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()

    private fun SettingsActivity.retention(): MaterialAutoCompleteTextView = findViewById(R.id.dropdown_retention)

    private fun SettingsActivity.shownRetention(): String = retention().text.toString()

    private fun SettingsActivity.pick(label: String) {
        val dropdown = retention()
        val position = (0 until dropdown.adapter.count).first { dropdown.adapter.getItem(it).toString() == label }
        dropdown.listSelection = position
        dropdown.onItemClickListener.onItemClick(null, null, position, position.toLong())
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @Test
    fun offersTheThreeChoices() {
        val adapter = open().retention().adapter
        assertEquals(listOf("1 hour", "24 hours", "7 days"), (0 until adapter.count).map { adapter.getItem(it).toString() })
    }

    /** The section heading already names the drop-down; a floating label repeats it. */
    @Test
    fun retentionIsNamedOnce() {
        assertNull(open().findViewById<TextInputLayout>(R.id.layout_retention).hint)
    }

    @Test
    fun freshInstallShows24Hours() {
        assertEquals("24 hours", open().shownRetention())
    }

    @Test
    fun retentionChoiceIsSavedAndRestored() {
        open().pick("7 days")
        assertEquals(Retention.ONE_WEEK, Settings.retention(context))

        assertEquals("7 days", open().shownRetention())
    }

    @Test
    fun openingDoesNotChangeTheSavedChoice() {
        Settings.setRetention(context, Retention.ONE_HOUR)
        val activity = open()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("1 hour", activity.shownRetention())
        assertEquals(Retention.ONE_HOUR, Settings.retention(context))
    }

    @Test
    fun shorterRetentionDeletesNewlyExpiredFilesAndCancelsTheJob() {
        val file = TestPrints.add(ageMs = 2 * HOUR)
        val activity = open()
        CleanupJobService.sync(context)
        assertEquals(Retention.ONE_DAY.checkIntervalMs, cleanupJob()!!.intervalMillis)

        activity.pick("1 hour")

        assertFalse(file.exists())
        assertNull("cache is empty, so no job", cleanupJob())
    }

    @Test
    fun retentionChangeUpdatesJobInterval() {
        TestPrints.add()
        CleanupJobService.sync(context)
        val activity = open()
        activity.pick("1 hour")
        assertEquals(Retention.ONE_HOUR.checkIntervalMs, cleanupJob()!!.intervalMillis)
        activity.pick("7 days")
        assertEquals(Retention.ONE_WEEK.checkIntervalMs, cleanupJob()!!.intervalMillis)
    }

    private fun setNotifications(on: Boolean) =
        shadowOf(context.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(on)

    private fun SettingsActivity.visibility(id: Int): Int = findViewById<View>(id).visibility

    @Test
    fun notificationsOnSaysSo() {
        setNotifications(true)
        val activity = open()
        assertEquals(View.VISIBLE, activity.visibility(R.id.text_notifications_on))
        assertEquals(View.GONE, activity.visibility(R.id.text_notifications_off))
        assertEquals(View.GONE, activity.visibility(R.id.button_notifications))
    }

    @Test
    fun notificationsOffShowsTheWarningAndButton() {
        setNotifications(false)
        val activity = open()
        assertEquals(View.GONE, activity.visibility(R.id.text_notifications_on))
        assertEquals(View.VISIBLE, activity.visibility(R.id.text_notifications_off))
        assertEquals(View.VISIBLE, activity.visibility(R.id.button_notifications))

        activity.findViewById<Button>(R.id.button_notifications).performClick()
        val asked = shadowOf(activity).lastRequestedPermission?.requestedPermissions?.toList()
        assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), asked)
    }
}
