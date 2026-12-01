package com.petervk.printtoshare

import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.Context
import androidx.core.content.FileProvider
import org.junit.Assume.assumeTrue
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File

/** Shared helpers for the Robolectric tests. */
internal object TestPrints {
    const val CLEANUP_JOB_ID = 1
    const val HOUR = 60 * 60 * 1000L

    val context: Context get() = RuntimeEnvironment.getApplication()

    /** Writes a small fake PDF into cache/prints, last modified [ageMs] ago. */
    fun add(ageMs: Long = 0, name: String? = null): File {
        val file = if (name != null) File(PrintFiles.dir(context), name) else PrintFiles.newFile(context)
        file.writeBytes("%PDF-1.4\n% test\n".toByteArray())
        check(file.setLastModified(System.currentTimeMillis() - ageMs))
        return file
    }

    /** Adds a file and posts its "ready" notification, as a finished print job does. */
    fun print(ageMs: Long = 0, title: String = "Test page"): File =
        add(ageMs).also { Notifications.showReady(context, it, title) }

    fun cleanupJob(): JobInfo? = context.getSystemService(JobScheduler::class.java).getPendingJob(CLEANUP_JOB_ID)

    /**
     * Skips a test that builds a `content://` URI when it runs on Windows. FileProvider checks that a
     * file is inside its root with `path.startsWith(root + '/')`, and Windows paths use `\`, so every
     * URI fails there with "Failed to find configured root". Phones and CI (Linux) are unaffected,
     * so these tests still run in CI.
     */
    fun assumeFileProviderPaths() = assumeTrue(
        "FileProvider only handles '/' paths; this test runs in CI (Linux), not on Windows",
        File.separatorChar == '/',
    )

    /**
     * FileProvider caches its configured roots in a static map keyed by authority, but Robolectric
     * gives every test a new data directory. Without this, the second test to build a URI resolves
     * against the first test's cache folder and fails with "Failed to find configured root".
     */
    fun resetFileProviderCache() {
        val field = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
        (field.get(null) as MutableMap<*, *>).clear()
    }

    fun notificationCount(): Int =
        shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.size
}
