package com.spaceklippe.printtoapp

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.InputStream

/** Where printed PDFs live: the app's private cache, under prints/. Nothing is written anywhere else. */
object PrintFiles {
    private const val DIR = "prints"

    fun dir(context: Context): File = File(context.cacheDir, DIR).apply { mkdirs() }

    /**
     * A new, unused file named by time, e.g. "2026-11-30-161814-print-to-app.pdf".
     * Pinned printers (M4) pass the target app's name: "...-print-to-app-claude.pdf".
     * Naming rules live in [FileNames].
     * The print job title is not used: it often contains account names or email addresses.
     */
    fun newFile(context: Context, target: String? = null, now: Long = System.currentTimeMillis()): File {
        val dir = dir(context)
        return File(dir, FileNames.unique(FileNames.base(now, target)) { File(dir, it).exists() })
    }

    /** Saves a print job's document as a new PDF in the cache. */
    fun save(context: Context, input: InputStream, target: String? = null): File {
        val file = newFile(context, target)
        try {
            file.outputStream().use { output -> input.copyTo(output) }
        } catch (e: Throwable) {
            file.delete()
            throw e
        }
        return file
    }

    /** Looks up a file by bare name; rejects anything that could escape the prints folder. */
    fun resolve(context: Context, name: String): File? {
        if (!FileNames.isSafe(name)) return null
        return File(dir(context), name).takeIf { it.isFile }
    }

    fun uri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    /** All stored PDFs. */
    fun files(context: Context): List<File> = dir(context).listFiles()?.filter { it.isFile } ?: emptyList()

    fun hasFiles(context: Context): Boolean = files(context).isNotEmpty()

    /** Total size of stored PDFs, in bytes. */
    fun cacheSize(context: Context): Long = files(context).sumOf { it.length() }

    /** Deletes files older than the retention setting, and their notifications if still showing. */
    fun deleteExpired(context: Context) {
        val retention = Settings.retention(context)
        val now = System.currentTimeMillis()
        files(context).forEach {
            if (retention.isExpired(it.lastModified(), now) && it.delete()) Notifications.cancel(context, it.name)
        }
    }

    /** Clear all (FR-15): deletes every stored PDF and removes all "ready" notifications. */
    fun clearAll(context: Context) {
        files(context).forEach { it.delete() }
        Notifications.cancelAll(context)
    }
}
