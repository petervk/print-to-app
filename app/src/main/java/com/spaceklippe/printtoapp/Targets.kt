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

/** Whether a pinned printer's target can still take a PDF (FR-3, #57). */
internal enum class TargetStatus {
    AVAILABLE,

    /** The app, or that share activity, is gone. */
    MISSING,

    /** Still installed, but no longer takes a shared PDF (not exported, or its PDF share filter is gone). */
    NOT_ACCEPTING,
}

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

    /** The icon of [component], as the share sheet and picker show it; null if it is no longer installed (#90). */
    fun icon(context: Context, component: ComponentName): Drawable? =
        try {
            context.packageManager.getActivityIcon(component)
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }

    /**
     * Whether [component] is installed and still takes a shared PDF: an app update can keep the activity
     * but stop exporting it or drop its PDF share filter (#57).
     */
    @Suppress("DEPRECATION")
    fun status(context: Context, component: ComponentName): TargetStatus {
        val pm = context.packageManager
        val info = try {
            pm.getActivityInfo(component, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            return TargetStatus.MISSING
        }
        if (!info.exported) return TargetStatus.NOT_ACCEPTING
        val send = Intent(Intent.ACTION_SEND).setType(MIME_PDF).setPackage(component.packageName)
        val accepts = pm.queryIntentActivities(send, 0).any { it.activityInfo.name == component.className }
        return if (accepts) TargetStatus.AVAILABLE else TargetStatus.NOT_ACCEPTING
    }
}
