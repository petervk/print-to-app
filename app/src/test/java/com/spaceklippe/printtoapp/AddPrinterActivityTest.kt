package com.spaceklippe.printtoapp

import android.app.AlertDialog
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import com.spaceklippe.printtoapp.TestPrints.context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlertDialog
import java.util.concurrent.Executor

/** The target picker screen: list the apps, name the printer, save it. */
@RunWith(RobolectricTestRunner::class)
class AddPrinterActivityTest {

    /** Holds the background target query until [run] is called (#63). */
    private class StepExecutor : Executor {
        val pending = ArrayDeque<Runnable>()
        override fun execute(command: Runnable) {
            pending += command
        }

        /** Runs the queued work, then delivers what it posted to the main thread. */
        fun run() {
            while (pending.isNotEmpty()) pending.removeFirst().run()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private val loader = StepExecutor()
    private lateinit var defaultLoader: Executor

    @Before
    fun useStepExecutor() {
        defaultLoader = AddPrinterActivity.loader
        AddPrinterActivity.loader = loader
    }

    @After
    fun restoreLoader() {
        AddPrinterActivity.loader = defaultLoader
    }

    private fun controller() = Robolectric.buildActivity(AddPrinterActivity::class.java).setup()

    /** Opens the picker and lets the target list finish loading. */
    private fun open(): AddPrinterActivity = controller().get().also { loader.run() }

    private fun AddPrinterActivity.loading(): Int = findViewById<TextView>(R.id.text_loading_targets).visibility

    private fun AddPrinterActivity.noTargets(): Int = findViewById<TextView>(R.id.text_no_targets).visibility

    private fun AddPrinterActivity.list(): ListView = findViewById(R.id.list_targets)

    private fun View.editText(): EditText? =
        this as? EditText ?: (this as? ViewGroup)?.let { group -> (0 until group.childCount).firstNotNullOfOrNull { group.getChildAt(it).editText() } }

    /** #63: the PackageManager query and icon loading don't run while the screen opens. */
    @Test
    fun targetsLoadInTheBackground() {
        TestPrints.installShareTarget("com.example.claude", "Claude")
        val activity = controller().get()

        assertEquals("nothing listed until the query has run", 0, activity.list().count)
        assertEquals(View.VISIBLE, activity.loading())
        assertEquals("not \"no apps\" while still looking", View.GONE, activity.noTargets())

        loader.run()

        assertEquals(1, activity.list().count)
        assertEquals(View.GONE, activity.loading())
    }

    @Test
    fun loadingNoTargetsShowsTheMessageOnlyWhenDone() {
        val activity = controller().get()
        assertEquals(View.GONE, activity.noTargets())

        loader.run()

        assertEquals(View.GONE, activity.loading())
        assertEquals(View.VISIBLE, activity.noTargets())
    }

    /** #63: a result that arrives after the screen is closed is dropped. */
    @Test
    fun resultAfterTheScreenClosesIsIgnored() {
        TestPrints.installShareTarget("com.example.claude", "Claude")
        val controller = controller()
        val activity = controller.get()
        controller.pause().stop().destroy()

        loader.run()

        assertEquals(0, activity.list().count)
    }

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
