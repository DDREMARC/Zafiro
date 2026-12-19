package com.dremarc.grokbot.data.voice

/** Turns a markdown answer into plain text that sounds good when read aloud. */
object TextForSpeech {

    fun clean(text: String): String = text
        // Phone-action lines ("> ⚡ Abrí Spotify") are for the screen only.
        .replace(Regex("(?m)^>\\s*⚡.*$"), "")
        // Code blocks are not worth reading aloud.
        .replace(Regex("```[\\s\\S]*?```"), " (bloque de código) ")
        // [label](url) -> label ; bare URLs -> "enlace"
        .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
        .replace(Regex("https?://\\S+"), "enlace")
        // List markers and headings at line start.
        .replace(Regex("(?m)^\\s*([-*+]|\\d+[.)])\\s+"), "")
        .replace(Regex("[*_`#>|~]+"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    /** Splits [text] in pieces of at most [max] chars, cutting at sentence ends when possible. */
    fun chunks(text: String, max: Int): List<String> {
        if (text.length <= max) return listOf(text)
        val result = mutableListOf<String>()
        var rest = text
        while (rest.length > max) {
            val window = rest.substring(0, max)
            val cut = listOf(". ", "? ", "! ", "; ", ", ", " ")
                .map { window.lastIndexOf(it) }
                .firstOrNull { it > max / 2 }
                ?.plus(1) ?: max
            result += rest.substring(0, cut).trim()
            rest = rest.substring(cut).trim()
        }
        if (rest.isNotEmpty()) result += rest
        return result
    }
}
