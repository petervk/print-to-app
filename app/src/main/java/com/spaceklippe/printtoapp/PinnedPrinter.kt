package com.spaceklippe.printtoapp

import android.content.ComponentName
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * A user-added printer that sends straight to one share activity (FR-2).
 * [app] is the target app's label, used in file names (FR-8); [name] is what the print dialog shows.
 * Pure data and logic, covered by JVM tests; [PrinterStore] keeps the list.
 */
internal data class PinnedPrinter(
    val id: String,
    val name: String,
    val app: String,
    val packageName: String,
    val activityName: String,
) {
    /** The ID passed to `generatePrinterId`: "pin:<uuid>". Stable across renames. */
    val localId: String get() = ID_PREFIX + id

    fun component(): ComponentName = ComponentName(packageName, activityName)

    companion object {
        const val ID_PREFIX = "pin:"
        private const val MAX_NAME = 40

        /** The UUID inside a printer's local ID, or null for Print to App and anything else. */
        fun idFromLocal(localId: String?): String? =
            localId
                ?.takeIf { it.startsWith(ID_PREFIX) }
                ?.removePrefix(ID_PREFIX)
                ?.takeIf { it.isNotEmpty() }

        /** A trimmed, length-limited name, or [fallback] if [name] is blank. */
        fun cleanName(name: String?, fallback: String): String =
            (name?.trim()?.takeIf { it.isNotEmpty() } ?: fallback).take(MAX_NAME).trim()

        /**
         * The suggested printer name: the app's label, or the activity's label when the app has
         * several share activities, so the list tells them apart.
         */
        fun defaultName(appLabel: String, activityLabel: String, appHasSeveralTargets: Boolean): String =
            if (appHasSeveralTargets && activityLabel.isNotBlank()) activityLabel else appLabel
    }
}

/** Text form of the pinned printer list for SharedPreferences: one line per printer, URL-encoded fields. */
internal object PinnedPrinterCodec {
    private const val FIELDS = 5

    fun encode(printers: List<PinnedPrinter>): String =
        printers.joinToString("\n") { p ->
            listOf(p.id, p.name, p.app, p.packageName, p.activityName).joinToString(" ") { URLEncoder.encode(it, "UTF-8") }
        }

    /** Skips malformed lines instead of failing, so one bad entry can't lose the rest. */
    fun decode(text: String?): List<PinnedPrinter> =
        text.orEmpty().lineSequence().mapNotNull { line ->
            val parts = line.split(' ')
            if (parts.size != FIELDS) return@mapNotNull null
            val f = parts.map { URLDecoder.decode(it, "UTF-8") }
            if (f[0].isEmpty() || f[3].isEmpty() || f[4].isEmpty()) return@mapNotNull null
            PinnedPrinter(id = f[0], name = f[1], app = f[2], packageName = f[3], activityName = f[4])
        }.toList()
}
