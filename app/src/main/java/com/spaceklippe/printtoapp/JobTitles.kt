package com.spaceklippe.printtoapp

/**
 * Cleans a print job title for the "ready" notification (#51). Pure logic, covered by plain JVM tests.
 * Source apps set the title, so it can hold line breaks, control characters or a whole URL.
 */
internal object JobTitles {
    /** Longest title shown, in UTF-16 chars, including the trailing ellipsis. */
    const val MAX_LENGTH = 80
    private const val ELLIPSIS = "…"

    /** Whitespace, line and paragraph separators, and whitespace control characters (\n, \t, \u0085…). */
    private val SPACES = Regex("[\\p{Z}\\s\\u0085]+")
    private val CONTROL = Regex("\\p{Cc}")

    /** The title to show, or null when nothing printable is left and the file name should be used. */
    fun clean(raw: String?): String? {
        if (raw == null) return null
        val text = raw.replace(SPACES, " ").replace(CONTROL, "").replace(SPACES, " ").trim()
        if (text.isEmpty()) return null
        if (text.length <= MAX_LENGTH) return text
        var end = MAX_LENGTH - ELLIPSIS.length
        if (Character.isHighSurrogate(text[end - 1])) end--
        return text.substring(0, end).trimEnd() + ELLIPSIS
    }
}
