package com.petervk.printtoshare

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.widget.EditText

/** A small dialog asking for a printer name, prefilled with [initial]. [onSave] gets the text as typed. */
internal object NameDialog {
    fun show(activity: Activity, title: Int, initial: String, onSave: (String) -> Unit) {
        val field = EditText(activity).apply {
            setText(initial)
            setSelection(text.length)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setSingleLine()
        }
        val pad = (24 * activity.resources.displayMetrics.density).toInt()
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setView(field, pad, pad / 2, pad, 0)
            .setPositiveButton(R.string.button_save) { _, _ -> onSave(field.text.toString()) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
