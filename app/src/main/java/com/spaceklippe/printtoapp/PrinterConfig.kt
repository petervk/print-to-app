package com.spaceklippe.printtoapp

/** Printer IDs and paper defaults. Pure logic, covered by JVM tests. */
internal object PrinterConfig {
    /** Local ID of the Print to App printer; stable so Android's "last used printer" keeps working. */
    const val SHARE_ID = "share"

    /** Countries that use Letter paper; everywhere else defaults to A4 (FR-4). */
    private val LETTER_COUNTRIES = setOf("US", "CA", "MX", "PH", "CL", "CO", "VE", "PR")

    fun letterIsDefault(country: String): Boolean = country.uppercase() in LETTER_COUNTRIES
}
