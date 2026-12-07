package com.spaceklippe.printtoapp

/**
 * Cleans a print job title for the "ready" notification (#51). Pure logic, covered by plain JVM tests.
 */
internal object JobTitles {
    /** Longest title shown, in UTF-16 chars, including the trailing ellipsis. */
    const val MAX_LENGTH = 80

    /** The title to show, or null when nothing printable is left and the file name should be used. */
    fun clean(raw: String?): String? = raw?.trim()?.takeIf { it.isNotEmpty() }
}
