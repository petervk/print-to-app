package com.spaceklippe.printtoapp

import android.content.Intent
import android.net.Uri
import com.spaceklippe.printtoapp.TestPrints.context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast
import java.io.File

/** FR-10 and FR-11: the notification's Share and Open hand the PDF on, then the activity closes. */
@RunWith(RobolectricTestRunner::class)
class HandoffActivityTest {

    @Before
    fun resetFileProvider() = TestPrints.resetFileProviderCache()

    /** Runs HandoffActivity for [fileName] and returns the intent it started, if any. */
    private fun handOff(fileName: String, mode: String, printerId: String? = null): Intent? {
        val activity = Robolectric.buildActivity(
            HandoffActivity::class.java,
            HandoffActivity.intent(context, fileName, mode, printerId),
        ).create().get()
        assertTrue("the hand-off activity must close straight away", activity.isFinishing)
        return shadowOf(activity).nextStartedActivity
    }

    private fun expectedUri(file: File): Uri = Uri.parse("content://${context.packageName}.files/prints/${file.name}")

    @Suppress("DEPRECATION")
    private fun Intent.inner(): Intent = getParcelableExtra(Intent.EXTRA_INTENT)!!

    @Test
    fun shareOpensChooserWithThePdf() {
        TestPrints.assumeFileProviderPaths()
        val file = TestPrints.add()
        val started = handOff(file.name, HandoffActivity.MODE_SHARE)!!

        assertEquals(Intent.ACTION_CHOOSER, started.action)
        assertEquals("Share ${file.name}", started.getCharSequenceExtra(Intent.EXTRA_TITLE).toString())

        val send = started.inner()
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("application/pdf", send.type)
        @Suppress("DEPRECATION")
        assertEquals(expectedUri(file), send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(expectedUri(file), send.clipData!!.getItemAt(0).uri)
        assertNull("Print to App uses the chooser, not a fixed target", send.component)
    }

    @Test
    fun openStartsViewerWithReadPermission() {
        TestPrints.assumeFileProviderPaths()
        val file = TestPrints.add()
        val view = handOff(file.name, HandoffActivity.MODE_OPEN)!!

        assertEquals(Intent.ACTION_VIEW, view.action)
        assertEquals(expectedUri(file), view.data)
        assertEquals("application/pdf", view.type)
        assertTrue(view.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun openWithNoPdfViewerShowsMessage() {
        TestPrints.assumeFileProviderPaths()
        val file = TestPrints.add()
        shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true)

        assertNull(handOff(file.name, HandoffActivity.MODE_OPEN))
        assertEquals(context.getString(R.string.error_no_viewer), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun expiredFileShowsMessageAndStartsNothing() {
        val file = TestPrints.print()
        file.delete()

        assertNull(handOff(file.name, HandoffActivity.MODE_SHARE))
        assertEquals(context.getString(R.string.error_file_missing), ShadowToast.getTextOfLatestToast())
        assertEquals("the stale notification is removed", 0, TestPrints.notificationCount())
    }

    /** The cleanup job can run late, so hand-off checks the age itself. The default period is 24 hours. */
    @Test
    fun shareOnAPdfPastItsTimeDeletesItAndStartsNothing() {
        TestPrints.assumeFileProviderPaths()
        val file = TestPrints.print(ageMs = 25 * TestPrints.HOUR)

        assertNull(handOff(file.name, HandoffActivity.MODE_SHARE))
        assertFalse("the expired PDF is deleted", file.exists())
        assertEquals(context.getString(R.string.error_file_missing), ShadowToast.getTextOfLatestToast())
        assertEquals(0, TestPrints.notificationCount())
    }

    @Test
    fun openOnAPdfPastItsTimeDeletesItAndStartsNothing() {
        TestPrints.assumeFileProviderPaths()
        val file = TestPrints.print(ageMs = 25 * TestPrints.HOUR)

        assertNull(handOff(file.name, HandoffActivity.MODE_OPEN))
        assertFalse("the expired PDF is deleted", file.exists())
        assertEquals(context.getString(R.string.error_file_missing), ShadowToast.getTextOfLatestToast())
        assertEquals(0, TestPrints.notificationCount())
    }

    @Test
    fun tappingRemovesTheNotificationButKeepsTheFile() {
        TestPrints.assumeFileProviderPaths()
        val file = TestPrints.print()
        handOff(file.name, HandoffActivity.MODE_SHARE)
        assertEquals(0, TestPrints.notificationCount())
        assertTrue("the target app still needs to read it", file.exists())
    }

    @Test
    fun aFailedLaunchKeepsTheNotification() {
        TestPrints.assumeFileProviderPaths()
        val file = TestPrints.print()
        shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true)

        handOff(file.name, HandoffActivity.MODE_OPEN)

        assertEquals(1, TestPrints.notificationCount())
    }

    @Test
    fun unsafeNameStartsNothing() {
        TestPrints.add(name = "real.pdf")
        assertNull(handOff("../prints/real.pdf", HandoffActivity.MODE_SHARE))
    }

    private fun pin(pkg: String = "com.example.claude"): PinnedPrinter {
        TestPrints.installShareTarget(pkg, "Claude")
        return PrinterStore.add(context, "Claude", TestPrints.target(pkg))
    }

    @Test
    fun pinnedPrinterSendsStraightToItsApp() {
        TestPrints.assumeFileProviderPaths()
        val claude = pin()
        val file = TestPrints.add()
        val started = handOff(file.name, HandoffActivity.MODE_SHARE, claude.id)!!

        assertEquals("no chooser", Intent.ACTION_SEND, started.action)
        assertEquals(claude.component(), started.component)
        assertEquals("application/pdf", started.type)
        @Suppress("DEPRECATION")
        assertEquals(expectedUri(file), started.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        assertTrue(started.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(expectedUri(file), started.clipData!!.getItemAt(0).uri)
    }

    @Test
    fun pinnedPrinterFallsBackToTheChooserWhenItsAppIsUninstalled() {
        TestPrints.assumeFileProviderPaths()
        val claude = pin()
        val file = TestPrints.add()
        TestPrints.uninstall("com.example.claude")

        val started = handOff(file.name, HandoffActivity.MODE_SHARE, claude.id)!!

        assertEquals(Intent.ACTION_CHOOSER, started.action)
        assertNull(started.inner().component)
    }

    /** #57: a direct launch could fail or hand the PDF to an activity that no longer wants it. */
    @Test
    fun pinnedPrinterFallsBackToTheChooserWhenItsAppStoppedTakingPdfs() {
        TestPrints.assumeFileProviderPaths()
        val claude = pin()
        val file = TestPrints.add()
        TestPrints.unexport(claude.component())

        val started = handOff(file.name, HandoffActivity.MODE_SHARE, claude.id)!!

        assertEquals(Intent.ACTION_CHOOSER, started.action)
        assertNull(started.inner().component)
    }

    @Test
    fun deletedPrinterFallsBackToTheChooser() {
        TestPrints.assumeFileProviderPaths()
        val claude = pin()
        val file = TestPrints.add()
        PrinterStore.delete(context, claude.id)

        assertEquals(Intent.ACTION_CHOOSER, handOff(file.name, HandoffActivity.MODE_SHARE, claude.id)!!.action)
    }

    @Test
    fun openIgnoresThePinnedPrinter() {
        TestPrints.assumeFileProviderPaths()
        val claude = pin()
        val file = TestPrints.add()
        val view = handOff(file.name, HandoffActivity.MODE_OPEN, claude.id)!!

        assertEquals(Intent.ACTION_VIEW, view.action)
        assertNull(view.component)
    }
}
