package com.spaceklippe.printtoapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Swiping the notification away deletes its PDF. */
class DismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra(EXTRA_FILE) ?: return
        PrintFiles.resolve(context, name)?.delete()
        // Stops the cleanup job if that was the last file.
        CleanupJobService.sync(context)
    }

    companion object {
        const val EXTRA_FILE = "file"
    }
}
