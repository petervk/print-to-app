package com.spaceklippe.printtoapp

import android.app.Activity
import android.os.Bundle
import com.google.android.material.textfield.MaterialAutoCompleteTextView

/** Settings (#84): how long to keep PDFs as a drop-down (FR-13, #82) and the notifications status (FR-18). */
class SettingsActivity : Activity() {

    private lateinit var notifications: NotificationSetup

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        ScreenChrome.setUp(this, R.string.title_settings, up = true)
        ScreenChrome.limitWidth(this, findViewById<android.view.View>(R.id.content_settings))
        notifications = NotificationSetup(this)
        setUpRetention()
    }

    override fun onResume() {
        super.onResume()
        notifications.update()
    }

    private fun setUpRetention() {
        val dropdown = findViewById<MaterialAutoCompleteTextView>(R.id.dropdown_retention)
        val labels = resources.getStringArray(R.array.retention_choices)
        dropdown.setSimpleItems(labels)
        // filter = false keeps the other choices listed after one is picked.
        dropdown.setText(labels[CHOICES.indexOf(Settings.retention(this))], false)
        dropdown.setOnItemClickListener { _, _, position, _ ->
            Settings.setRetention(this, CHOICES[position])
            // A shorter period applies straight away; the job picks up the new check interval.
            PrintFiles.deleteExpired(this)
            CleanupJobService.sync(this)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        notifications.onPermissionResult(requestCode)
    }

    private companion object {
        /** Same order as R.array.retention_choices. */
        val CHOICES = listOf(Retention.ONE_HOUR, Retention.ONE_DAY, Retention.ONE_WEEK)
    }
}
