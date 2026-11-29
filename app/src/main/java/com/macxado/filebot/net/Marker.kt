package com.macxado.filebot.net

/** Extracts the JSON block that the server snippets print between <<<JSON and JSON>>> (pure Kotlin, JVM-testable). */
object Marker {
    private val EXIT = Regex("""Exit-Code:\s*(-?\d+)""")
    private val HEX_LINE = Regex("^[0-9a-fA-F]{1,8}$")
    private val DASHES = Regex("^-{3,}$")
    /**
     * Markers on their OWN line. FileBot Node echoes the command at the start of the response, and that echo
     * may contain the marker text inside the code: it must not be mistaken for the output.
     */
    private val BLOCK = Regex("""(?ms)^[ \t]*<<<JSON[ \t]*\r?$(.*?)^[ \t]*JSON>>>[ \t]*\r?$""")
    private val TEST = Regex("""(?m)\[TEST\] from \[(.+?)\] to \[(.+)\]\s*$""")

    /** Raw content of the LAST complete block, or null. */
    fun raw(body: String?): String? = body?.let { b -> BLOCK.findAll(b).lastOrNull()?.groupValues?.get(1)?.trim() }

    /** Removes chunked-encoding leftovers (hex size lines, ---- separators) and joins the rest. */
    fun cleaned(raw: String?): String? = raw?.split(Regex("\r?\n"))
        ?.map { it.replace("\r", "") }
        ?.filter { val t = it.trim(); t.isNotEmpty() && !HEX_LINE.matches(t) && !DASHES.matches(t) }
        ?.joinToString("")?.trim()

    /** [from, to] pairs from `filebot -rename --action test`. */
    fun testLines(body: String?): List<Pair<String, String>> =
        if (body == null) emptyList() else TEST.findAll(body).map { it.groupValues[1] to it.groupValues[2].trimEnd('\r') }.toList()

    fun exitCode(body: String?): Int? = body?.let { b -> EXIT.findAll(b).lastOrNull()?.groupValues?.get(1)?.toInt() }

    /** Last useful lines of a response without a JSON block, to show as an error. */
    fun tail(body: String?, maxChars: Int): String {
        if (body == null) return ""
        val s = body.split(Regex("\r?\n")).map { it.trim() }
            .filter { it.isNotEmpty() && !HEX_LINE.matches(it) && !DASHES.matches(it) }.joinToString("\n").trim()
        return if (s.length > maxChars) "…" + s.takeLast(maxChars) else s
    }
}
