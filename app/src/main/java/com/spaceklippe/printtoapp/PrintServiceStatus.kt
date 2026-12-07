package com.spaceklippe.printtoapp

import android.content.Context
import android.provider.Settings as SystemSettings

/**
 * Decides whether the setup screen may say the print service is on (#83). Android has no public API
 * for it, so two facts must agree: the system has connected to the service at least once, and the
 * hidden `disabled_print_services` setting does not list it. If either is missing or unreadable the
 * answer is "not known to be on", never "on".
 */
object PrintServiceStatus {
    private const val KEY_DISABLED = "disabled_print_services"
    private const val PREFS = "print_service"
    private const val KEY_CONNECTED = "connected_before"

    fun isOn(disabledServices: String?, readable: Boolean, connectedBefore: Boolean, packageName: String, className: String): Boolean {
        if (!readable || !connectedBefore) return false
        val ours = normalize(packageName, "$packageName/$className")
        return disabledServices.orEmpty().split(':').filter { it.isNotBlank() }.none { normalize(packageName, it) == ours }
    }

    /** Turns "pkg/.Cls" into "pkg/pkg.Cls" so both stored forms compare equal. */
    private fun normalize(packageName: String, flattened: String): String {
        val pkg = flattened.substringBefore('/')
        val cls = flattened.substringAfter('/', "")
        return if (cls.startsWith('.')) "$pkg/$pkg$cls" else if ('.' in cls) flattened else "$pkg/$packageName.$cls"
    }

    fun isOn(context: Context): Boolean {
        val disabled = runCatching { SystemSettings.Secure.getString(context.contentResolver, KEY_DISABLED) }
        return isOn(
            disabledServices = disabled.getOrNull(),
            readable = disabled.isSuccess,
            connectedBefore = prefs(context).getBoolean(KEY_CONNECTED, false),
            packageName = context.packageName,
            className = ShareSpoolerService::class.java.name,
        )
    }

    /** Called when the system binds the service, which only happens while it is enabled. */
    fun recordConnected(context: Context) {
        prefs(context).edit().putBoolean(KEY_CONNECTED, true).apply()
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
