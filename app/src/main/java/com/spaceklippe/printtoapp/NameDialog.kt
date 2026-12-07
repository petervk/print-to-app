package com.spaceklippe.printtoapp

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout

/** A small dialog asking for a printer name, prefilled with [initial]. [onSave] gets the text as typed. */
internal object NameDialog {
    fun show(activity: Activity, title: Int, initial: String, onSave: (String) -> Unit) {
        val field = EditText(activity).apply {
            setText(initial)
            setSelection(text.length)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setSingleLine()
            // The Material default is 45dp; 48dp is the minimum touch target (#132).
            minHeight = (48 * activity.resources.displayMetrics.density).toInt()
        }
        val pad = (24 * activity.resources.displayMetrics.density).toInt()
        // The builder has no padded setView, so wrap the field in a padded container.
        val container = FrameLayout(activity).apply {
            setPadding(pad, pad / 2, pad, 0)
            addView(field)
        }
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setView(container)
            .setPositiveButton(R.string.button_save) { _, _ -> onSave(field.text.toString()) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
