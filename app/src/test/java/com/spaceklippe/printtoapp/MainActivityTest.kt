package com.spaceklippe.printtoapp

import android.Manifest
import android.app.AlertDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.view.View
import android.widget.LinearLayout
import android.widget.Button
import com.google.android.material.appbar.MaterialToolbar
import org.robolectric.shadows.ShadowPopupMenu
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import com.spaceklippe.printtoapp.TestPrints.HOUR
import com.spaceklippe.printtoapp.TestPrints.cleanupJob
import com.spaceklippe.printtoapp.TestPrints.context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlertDialog

/** The setup screen: cleanup on open (FR-16), Saved PDFs with Share all and Delete all (FR-15, FR-17). */
@RunWith(RobolectricTestRunner::class)
class MainActivityTest {

    @Before
    fun resetFileProvider() = TestPrints.resetFileProviderCache()

    private fun open(): MainActivity = Robolectric.buildActivity(MainActivity::class.java).setup().get()

    private fun MainActivity.cacheText(): String = findViewById<TextView>(R.id.text_cache_size).text.toString()

    private fun MainActivity.visibility(id: Int): Int = findViewById<View>(id).visibility

    @Test
    fun openingTheAppDeletesExpiredFiles() {
        val old = TestPrints.add(ageMs = 25 * HOUR)
        val activity = open()
        assertFalse(old.exists())
        assertNull(cleanupJob())
        assertEquals(context.getString(R.string.cache_empty), activity.cacheText())
        assertEquals(View.GONE, activity.visibility(R.id.button_clear_all))
        assertEquals(View.GONE, activity.visibility(R.id.button_share_all))
    }

    @Test
    fun openingTheAppSchedulesTheJobForStoredFiles() {
        TestPrints.add()
        open()
        assertEquals(Retention.ONE_DAY.checkIntervalMs, cleanupJob()!!.intervalMillis)
    }

    @Test
    fun cacheSummaryShowsCountAndBothActions() {
        TestPrints.add()
        TestPrints.add()
        val activity = open()
        assertTrue(activity.cacheText(), activity.cacheText().startsWith("2 PDFs, "))
        assertEquals(View.VISIBLE, activity.visibility(R.id.button_clear_all))
        assertEquals(View.VISIBLE, activity.visibility(R.id.button_share_all))
    }

    @Test
    fun settingsButtonOpensSettings() {
        val activity = open()
        activity.findViewById<MaterialToolbar>(R.id.toolbar).menu.performIdentifierAction(R.id.action_settings, 0)
        assertEquals(SettingsActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
    }

    // Delete all (FR-15, #40): asks first, with the count and size.

    private fun MainActivity.tapDeleteAll(): AlertDialog {
        findViewById<Button>(R.id.button_clear_all).performClick()
        return ShadowAlertDialog.getLatestAlertDialog()
    }

    @Test
    fun deleteAllAsksWithCountAndSize() {
        TestPrints.print()
        TestPrints.print()
        val dialog = open().tapDeleteAll()

        assertEquals("Delete 2 PDFs?", shadowOf(dialog).title.toString())
        val message = shadowOf(dialog).message.toString()
        // Two 16-byte test PDFs.
        assertTrue(message, message.contains("32") && message.contains("You cannot undo this."))
        assertEquals("nothing is deleted until confirmed", 2, PrintFiles.files(context).size)
    }

    @Test
    fun clearAllDeletesFilesNotificationsAndJob() {
        TestPrints.print()
        TestPrints.print()
        val activity = open()

        TestPrints.clickDialogButton(activity.tapDeleteAll(), AlertDialog.BUTTON_POSITIVE)

        assertFalse(PrintFiles.hasFiles(context))
        assertEquals(0, TestPrints.notificationCount())
        assertNull(cleanupJob())
        assertEquals(context.getString(R.string.cache_empty), activity.cacheText())
        assertEquals(View.GONE, activity.visibility(R.id.button_clear_all))
        assertEquals(View.GONE, activity.visibility(R.id.button_share_all))
    }

    @Test
    fun cancellingDeleteAllKeepsEverything() {
        TestPrints.print()
        TestPrints.print()
        val activity = open()

        TestPrints.clickDialogButton(activity.tapDeleteAll(), AlertDialog.BUTTON_NEGATIVE)

        assertEquals(2, PrintFiles.files(context).size)
        assertEquals(2, TestPrints.notificationCount())
        assertEquals(Retention.ONE_DAY.checkIntervalMs, cleanupJob()!!.intervalMillis)
        assertTrue(activity.cacheText(), activity.cacheText().startsWith("2 PDFs, "))
    }

    // Share all (#81): every saved PDF goes to one app through the share sheet.

    private fun expectedUri(name: String): Uri = Uri.parse("content://${context.packageName}.files/prints/$name")

    @Suppress("DEPRECATION")
    private fun MainActivity.shareAll(): Intent {
        findViewById<Button>(R.id.button_share_all).performClick()
        val chooser = shadowOf(this).nextStartedActivity
        assertNotNull("Share all should open the share sheet", chooser)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        return chooser.getParcelableExtra(Intent.EXTRA_INTENT)!!
    }

    @Test
    fun shareAllSendsEveryPdfToOneApp() {
        TestPrints.assumeFileProviderPaths()
        TestPrints.add(ageMs = 2 * HOUR, name = "older.pdf")
        TestPrints.add(ageMs = HOUR, name = "newer.pdf")

        val send = open().shareAll()

        assertEquals(Intent.ACTION_SEND_MULTIPLE, send.action)
        assertEquals("application/pdf", send.type)
        @Suppress("DEPRECATION")
        val streams = send.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
        assertEquals("in print order", listOf(expectedUri("older.pdf"), expectedUri("newer.pdf")), streams)
        assertEquals(2, send.clipData!!.itemCount)
        assertEquals(expectedUri("newer.pdf"), send.clipData!!.getItemAt(1).uri)
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertNull("the user picks the app", send.component)
    }

    @Test
    fun shareAllWithOnePdfSendsItAlone() {
        TestPrints.assumeFileProviderPaths()
        TestPrints.add(name = "only.pdf")

        val send = open().shareAll()

        // Some apps take a single PDF but not several, so one file goes as a plain send.
        assertEquals(Intent.ACTION_SEND, send.action)
        @Suppress("DEPRECATION")
        assertEquals(expectedUri("only.pdf"), send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        assertEquals(expectedUri("only.pdf"), send.clipData!!.getItemAt(0).uri)
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun shareAllKeepsTheFilesAndNotifications() {
        TestPrints.assumeFileProviderPaths()
        TestPrints.print()
        open().shareAll()
        assertEquals(1, PrintFiles.files(context).size)
        assertEquals(1, TestPrints.notificationCount())
    }

    private fun setNotifications(on: Boolean) =
        shadowOf(context.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(on)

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

    /** Opens a row's overflow menu and picks [itemId], as a tap would. */
    private fun MainActivity.chooseFromPinnedMenu(row: Int, itemId: Int) {
        pinnedRows().getChildAt(row).findViewById<View>(R.id.button_pinned_menu).performClick()
        val popup = ShadowPopupMenu.getLatestPopupMenu()
        popup.menu.performIdentifierAction(itemId, 0)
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

    private fun MainActivity.rowIconResId(index: Int): Int =
        shadowOf(pinnedRows().getChildAt(index).findViewById<ImageView>(R.id.image_pinned_icon).drawable).createdFromResId

    /** The vector is white; a plain Activity ignores app:tint, which left it invisible in light mode. */
    @Test
    fun rowMenuButtonIsTinted() {
        pin("Claude", "com.example.claude")
        val button = open().pinnedRows().getChildAt(0).findViewById<ImageButton>(R.id.button_pinned_menu)

        assertNotNull(button.imageTintList)
    }

    /** #90: each row shows its target app's icon, and the Print to App icon once the app is gone. */
    @Test
    fun rowShowsTheTargetAppsIcon() {
        pin("Claude", "com.example.claude")
        pin("Drive", "com.example.drive")
        TestPrints.uninstall("com.example.drive")
        val activity = open()

        assertNotEquals(R.drawable.ic_launcher, activity.rowIconResId(0))
        assertEquals(R.drawable.ic_launcher, activity.rowIconResId(1))
    }

    @Test
    fun printerWithUninstalledAppIsFlagged() {
        pin("Claude", "com.example.claude")
        TestPrints.uninstall("com.example.claude")
        val activity = open()

        assertEquals("Claude is not on this phone. Install it again, or delete this printer.", activity.rowText(0, R.id.text_pinned_status))
    }

    /** #57: the app is still there, so the row mustn't say it is missing. */
    @Test
    fun printerWhoseAppStoppedTakingPdfsIsFlaggedDifferently() {
        val printer = pin("Claude", "com.example.claude")
        TestPrints.dropPdfFilter(printer.component())
        val activity = open()

        assertEquals("Claude no longer takes PDFs. Delete this printer.", activity.rowText(0, R.id.text_pinned_status))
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

        activity.chooseFromPinnedMenu(0, R.id.action_rename)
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

        activity.chooseFromPinnedMenu(0, R.id.action_delete)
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
