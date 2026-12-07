package com.spaceklippe.printtoapp

import android.Manifest
import android.app.AlertDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.view.View
import android.widget.LinearLayout
import android.widget.Button
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import com.spaceklippe.printtoapp.TestPrints.HOUR
import com.spaceklippe.printtoapp.TestPrints.cleanupJob
import com.spaceklippe.printtoapp.TestPrints.context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlertDialog

/** The setup screen: retention setting (FR-13), cleanup on open (FR-16) and Clear all (FR-15). */
@RunWith(RobolectricTestRunner::class)
class MainActivityTest {

    private fun open(): MainActivity = Robolectric.buildActivity(MainActivity::class.java).setup().get()

    private fun MainActivity.checkedRetention(): Int = findViewById<RadioGroup>(R.id.radio_retention).checkedRadioButtonId

    private fun MainActivity.cacheText(): String = findViewById<TextView>(R.id.text_cache_size).text.toString()

    @Test
    fun freshInstallShows24Hours() {
        assertEquals(R.id.retention_24h, open().checkedRetention())
    }

    @Test
    fun retentionChoiceIsSavedAndRestored() {
        open().findViewById<RadioButton>(R.id.retention_1h).performClick()
        assertEquals(Retention.ONE_HOUR, Settings.retention(context))

        assertEquals(R.id.retention_1h, open().checkedRetention())
    }

    @Test
    fun shorterRetentionDeletesNewlyExpiredFilesAndReschedules() {
        val file = TestPrints.add(ageMs = 2 * HOUR)
        val activity = open()
        assertTrue(file.exists())
        assertEquals(Retention.ONE_DAY.checkIntervalMs, cleanupJob()!!.intervalMillis)

        activity.findViewById<RadioButton>(R.id.retention_1h).performClick()

        assertFalse(file.exists())
        assertNull("cache is empty, so no job", cleanupJob())
        assertEquals(context.getString(R.string.cache_empty), activity.cacheText())
    }

    @Test
    fun retentionChangeUpdatesJobInterval() {
        TestPrints.add()
        val activity = open()
        activity.findViewById<RadioButton>(R.id.retention_1h).performClick()
        assertEquals(Retention.ONE_HOUR.checkIntervalMs, cleanupJob()!!.intervalMillis)
        activity.findViewById<RadioButton>(R.id.retention_7d).performClick()
        assertEquals(Retention.ONE_WEEK.checkIntervalMs, cleanupJob()!!.intervalMillis)
    }

    @Test
    fun openingTheAppDeletesExpiredFiles() {
        val old = TestPrints.add(ageMs = 25 * HOUR)
        val activity = open()
        assertFalse(old.exists())
        assertNull(cleanupJob())
        assertEquals(context.getString(R.string.cache_empty), activity.cacheText())
        assertEquals(View.GONE, activity.findViewById<Button>(R.id.button_clear_all).visibility)
    }

    @Test
    fun openingTheAppSchedulesTheJobForStoredFiles() {
        TestPrints.add()
        open()
        assertEquals(Retention.ONE_DAY.checkIntervalMs, cleanupJob()!!.intervalMillis)
    }

    @Test
    fun cacheSummaryShowsCount() {
        TestPrints.add()
        TestPrints.add()
        val activity = open()
        assertTrue(activity.cacheText(), activity.cacheText().startsWith("2 PDFs, "))
        assertEquals(View.VISIBLE, activity.findViewById<Button>(R.id.button_clear_all).visibility)
    }

    @Test
    fun clearAllDeletesFilesNotificationsAndJob() {
        TestPrints.print()
        TestPrints.print()
        val activity = open()

        activity.findViewById<Button>(R.id.button_clear_all).performClick()

        assertFalse(PrintFiles.hasFiles(context))
        assertEquals(0, TestPrints.notificationCount())
        assertNull(cleanupJob())
        assertEquals(context.getString(R.string.cache_empty), activity.cacheText())
        assertEquals(View.GONE, activity.findViewById<Button>(R.id.button_clear_all).visibility)
    }

    private fun MainActivity.savedRows(): LinearLayout = findViewById(R.id.list_saved)

    private fun MainActivity.savedNames(): List<String> = (0 until savedRows().childCount).map {
        savedRows().getChildAt(it).findViewById<TextView>(R.id.text_saved_name).text.toString()
    }

    @Test
    fun savedPdfsAreListedNewestFirst() {
        TestPrints.add(ageMs = 2 * HOUR, name = "older.pdf")
        TestPrints.add(ageMs = HOUR, name = "newer.pdf")

        assertEquals(listOf("newer.pdf", "older.pdf"), open().savedNames())
    }

    private fun MainActivity.tapSaved(button: Int) {
        savedRows().getChildAt(0).findViewById<Button>(button).performClick()
    }

    @Test
    fun savedPdfCanBeSharedOrOpenedAgain() {
        TestPrints.add(name = "kept.pdf")
        val activity = open()

        listOf(R.id.button_saved_share to "share", R.id.button_saved_open to "open").forEach { (button, mode) ->
            activity.tapSaved(button)

            val started = shadowOf(activity).nextStartedActivity
            assertEquals(HandoffActivity::class.java.name, started?.component?.className)
            assertEquals("kept.pdf", started.getStringExtra("file"))
            assertEquals(mode, started.getStringExtra("mode"))
        }
    }

    @Test
    fun deletingASavedPdfRemovesItsFileNotificationAndJob() {
        val file = TestPrints.print()
        val activity = open()

        activity.tapSaved(R.id.button_saved_delete)

        assertFalse(file.exists())
        assertEquals(0, TestPrints.notificationCount())
        assertNull(cleanupJob())
        assertEquals(emptyList<String>(), activity.savedNames())
        assertEquals(context.getString(R.string.cache_empty), activity.cacheText())
    }

    private fun setNotifications(on: Boolean) =
        shadowOf(context.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(on)

    private fun MainActivity.visibility(id: Int): Int = findViewById<View>(id).visibility

    @Test
    fun notificationsOnShowsNoButtonOrWarning() {
        setNotifications(true)
        val activity = open()

        assertEquals(View.VISIBLE, activity.visibility(R.id.text_notifications_on))
        assertEquals(View.GONE, activity.visibility(R.id.button_notifications))
        assertEquals(View.GONE, activity.visibility(R.id.text_notifications_off))
    }

    @Test
    fun notificationsOffShowsTheButtonAndSaysPrintingWillFail() {
        setNotifications(false)
        val activity = open()

        assertEquals(View.GONE, activity.visibility(R.id.text_notifications_on))
        assertEquals(View.VISIBLE, activity.visibility(R.id.button_notifications))
        assertEquals(View.VISIBLE, activity.visibility(R.id.text_notifications_off))
    }

    /** The user turned off only the "Print jobs" channel; the app's notifications are still on. */
    private fun blockPrintJobsChannel() {
        setNotifications(true)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("prints", "Print jobs", NotificationManager.IMPORTANCE_NONE),
        )
    }

    @Test
    fun blockedPrintJobsChannelCountsAsNotificationsOff() {
        blockPrintJobsChannel()
        val activity = open()

        assertEquals(View.GONE, activity.visibility(R.id.text_notifications_on))
        assertEquals(View.VISIBLE, activity.visibility(R.id.button_notifications))
        assertEquals(View.VISIBLE, activity.visibility(R.id.text_notifications_off))
    }

    @Test
    fun withABlockedChannelTheButtonOpensThatChannelsSettings() {
        blockPrintJobsChannel()
        val activity = open()

        activity.findViewById<Button>(R.id.button_notifications).performClick()

        val started = shadowOf(activity).nextStartedActivity
        assertEquals(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS, started?.action)
        assertEquals("prints", started.getStringExtra(android.provider.Settings.EXTRA_CHANNEL_ID))
        assertEquals(context.packageName, started.getStringExtra(android.provider.Settings.EXTRA_APP_PACKAGE))
    }

    @Test
    fun aDeniedRequestOpensTheNotificationSettings() {
        setNotifications(false)
        val activity = open()

        activity.onRequestPermissionsResult(
            1,
            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
            intArrayOf(PackageManager.PERMISSION_DENIED),
        )

        assertEquals(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS, shadowOf(activity).nextStartedActivity.action)
        assertEquals(View.VISIBLE, activity.visibility(R.id.button_notifications))
    }

    private fun MainActivity.pinnedRows(): LinearLayout = findViewById(R.id.list_pinned)

    private fun MainActivity.rowText(index: Int, id: Int): String =
        pinnedRows().getChildAt(index).findViewById<TextView>(id).text.toString()

    private fun pin(name: String, pkg: String): PinnedPrinter {
        TestPrints.installShareTarget(pkg, name)
        return PrinterStore.add(context, name, TestPrints.target(pkg))
    }

    @Test
    fun noPinnedPrintersShowsAMessage() {
        val activity = open()
        assertEquals(1, activity.pinnedRows().childCount)
        assertEquals(context.getString(R.string.pinned_none), (activity.pinnedRows().getChildAt(0) as TextView).text.toString())
    }

    @Test
    fun pinnedPrintersAreListedWithTheirApp() {
        pin("Claude", "com.example.claude")
        pin("Drive", "com.example.drive")
        val activity = open()

        assertEquals(2, activity.pinnedRows().childCount)
        assertEquals("Claude", activity.rowText(0, R.id.text_pinned_name))
        assertEquals("Sends to Claude", activity.rowText(0, R.id.text_pinned_status))
        assertEquals("Drive", activity.rowText(1, R.id.text_pinned_name))
    }

    @Test
    fun printerWithUninstalledAppIsFlagged() {
        pin("Claude", "com.example.claude")
        TestPrints.uninstall("com.example.claude")
        val activity = open()

        assertEquals("Claude is not on this phone. Install it again, or delete this printer.", activity.rowText(0, R.id.text_pinned_status))
    }

    @Test
    fun addPrinterButtonOpensThePicker() {
        val activity = open()
        activity.findViewById<Button>(R.id.button_add_printer).performClick()
        assertEquals(AddPrinterActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    @Test
    fun renameSavesTheNewName() {
        val printer = pin("Claude", "com.example.claude")
        val activity = open()

        activity.pinnedRows().getChildAt(0).findViewById<Button>(R.id.button_pinned_rename).performClick()
        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        // The EditText is the dialog's custom view; find it without relying on its container ID.
        val field = dialog.window!!.decorView.findEditText()
        field.setText("Work Claude")
        TestPrints.clickDialogButton(dialog, AlertDialog.BUTTON_POSITIVE)

        assertEquals("Work Claude", PrinterStore.get(context, printer.id)!!.name)
        assertEquals("Work Claude", activity.rowText(0, R.id.text_pinned_name))
    }

    @Test
    fun deleteAsksThenRemovesThePrinter() {
        val printer = pin("Claude", "com.example.claude")
        val activity = open()

        activity.pinnedRows().getChildAt(0).findViewById<Button>(R.id.button_pinned_delete).performClick()
        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        assertTrue("nothing is deleted until confirmed", PrinterStore.get(context, printer.id) != null)
        TestPrints.clickDialogButton(dialog, AlertDialog.BUTTON_POSITIVE)

        assertNull(PrinterStore.get(context, printer.id))
        assertEquals(context.getString(R.string.pinned_none), (activity.pinnedRows().getChildAt(0) as TextView).text.toString())
    }

    private fun View.findEditText(): android.widget.EditText {
        if (this is android.widget.EditText) return this
        if (this is android.view.ViewGroup) {
            for (i in 0 until childCount) runCatching { return getChildAt(i).findEditText() }
        }
        throw NoSuchElementException("no EditText")
    }
}
