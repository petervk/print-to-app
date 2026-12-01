package com.petervk.printtoshare

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * File naming for printed PDFs (FR-8). Pure logic with no Android dependencies, so it is
 * covered by plain JVM tests; [PrintFiles] applies it to the cache folder.
 */
internal object FileNames {
    private const val APP_SUFFIX = "print-to-share"
    private const val EXTENSION = ".pdf"
    private val NON_SLUG = Regex("[^a-z0-9]+")

    /**
     * Base name without extension or de-duplication, e.g. "2026-11-30-161814-print-to-share",
     * or "2026-11-30-161814-print-to-share-claude" for a pinned printer whose target is "Claude".
     * The print job title is never used: it often contains account names or email addresses.
     */
    fun base(timeMillis: Long, target: String? = null, timeZone: TimeZone = TimeZone.getDefault()): String {
        val format = SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US).apply { this.timeZone = timeZone }
        val suffix = slug(target)?.let { "-$it" } ?: ""
        return "${format.format(Date(timeMillis))}-$APP_SUFFIX$suffix"
    }

    /** "<base>.pdf", or "<base>-2.pdf", "<base>-3.pdf"… if [exists] says the name is taken. */
    fun unique(base: String, exists: (String) -> Boolean): String {
        var name = "$base$EXTENSION"
        var n = 2
        while (exists(name)) {
            name = "$base-$n$EXTENSION"
            n++
        }
        return name
    }

    /** True for a bare file name that can't escape the prints folder. */
    fun isSafe(name: String): Boolean =
        name.isNotEmpty() && !name.contains('/') && !name.contains('\\') && !name.startsWith(".")

    /** "Claude" -> "claude", "Google Drive" -> "google-drive"; null if nothing usable is left. */
    fun slug(name: String?): String? =
        name
            ?.lowercase(Locale.US)
            ?.replace(NON_SLUG, "-")
            ?.trim('-')
            ?.take(40)
            ?.trimEnd('-')
            ?.takeIf { it.isNotEmpty() }
}
