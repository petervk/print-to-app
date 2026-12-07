package com.spaceklippe.printtoapp

import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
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

    /**
     * Installs a fake app whose activities accept a PDF via `ACTION_SEND`. [activities] maps each
     * activity class name to its label (null for none, so the app's label shows). Returns the components.
     */
    fun installShareTarget(
        packageName: String,
        appLabel: String,
        activities: Map<String, String?> = mapOf("$packageName.ShareActivity" to null),
    ): List<ComponentName> {
        val app = ApplicationInfo().apply {
            this.packageName = packageName
            nonLocalizedLabel = appLabel
            flags = ApplicationInfo.FLAG_INSTALLED
        }
        val infos = activities.map { (className, label) ->
            ActivityInfo().apply {
                name = className
                this.packageName = packageName
                applicationInfo = app
                exported = true
                enabled = true
                nonLocalizedLabel = label
            }
        }
        val packages = shadowOf(context.packageManager)
        val filter = IntentFilter(Intent.ACTION_SEND).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addDataType("application/pdf")
        }
        return infos.map { info ->
            val component = ComponentName(packageName, info.name)
            // addActivityIfNotPresent creates the package and activity; addOrUpdateActivity then
            // swaps in our ActivityInfo (labels, exported) before the intent filter is attached.
            packages.addActivityIfNotPresent(component)
            packages.addOrUpdateActivity(info)
            packages.addIntentFilterForActivity(component, filter)
            component
        }.also {
            // Queries return the package's own ApplicationInfo, so the app label goes there.
            packages.getInternalMutablePackageInfo(packageName).applicationInfo!!.nonLocalizedLabel = appLabel
        }
    }

    /** Removes [component]'s PDF share filter, as an app update might (#57). */
    fun dropPdfFilter(component: ComponentName) = shadowOf(context.packageManager).clearIntentFilterForActivity(component)

    /** Stops exporting [component], as an app update might (#57). It keeps its PDF share filter. */
    @Suppress("DEPRECATION")
    fun unexport(component: ComponentName) {
        val info = context.packageManager.getActivityInfo(component, 0)
        info.exported = false
        shadowOf(context.packageManager).addOrUpdateActivity(info)
    }

    /** Uninstalls a package added by [installShareTarget]. */
    fun uninstall(packageName: String) = shadowOf(context.packageManager).removePackage(packageName)

    /** The first target [Targets.query] finds in [packageName]. */
    fun target(packageName: String): Target = Targets.query(context).first { it.component.packageName == packageName }

    /** Clicks a dialog button and lets the main looper deliver the click (dialogs post it as a message). */
    fun clickDialogButton(dialog: android.app.AlertDialog, which: Int) {
        dialog.getButton(which).performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }
}
