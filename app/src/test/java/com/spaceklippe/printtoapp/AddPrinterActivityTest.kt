package com.spaceklippe.printtoapp

import android.app.AlertDialog
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import com.spaceklippe.printtoapp.TestPrints.context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowAlertDialog

/** The target picker screen: list the apps, name the printer, save it. */
@RunWith(RobolectricTestRunner::class)
class AddPrinterActivityTest {

    private fun open(): AddPrinterActivity = Robolectric.buildActivity(AddPrinterActivity::class.java).setup().get()

    private fun AddPrinterActivity.list(): ListView = findViewById(R.id.list_targets)

    private fun View.editText(): EditText? =
        this as? EditText ?: (this as? ViewGroup)?.let { group -> (0 until group.childCount).firstNotNullOfOrNull { group.getChildAt(it).editText() } }

    @Test
    fun listsInstalledTargets() {
        TestPrints.installShareTarget("com.example.claude", "Claude")
        TestPrints.installShareTarget("com.example.drive", "Drive")
        val activity = open()

        assertEquals(2, activity.list().count)
        val first = activity.list().adapter.getView(0, null, activity.list())
        assertEquals("Claude", first.findViewById<TextView>(R.id.text_target_name).text.toString())
        assertEquals(View.GONE, activity.findViewById<TextView>(R.id.text_no_targets).visibility)
    }

    @Test
    fun noTargetsShowsAMessage() {
        val activity = open()
        assertEquals(0, activity.list().count)
        assertEquals(View.VISIBLE, activity.findViewById<TextView>(R.id.text_no_targets).visibility)
    }

    @Test
    fun pickingATargetAsksForANameDefaultingToTheApp() {
        TestPrints.installShareTarget("com.example.claude", "Claude")
        val activity = open()

        activity.list().performItemClick(null, 0, 0)

        assertEquals("Claude", ShadowAlertDialog.getLatestAlertDialog().window!!.decorView.editText()!!.text.toString())
        assertTrue("nothing is saved until the dialog is confirmed", PrinterStore.all(context).isEmpty())
    }

    @Test
    fun savingAddsThePrinterAndClosesTheScreen() {
        val component = TestPrints.installShareTarget("com.example.claude", "Claude").single()
        val activity = open()
        activity.list().performItemClick(null, 0, 0)

        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        dialog.window!!.decorView.editText()!!.setText("Work Claude")
        TestPrints.clickDialogButton(dialog, AlertDialog.BUTTON_POSITIVE)

        val printer = PrinterStore.all(context).single()
        assertEquals("Work Claude", printer.name)
        assertEquals(component, printer.component())
        assertTrue(activity.isFinishing)
    }

    @Test
    fun cancellingAddsNothing() {
        TestPrints.installShareTarget("com.example.claude", "Claude")
        val activity = open()
        activity.list().performItemClick(null, 0, 0)

        TestPrints.clickDialogButton(ShadowAlertDialog.getLatestAlertDialog(), AlertDialog.BUTTON_NEGATIVE)

        assertTrue(PrinterStore.all(context).isEmpty())
    }
}
