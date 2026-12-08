package com.spaceklippe.printtoapp

import android.system.ErrnoException
import android.system.OsConstants
import com.spaceklippe.printtoapp.TestPrints.HOUR
import com.spaceklippe.printtoapp.TestPrints.context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

/** The saved-PDF folder: naming on disk, expiry (FR-16), Clear all (FR-15) and path safety. */
@RunWith(RobolectricTestRunner::class)
class PrintFilesTest {

    @Before
    fun resetFileProvider() = TestPrints.resetFileProviderCache()

    @Test
    fun filesLiveInPrivateFilesPrints() {
        assertEquals(File(context.filesDir, "prints"), PrintFiles.dir(context))
    }

    @Test
    fun pdfsSavedInTheOldCacheFolderMoveOverOnFirstUse() {
        val old = File(context.cacheDir, "prints").apply { mkdirs() }
        File(old, "2026-12-01-101010-print-to-app.pdf").writeText("old")

        val names = PrintFiles.files(context).map { it.name }

        assertEquals(listOf("2026-12-01-101010-print-to-app.pdf"), names)
        assertEquals("old", File(context.filesDir, "prints/2026-12-01-101010-print-to-app.pdf").readText())
        assertFalse(File(old, "2026-12-01-101010-print-to-app.pdf").exists())
    }

    @Test
    fun newFileIsDeDuplicatedOnDisk() {
        val now = System.currentTimeMillis()
        val first = PrintFiles.newFile(context, now = now).apply { writeText("1") }
        val second = PrintFiles.newFile(context, now = now).apply { writeText("2") }
        val pinned = PrintFiles.newFile(context, "Claude", now)

        assertTrue(first.name.matches(Regex("""\d{4}-\d{2}-\d{2}-\d{6}-print-to-app\.pdf""")))
        assertEquals(first.name.removeSuffix(".pdf") + "-2.pdf", second.name)
        assertEquals(first.name.removeSuffix(".pdf") + "-claude.pdf", pinned.name)
    }

    @Test
    fun deleteExpiredKeepsFreshFilesAndCancelsExpiredNotifications() {
        val old = TestPrints.print(ageMs = 25 * HOUR)
        val fresh = TestPrints.print(ageMs = 23 * HOUR)
        assertEquals(2, TestPrints.notificationCount())

        PrintFiles.deleteExpired(context)

        assertFalse(old.exists())
        assertTrue(fresh.exists())
        assertEquals(1, TestPrints.notificationCount())
    }

    @Test
    fun deleteExpiredFollowsRetentionSetting() {
        val file = TestPrints.add(ageMs = 2 * HOUR)
        PrintFiles.deleteExpired(context)
        assertTrue(file.exists())

        Settings.setRetention(context, Retention.ONE_HOUR)
        PrintFiles.deleteExpired(context)
        assertFalse(file.exists())
    }

    @Test
    fun clearAllDeletesFilesAndNotifications() {
        TestPrints.print()
        TestPrints.print()
        assertEquals(2, PrintFiles.files(context).size)

        PrintFiles.clearAll(context)

        assertFalse(PrintFiles.hasFiles(context))
        assertEquals(0, TestPrints.notificationCount())
    }

    @Test
    fun cacheSizeSumsFiles() {
        TestPrints.add().writeBytes(ByteArray(1000))
        TestPrints.add().writeBytes(ByteArray(234))
        assertEquals(1234L, PrintFiles.cacheSize(context))
    }

    @Test
    fun resolveFindsOnlyFilesInsideThePrintsFolder() {
        val file = TestPrints.add()
        File(context.cacheDir, "outside.pdf").writeText("x")

        assertEquals(file, PrintFiles.resolve(context, file.name))
        assertNull(PrintFiles.resolve(context, "../outside.pdf"))
        assertNull(PrintFiles.resolve(context, "missing.pdf"))
        assertNull(PrintFiles.resolve(context, ""))
    }

    @Test
    fun uriGoesThroughTheFileProvider() {
        TestPrints.assumeFileProviderPaths()
        val file = TestPrints.add()
        val uri = PrintFiles.uri(context, file)
        assertEquals("content", uri.scheme)
        assertEquals("${context.packageName}.files", uri.authority)
        assertEquals("/prints/${file.name}", uri.path)
    }

    @Test
    fun saveWritesTheDocumentToANewPdf() {
        val file = PrintFiles.save(context, "%PDF-1.4 test".byteInputStream())

        assertEquals("%PDF-1.4 test", file.readText())
        assertEquals(listOf(file), PrintFiles.files(context))
    }

    @Test
    fun aFailedSaveLeavesNoFile() {
        assertThrows(IOException::class.java) { PrintFiles.save(context, failingPartWay()) }

        assertEquals(emptyList<String>(), PrintFiles.dir(context).list().orEmpty().toList())
    }

    @Test
    fun deleteAllDuringASaveDoesNotLoseTheNewPdf() {
        var countedWhileSaving = -1
        val input = object : FilterInputStream("%PDF-1.4 test".byteInputStream()) {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (countedWhileSaving < 0) {
                    countedWhileSaving = PrintFiles.files(context).size
                    PrintFiles.clearAll(context)
                }
                return super.read(b, off, len)
            }
        }

        val file = PrintFiles.save(context, input)

        assertEquals(0, countedWhileSaving)
        assertEquals("%PDF-1.4 test", file.readText())
    }

    @Test
    fun deleteExpiredRemovesATemporaryFileLeftByADeadProcess() {
        val orphan = TestPrints.add(name = "2026-11-30-161814-print-to-app.pdf.part")

        PrintFiles.deleteExpired(context)

        assertFalse(orphan.exists())
    }

    @Test
    fun deleteExpiredKeepsTheTemporaryFileOfASaveInProgress() {
        val input = object : FilterInputStream("%PDF-1.4 test".byteInputStream()) {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                PrintFiles.deleteExpired(context)
                return super.read(b, off, len)
            }
        }

        assertEquals("%PDF-1.4 test", PrintFiles.save(context, input).readText())
    }

    @Test
    fun anEmptyDocumentIsAFailedSave() {
        assertThrows(IOException::class.java) { PrintFiles.save(context, "".byteInputStream()) }

        assertEquals(emptyList<String>(), PrintFiles.dir(context).list().orEmpty().toList())
    }

    private fun message(error: Throwable): String = context.getString(PrintFiles.failureMessage(error))

    @Test
    fun runningOutOfSpaceSaysThePhoneIsFull() {
        // What a FileOutputStream write throws on Android when storage is full.
        val full = IOException("write failed: ENOSPC (No space left on device)", ErrnoException("write", OsConstants.ENOSPC))

        assertEquals("Your phone is out of space. Delete some files, then print again.", message(full))
    }

    @Test
    fun otherFailuresShowThePlainMessageNotTheExceptionText() {
        assertEquals("The PDF could not be saved. Try again.", message(IOException("Could not rename x.pdf.part")))
        assertEquals("The PDF could not be saved. Try again.", message(SecurityException("Permission denied")))
    }

    /** Gives a few bytes, then fails, like a copy that is cut off. */
    private fun failingPartWay(): InputStream = object : InputStream() {
        private var sent = 0
        override fun read(): Int = if (sent++ < 4) 'x'.code else throw IOException("cut off")
    }
}
