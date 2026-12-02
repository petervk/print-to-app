package com.spaceklippe.printtoapp

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable

/** An installed share activity that accepts a PDF: a possible pinned-printer target. */
internal class Target(
    val component: ComponentName,
    val appLabel: String,
    val activityLabel: String,
    val defaultName: String,
    val icon: Drawable,
)

/** Finds apps that accept `ACTION_SEND` with `application/pdf` (needs the manifest `<queries>` on Android 11+). */
internal object Targets {
    private const val MIME_PDF = "application/pdf"

    /** Every such share activity, one entry each, sorted by app then activity label. */
    @Suppress("DEPRECATION") // The flags-as-int overloads work on every SDK we support.
    fun query(context: Context): List<Target> {
        val pm = context.packageManager
        val send = Intent(Intent.ACTION_SEND).setType(MIME_PDF)
        val found = pm.queryIntentActivities(send, 0).filter { it.activityInfo.packageName != context.packageName }
        val perPackage = found.groupingBy { it.activityInfo.packageName }.eachCount()
        return found
            .map { info ->
                val activity = info.activityInfo
                val appLabel = activity.applicationInfo?.loadLabel(pm)?.toString() ?: activity.packageName
                val activityLabel = info.loadLabel(pm).toString()
                Target(
                    component = ComponentName(activity.packageName, activity.name),
                    appLabel = appLabel,
                    activityLabel = activityLabel,
                    defaultName = PinnedPrinter.defaultName(appLabel, activityLabel, (perPackage[activity.packageName] ?: 0) > 1),
                    icon = info.loadIcon(pm),
                )
            }
            .distinctBy { it.component }
            .sortedBy { it.appLabel.lowercase() + "\u0000" + it.activityLabel.lowercase() }
    }

    /** True if [component] is still installed and visible to this app. */
    @Suppress("DEPRECATION")
    fun isInstalled(context: Context, component: ComponentName): Boolean =
        try {
            context.packageManager.getActivityInfo(component, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
}
