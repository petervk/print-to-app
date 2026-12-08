package com.spaceklippe.printtoapp

import android.content.Context
import android.net.Uri
import android.system.ErrnoException
import android.system.OsConstants
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Where printed PDFs live: the app's private files folder, under prints/. Nothing is written anywhere else.
 * Not the cache: Android clears an app's cache when storage runs low, which deleted a just-saved PDF (#137).
 */
object PrintFiles {
    private const val DIR = "prints"

    /** Marks a file still being written. Such files aren't stored PDFs yet. */
    private const val TEMP_SUFFIX = ".part"

    /** Temporary files of saves running in this process; any other temporary file is an orphan. */
    private val writing: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun dir(context: Context): File {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        moveFromCache(context, dir)
        return dir
    }

    /**
     * Versions up to 0.3.0 saved PDFs under cache/prints. Moves them over so they keep their expiry
     * (renaming keeps the modified time). A no-op once the old folder is gone.
     */
    private fun moveFromCache(context: Context, dir: File) {
        val old = File(context.cacheDir, DIR)
        val oldFiles = old.listFiles() ?: return
        oldFiles.filter { it.isFile }.forEach { it.renameTo(File(dir, it.name)) }
        old.delete()
    }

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

    /**
     * Saves a print job's document as a new PDF in the prints folder. It is written under a temporary name
     * and renamed once complete, so a half-written PDF is never counted, shared or deleted.
     */
    fun save(context: Context, input: InputStream, target: String? = null): File {
        val file = newFile(context, target)
        val temp = File(file.path + TEMP_SUFFIX)
        writing.add(temp.name)
        try {
            val bytes = temp.outputStream().use { output -> input.copyTo(output) }
            if (bytes == 0L) throw IOException(context.getString(R.string.error_print_failed))
            if (!temp.renameTo(file)) throw IOException("Could not rename ${temp.name}")
        } finally {
            // Does nothing after a successful rename.
            temp.delete()
            writing.remove(temp.name)
        }
        return file
    }

    /**
     * The message a failed print job shows, as a string resource. Never the exception's own text, which
     * is technical and can hold file paths. A full phone gets its own message (FR-19).
     */
    fun failureMessage(error: Throwable): Int =
        if (isOutOfSpace(error)) R.string.error_storage_full else R.string.error_print_failed

    /** Android reports a full disk as errno ENOSPC, wrapped in the IOException that a write throws. */
    private fun isOutOfSpace(error: Throwable): Boolean =
        generateSequence(error) { it.cause }.take(10).any {
            (it is ErrnoException && it.errno == OsConstants.ENOSPC) || it.message?.contains("ENOSPC") == true
        }

    /** Looks up a file by bare name; rejects anything that could escape the prints folder. */
    fun resolve(context: Context, name: String): File? {
        if (!FileNames.isSafe(name) || name.endsWith(TEMP_SUFFIX)) return null
        return File(dir(context), name).takeIf { it.isFile }
    }

    fun uri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    /** All stored PDFs. */
    fun files(context: Context): List<File> =
        dir(context).listFiles()?.filter { it.isFile && !it.name.endsWith(TEMP_SUFFIX) } ?: emptyList()

    fun hasFiles(context: Context): Boolean = files(context).isNotEmpty()

    /** Total size of stored PDFs, in bytes. */
    fun cacheSize(context: Context): Long = files(context).sumOf { it.length() }

    /**
     * Deletes files older than the retention setting, and their notifications if still showing.
     * Also removes temporary files left behind by a process that died while saving.
     */
    fun deleteExpired(context: Context) {
        dir(context).listFiles()
            ?.filter { it.name.endsWith(TEMP_SUFFIX) && it.name !in writing }
            ?.forEach { it.delete() }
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
