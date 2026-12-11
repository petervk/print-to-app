package com.spaceklippe.printtoapp

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * The target picker: lists installed apps that accept a PDF via share. Tapping one asks for a
 * printer name (default: the app's name) and saves a pinned printer. Also opened from Android's
 * print settings as the service's "add printers" screen.
 */
class AddPrinterActivity : Activity() {

    private val targets = mutableListOf<Target>()

    private val adapter = TargetAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_printer)
        ScreenChrome.setUp(this, R.string.title_add_printer, up = true)

        val list = findViewById<ListView>(R.id.list_targets)
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ -> pick(targets[position]) }

        // The query loads every share target's label and icon, which can be slow with many apps (#63).
        findViewById<TextView>(R.id.text_loading_targets).visibility = View.VISIBLE
        val app = applicationContext
        val main = Handler(Looper.getMainLooper())
        loader.execute {
            val found = Targets.query(app)
            main.post { show(found) }
        }
    }

    private fun show(found: List<Target>) {
        if (isDestroyed) return
        targets += found
        adapter.notifyDataSetChanged()
        findViewById<TextView>(R.id.text_loading_targets).visibility = View.GONE
        findViewById<TextView>(R.id.text_no_targets).visibility = if (targets.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun pick(target: Target) {
        NameDialog.show(this, R.string.title_name_printer, target.defaultName) { name ->
            val printer = PrinterStore.add(this, name, target)
            Toast.makeText(this, getString(R.string.printer_added, printer.name), Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private inner class TargetAdapter : BaseAdapter() {
        override fun getCount() = targets.size
        override fun getItem(position: Int) = targets[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = convertView ?: LayoutInflater.from(this@AddPrinterActivity).inflate(R.layout.item_target, parent, false)
            val target = targets[position]
            row.findViewById<ImageView>(R.id.image_target).setImageDrawable(target.icon)
            row.findViewById<TextView>(R.id.text_target_name).text = target.defaultName
            // Show the app name underneath when the printer name is the activity's label.
            row.findViewById<TextView>(R.id.text_target_app).apply {
                text = target.appLabel
                visibility = if (target.defaultName == target.appLabel) View.GONE else View.VISIBLE
            }
            return row
        }
    }

    companion object {
        /** Runs the target query off the main thread (#63). Test seam: tests swap in an executor they step by hand. */
        internal var loader: Executor = Executors.newSingleThreadExecutor()
    }
}
