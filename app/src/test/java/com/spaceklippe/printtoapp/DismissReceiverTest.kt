package com.spaceklippe.printtoapp

import android.content.Intent
import com.spaceklippe.printtoapp.TestPrints.cleanupJob
import com.spaceklippe.printtoapp.TestPrints.context
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** FR-12: dismissing the notification deletes its file. */
@RunWith(RobolectricTestRunner::class)
class DismissReceiverTest {

    private fun dismiss(name: String?) {
        val intent = Intent(context, DismissReceiver::class.java)
        if (name != null) intent.putExtra(DismissReceiver.EXTRA_FILE, name)
        DismissReceiver().onReceive(context, intent)
    }

    @Test
    fun deletesItsFileAndCancelsJobWhenCacheIsEmpty() {
        val file = TestPrints.add()
        CleanupJobService.sync(context)

        dismiss(file.name)

        assertFalse(file.exists())
        assertNull(cleanupJob())
    }

    @Test
    fun leavesOtherFilesAndTheJob() {
        val dismissed = TestPrints.add()
        val other = TestPrints.add()
        CleanupJobService.sync(context)

        dismiss(dismissed.name)

        assertFalse(dismissed.exists())
        assertTrue(other.exists())
        assertNotNull(cleanupJob())
    }

    @Test
    fun ignoresMissingOrUnsafeNames() {
        val file = TestPrints.add()
        dismiss(null)
        dismiss("../${file.name}")
        dismiss("missing.pdf")
        assertTrue(file.exists())
    }
}
