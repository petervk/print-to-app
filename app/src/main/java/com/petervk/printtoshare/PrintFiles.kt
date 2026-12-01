package com.petervk.printtoshare

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Where printed PDFs live: the app's private cache, under prints/. Nothing is written anywhere else. */
object PrintFiles {
    private const val DIR = "prints"
    private val MAX_AGE_MS = TimeUnit.HOURS.toMillis(24)
    private val NON_SLUG = Regex("[^a-z0-9]+")

    fun dir(context: Context): File = File(context.cacheDir, DIR).apply { mkdirs() }

    /**
     * A new, unused file named by time, e.g. "2026-11-30-161814-print-to-share.pdf".
     * Pinned printers (M2) pass the target app's name: "...-print-to-share-claude.pdf".
     * The print job title is not used: it often contains account names or email addresses.
     */
    fun newFile(context: Context, target: String? = null): File {
        val stamp = SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US).format(Date())
        val suffix = slug(target)?.let { "-$it" } ?: ""
        val base = "$stamp-print-to-share$suffix"
        val dir = dir(context)
        var file = File(dir, "$base.pdf")
        var n = 2
        while (file.exists()) {
            file = File(dir, "$base-$n.pdf")
            n++
        }
        return file
    }

    /** Looks up a file by bare name; rejects anything that could escape the prints folder. */
    fun resolve(context: Context, name: String): File? {
        if (name.contains('/') || name.contains('\\') || name.startsWith(".")) return null
        return File(dir(context), name).takeIf { it.isFile }
    }

    fun uri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    fun deleteExpired(context: Context) {
        val cutoff = System.currentTimeMillis() - MAX_AGE_MS
        dir(context).listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
    }

    /** "Claude" -> "claude", "Google Drive" -> "google-drive"; null if nothing usable is left. */
    internal fun slug(name: String?): String? =
        name
            ?.lowercase(Locale.US)
            ?.replace(NON_SLUG, "-")
            ?.trim('-')
            ?.take(40)
            ?.trimEnd('-')
            ?.takeIf { it.isNotEmpty() }
}
