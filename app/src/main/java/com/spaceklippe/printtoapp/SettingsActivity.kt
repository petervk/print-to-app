package com.spaceklippe.printtoapp

import android.app.Activity
import android.os.Bundle

/** Settings (#84): how long to keep PDFs (FR-13) and the notifications status (FR-18). */
class SettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        title = getString(R.string.title_settings)
    }
}
