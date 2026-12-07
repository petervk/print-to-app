package com.spaceklippe.printtoapp

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner

/** Settings (#84): how long to keep PDFs as a drop-down (FR-13, #82) and the notifications status (FR-18). */
class SettingsActivity : Activity() {

    private lateinit var notifications: NotificationSetup

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        title = getString(R.string.title_settings)
        notifications = NotificationSetup(this)
        setUpRetention()
    }

    override fun onResume() {
        super.onResume()
        notifications.update()
    }

    private fun setUpRetention() {
        val spinner = findViewById<Spinner>(R.id.spinner_retention)
        val adapter = ArrayAdapter.createFromResource(this, R.array.retention_choices, android.R.layout.simple_spinner_item)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter
        spinner.setSelection(CHOICES.indexOf(Settings.retention(this)), false)
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                val retention = CHOICES[position]
                // The spinner reports its first selection too; that isn't a change.
                if (retention == Settings.retention(this@SettingsActivity)) return
                Settings.setRetention(this@SettingsActivity, retention)
                // A shorter period applies straight away; the job picks up the new check interval.
                PrintFiles.deleteExpired(this@SettingsActivity)
                CleanupJobService.sync(this@SettingsActivity)
            }

            override fun onNothingSelected(parent: AdapterView<*>) = Unit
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
