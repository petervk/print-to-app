package com.spaceklippe.printtoapp

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import com.spaceklippe.printtoapp.TestPrints.context
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlertDialog
import java.util.concurrent.Executor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Dialogs must be readable in light and dark mode: every piece of text, including the
 * buttons, needs at least 4.5:1 contrast with the dialog's background (WCAG 2.1 AA, 1.4.3).
 */
@RunWith(RobolectricTestRunner::class)
class DialogContrastTest {

    @Test
    fun nameDialogIsReadableInLightMode() = assertReadable(openNameDialog())

    @Test
    @Config(qualifiers = "night")
    fun nameDialogIsReadableInDarkMode() = assertReadable(openNameDialog())

    @Test
    fun deleteDialogIsReadableInLightMode() = assertReadable(openDeleteDialog())

    @Test
    @Config(qualifiers = "night")
    fun deleteDialogIsReadableInDarkMode() = assertReadable(openDeleteDialog())

    private fun openNameDialog(): AlertDialog {
        TestPrints.installShareTarget("com.example.claude", "Claude")
        // The picker loads its list on AddPrinterActivity.loader (#63). Run it on the test thread, and
        // deliver its result to the main thread, so the list is filled before the click.
        val defaultLoader = AddPrinterActivity.loader
        AddPrinterActivity.loader = Executor { it.run() }
        val activity = try {
            Robolectric.buildActivity(AddPrinterActivity::class.java).setup().get()
        } finally {
            AddPrinterActivity.loader = defaultLoader
        }
        shadowOf(Looper.getMainLooper()).idle()
        activity.findViewById<android.widget.ListView>(R.id.list_targets).performItemClick(null, 0, 0)
        return ShadowAlertDialog.getLatestAlertDialog()
    }

    private fun openDeleteDialog(): AlertDialog {
        TestPrints.installShareTarget("com.example.claude", "Claude")
        PrinterStore.add(context, "Claude", TestPrints.target("com.example.claude"))
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        activity.findViewById<ViewGroup>(R.id.list_pinned).getChildAt(0)
            .findViewById<View>(R.id.button_pinned_menu).performClick()
        org.robolectric.shadows.ShadowPopupMenu.getLatestPopupMenu().menu.performIdentifierAction(R.id.action_delete, 0)
        return ShadowAlertDialog.getLatestAlertDialog()
    }

    private fun assertReadable(dialog: AlertDialog) {
        val background = dialog.window!!.decorView.background.solidColor()
        val texts = dialog.window!!.decorView.textViews().filter { it.isShown && it.text.isNotEmpty() }
        assertTrue("the dialog shows some text", texts.isNotEmpty())
        texts.forEach { view ->
            val ratio = contrast(view.currentTextColor, background)
            assertTrue(
                "\"${view.text}\" (${view.javaClass.simpleName}) has contrast %.2f:1 on its background, needs 4.5:1".format(ratio),
                ratio >= 4.5,
            )
        }
    }

    private fun View.textViews(): List<TextView> = when (this) {
        is TextView -> listOf(this)
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).textViews() }
        else -> emptyList()
    }

    /** The fill colour of a dialog window background: a colour, or a shape inside an inset. */
    private fun Drawable.solidColor(): Int = when (this) {
        is ColorDrawable -> color
        is GradientDrawable -> color!!.defaultColor
        is InsetDrawable -> drawable!!.solidColor()
        is DrawableWrapper -> drawable!!.solidColor()
        else -> error("unexpected dialog background ${javaClass.name}")
    }

    /** WCAG 2.1 contrast ratio between two opaque colours. */
    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun luminance(color: Int): Double {
        fun channel(c: Int): Double {
            val s = c / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(Color.red(color)) + 0.7152 * channel(Color.green(color)) + 0.0722 * channel(Color.blue(color))
    }
}
