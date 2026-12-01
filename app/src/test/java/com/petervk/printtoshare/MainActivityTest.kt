package com.petervk.printtoshare

import android.view.View
import android.widget.Button
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import com.petervk.printtoshare.TestPrints.HOUR
import com.petervk.printtoshare.TestPrints.cleanupJob
import com.petervk.printtoshare.TestPrints.context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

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
}
