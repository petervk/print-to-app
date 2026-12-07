package com.spaceklippe.printtoapp

/** Decides whether the setup screen may say the print service is on (#83). */
object PrintServiceStatus {
    fun isOn(disabledServices: String?, readable: Boolean, connectedBefore: Boolean, packageName: String, className: String): Boolean =
        false
}
