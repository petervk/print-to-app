package com.spaceklippe.printtoapp

import android.content.Context
import android.content.SharedPreferences
import java.util.UUID

/** The pinned printer list, in SharedPreferences (FR-2). Print to App is not stored: it always exists (FR-1). */
internal object PrinterStore {
    private const val PREFS = "printers"
    private const val KEY_PINNED = "pinned"

    fun all(context: Context): List<PinnedPrinter> = PinnedPrinterCodec.decode(prefs(context).getString(KEY_PINNED, null))

    fun get(context: Context, id: String): PinnedPrinter? = all(context).firstOrNull { it.id == id }

    /** Adds a printer for [target]. A blank [name] falls back to the target's default name. */
    fun add(context: Context, name: String?, target: Target): PinnedPrinter {
        val printer = PinnedPrinter(
            id = UUID.randomUUID().toString(),
            name = PinnedPrinter.cleanName(name, target.defaultName),
            app = target.appLabel,
            packageName = target.component.packageName,
            activityName = target.component.className,
        )
        save(context, all(context) + printer)
        return printer
    }

    /** Renames a printer; a blank name keeps the old one. False if the printer doesn't exist. */
    fun rename(context: Context, id: String, name: String): Boolean {
        val printers = all(context)
        val old = printers.firstOrNull { it.id == id } ?: return false
        val renamed = old.copy(name = PinnedPrinter.cleanName(name, old.name))
        save(context, printers.map { if (it.id == id) renamed else it })
        return true
    }

    fun delete(context: Context, id: String): Boolean {
        val printers = all(context)
        if (printers.none { it.id == id }) return false
        save(context, printers.filter { it.id != id })
        return true
    }

    /** False once the target app (or that share activity) has been uninstalled (FR-3). */
    fun isAvailable(context: Context, printer: PinnedPrinter): Boolean = status(context, printer) == TargetStatus.AVAILABLE

    /** Why a printer is unavailable, so the app doesn't call an app missing when it only stopped taking PDFs (#57). */
    fun status(context: Context, printer: PinnedPrinter): TargetStatus = Targets.status(context, printer.component())

    private fun save(context: Context, printers: List<PinnedPrinter>) {
        prefs(context).edit().putString(KEY_PINNED, PinnedPrinterCodec.encode(printers)).apply()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
