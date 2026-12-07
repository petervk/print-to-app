package com.spaceklippe.printtoapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** FR-13 and FR-16: retention options, check intervals and expiry. Plain JVM. */
class RetentionTest {
    private val minute = 60_000L
    private val hour = 60 * minute

    @Test
    fun optionsAndCheckIntervals() {
        assertEquals(listOf(1, 24, 168), Retention.entries.map { it.hours })
        assertEquals(15 * minute, Retention.ONE_HOUR.checkIntervalMs)
        assertEquals(hour, Retention.ONE_DAY.checkIntervalMs)
        assertEquals(6 * hour, Retention.ONE_WEEK.checkIntervalMs)
    }

    @Test
    fun checkIntervalIsNeverBelowAndroidsMinimum() {
        Retention.entries.forEach { assertTrue(it.name, it.checkIntervalMs >= 15 * minute) }
    }

    @Test
    fun defaultIs24Hours() {
        assertEquals(Retention.ONE_DAY, Retention.DEFAULT)
    }

    @Test
    fun fromHoursFallsBackToDefault() {
        assertEquals(Retention.ONE_HOUR, Retention.fromHours(1))
        assertEquals(Retention.ONE_WEEK, Retention.fromHours(168))
        assertEquals(Retention.DEFAULT, Retention.fromHours(5))
        assertEquals(Retention.DEFAULT, Retention.fromHours(0))
    }

    @Test
    fun millis() {
        assertEquals(hour, Retention.ONE_HOUR.millis)
        assertEquals(168 * hour, Retention.ONE_WEEK.millis)
    }

    @Test
    fun fileExpiresOnlyAfterTheFullPeriod() {
        val now = 1_000_000_000_000L
        val retention = Retention.ONE_HOUR
        assertFalse(retention.isExpired(now, now))
        assertFalse(retention.isExpired(now - hour + 1, now))
        assertFalse(retention.isExpired(now - hour, now))
        assertTrue(retention.isExpired(now - hour - 1, now))
        assertTrue(Retention.ONE_DAY.isExpired(now - 25 * hour, now))
        assertFalse(Retention.ONE_WEEK.isExpired(now - 25 * hour, now))
    }

    @Test
    fun fileModifiedSlightlyInTheFutureIsKept() {
        // Clock set back by less than the retention period: keep, it expires once the clock catches up.
        val now = 1_000_000_000_000L
        assertFalse(Retention.ONE_HOUR.isExpired(now + 1, now))
        assertFalse(Retention.ONE_HOUR.isExpired(now + hour, now))
    }

    @Test
    fun fileModifiedFurtherInTheFutureThanTheRetentionPeriodIsExpired() {
        // Clock set back by more than the retention period: no real file can be this new, so delete it.
        val now = 1_000_000_000_000L
        assertTrue(Retention.ONE_HOUR.isExpired(now + hour + 1, now))
        assertTrue(Retention.ONE_DAY.isExpired(now + 25 * hour, now))
        assertFalse(Retention.ONE_WEEK.isExpired(now + 25 * hour, now))
    }
}
