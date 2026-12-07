package com.spaceklippe.printtoapp

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.TimeUnit

/** How long printed PDFs are kept before cleanup deletes them (FR-13). */
enum class Retention(val hours: Int, val checkIntervalMs: Long) {
    // The check interval is how often the cleanup job runs. Android's minimum is 15 minutes.
    ONE_HOUR(1, TimeUnit.MINUTES.toMillis(15)),
    ONE_DAY(24, TimeUnit.HOURS.toMillis(1)),
    ONE_WEEK(24 * 7, TimeUnit.HOURS.toMillis(6));

    val millis: Long get() = TimeUnit.HOURS.toMillis(hours.toLong())

    /**
     * True if a file last modified at [lastModified] has passed this retention period at [now].
     * Both are UTC epoch milliseconds, so time zones don't matter. A modification time more than one
     * period in the future means the clock was set back; no real file is that new, so it counts as expired.
     */
    fun isExpired(lastModified: Long, now: Long): Boolean =
        lastModified < now - millis || lastModified > now + millis

    companion object {
        val DEFAULT = ONE_DAY
        fun fromHours(hours: Int): Retention = entries.firstOrNull { it.hours == hours } ?: DEFAULT
    }
}

/** App settings, stored in SharedPreferences. Named to match the spec; not android.provider.Settings. */
object Settings {
    private const val PREFS = "settings"
    private const val KEY_RETENTION_HOURS = "retention_hours"

    fun retention(context: Context): Retention =
        Retention.fromHours(prefs(context).getInt(KEY_RETENTION_HOURS, Retention.DEFAULT.hours))

    fun setRetention(context: Context, retention: Retention) {
        prefs(context).edit().putInt(KEY_RETENTION_HOURS, retention.hours).apply()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
