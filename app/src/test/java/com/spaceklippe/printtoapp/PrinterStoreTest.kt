package com.spaceklippe.printtoapp

import com.spaceklippe.printtoapp.TestPrints.context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** FR-2 and FR-3: add, rename and delete pinned printers; spot an uninstalled target. */
@RunWith(RobolectricTestRunner::class)
class PrinterStoreTest {

    private fun claude(): Target {
        TestPrints.installShareTarget("com.example.claude", "Claude")
        return TestPrints.target("com.example.claude")
    }

    @Test
    fun startsEmpty() {
        assertTrue(PrinterStore.all(context).isEmpty())
    }

    @Test
    fun addStoresTheTargetAndSurvivesReload() {
        val target = claude()
        val printer = PrinterStore.add(context, "Work Claude", target)

        assertEquals("Work Claude", printer.name)
        assertEquals("Claude", printer.app)
        assertEquals(target.component, printer.component())
        assertEquals(listOf(printer), PrinterStore.all(context))
        assertEquals(printer, PrinterStore.get(context, printer.id))
    }

    @Test
    fun blankNameFallsBackToTheTargetsDefault() {
        assertEquals("Claude", PrinterStore.add(context, "  ", claude()).name)
        assertEquals("Claude", PrinterStore.add(context, null, claude()).name)
    }

    @Test
    fun eachPrinterGetsItsOwnStableId() {
        val target = claude()
        val first = PrinterStore.add(context, "A", target)
        val second = PrinterStore.add(context, "B", target)
        assertNotEquals(first.id, second.id)

        PrinterStore.rename(context, first.id, "Renamed")
        assertEquals(first.id, PrinterStore.all(context).first().id)
    }

    @Test
    fun renameChangesOnlyTheName() {
        val printer = PrinterStore.add(context, "Old", claude())

        assertTrue(PrinterStore.rename(context, printer.id, "  New  "))
        assertEquals(printer.copy(name = "New"), PrinterStore.get(context, printer.id))
    }

    @Test
    fun renameToBlankKeepsTheOldName() {
        val printer = PrinterStore.add(context, "Keep", claude())
        PrinterStore.rename(context, printer.id, "   ")
        assertEquals("Keep", PrinterStore.get(context, printer.id)!!.name)
    }

    @Test
    fun renameAndDeleteOfUnknownIdChangeNothing() {
        val printer = PrinterStore.add(context, "Claude", claude())
        assertFalse(PrinterStore.rename(context, "missing", "x"))
        assertFalse(PrinterStore.delete(context, "missing"))
        assertEquals(listOf(printer), PrinterStore.all(context))
    }

    @Test
    fun deleteRemovesOnlyThatPrinter() {
        val target = claude()
        val keep = PrinterStore.add(context, "Keep", target)
        val drop = PrinterStore.add(context, "Drop", target)

        assertTrue(PrinterStore.delete(context, drop.id))
        assertEquals(listOf(keep), PrinterStore.all(context))
        assertNull(PrinterStore.get(context, drop.id))
    }

    @Test
    fun installedTargetIsAvailable() {
        val printer = PrinterStore.add(context, "Claude", claude())
        assertEquals(TargetStatus.AVAILABLE, PrinterStore.status(context, printer))
    }

    @Test
    fun uninstalledTargetIsMissing() {
        val printer = PrinterStore.add(context, "Claude", claude())
        TestPrints.uninstall("com.example.claude")
        assertEquals(TargetStatus.MISSING, PrinterStore.status(context, printer))
    }

    /** #57: an update keeps the activity but drops its PDF share filter. */
    @Test
    fun targetWithoutItsPdfFilterIsNotAccepting() {
        val printer = PrinterStore.add(context, "Claude", claude())
        TestPrints.dropPdfFilter(printer.component())

        assertEquals(TargetStatus.NOT_ACCEPTING, PrinterStore.status(context, printer))
        assertFalse(PrinterStore.isAvailable(context, printer))
    }

    /** #57: an update keeps the activity and filter but stops exporting it, so other apps can't start it. */
    @Test
    fun unexportedTargetIsNotAccepting() {
        val printer = PrinterStore.add(context, "Claude", claude())
        TestPrints.unexport(printer.component())

        assertEquals(TargetStatus.NOT_ACCEPTING, PrinterStore.status(context, printer))
        assertFalse(PrinterStore.isAvailable(context, printer))
    }

    @Test
    fun uninstalledTargetIsNoLongerAvailable() {
        val printer = PrinterStore.add(context, "Claude", claude())
        assertTrue(PrinterStore.isAvailable(context, printer))

        TestPrints.uninstall("com.example.claude")

        assertFalse(PrinterStore.isAvailable(context, printer))
        assertEquals("the printer stays, flagged, in case the app comes back", listOf(printer), PrinterStore.all(context))
    }
}
