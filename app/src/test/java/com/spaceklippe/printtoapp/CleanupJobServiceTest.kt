package com.spaceklippe.printtoapp

import com.spaceklippe.printtoapp.TestPrints.cleanupJob
import com.spaceklippe.printtoapp.TestPrints.context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** FR-16: the cleanup job is scheduled while files exist, with the retention's check interval. */
@RunWith(RobolectricTestRunner::class)
class CleanupJobServiceTest {

    @Test
    fun noJobWhileCacheIsEmpty() {
        CleanupJobService.sync(context)
        assertNull(cleanupJob())
    }

    @Test
    fun fileSchedulesPeriodicJobWithRetentionInterval() {
        TestPrints.add()
        CleanupJobService.sync(context)

        val job = assertNotNull(cleanupJob())
        assertTrue(job.isPeriodic)
        assertEquals(Retention.ONE_DAY.checkIntervalMs, job.intervalMillis)
        assertEquals(CleanupJobService::class.java.name, job.service.className)
    }

    @Test
    fun jobIsNotPersistedAcrossReboots() {
        // Persisting would need RECEIVE_BOOT_COMPLETED, which the spec rules out.
        TestPrints.add()
        CleanupJobService.sync(context)
        assertFalse(cleanupJob()!!.isPersisted)
    }

    @Test
    fun repeatedSyncLeavesMatchingJobAlone() {
        TestPrints.add()
        CleanupJobService.sync(context)
        val first = cleanupJob()

        TestPrints.add()
        CleanupJobService.sync(context)
        assertSame("a run of prints must not keep pushing the next run back", first, cleanupJob())
    }

    @Test
    fun retentionChangeReschedulesWithNewInterval() {
        TestPrints.add()
        CleanupJobService.sync(context)
        val first = cleanupJob()

        Settings.setRetention(context, Retention.ONE_HOUR)
        CleanupJobService.sync(context)
        val second = cleanupJob()!!
        assertNotSame(first, second)
        assertEquals(Retention.ONE_HOUR.checkIntervalMs, second.intervalMillis)

        Settings.setRetention(context, Retention.ONE_WEEK)
        CleanupJobService.sync(context)
        assertEquals(Retention.ONE_WEEK.checkIntervalMs, cleanupJob()!!.intervalMillis)
    }

    @Test
    fun emptyingTheCacheCancelsTheJob() {
        val file = TestPrints.add()
        CleanupJobService.sync(context)
        assertNotNull(cleanupJob())

        file.delete()
        CleanupJobService.sync(context)
        assertNull(cleanupJob())
    }

    private fun <T> assertNotNull(value: T?): T {
        org.junit.Assert.assertNotNull(value)
        return value!!
    }
}
