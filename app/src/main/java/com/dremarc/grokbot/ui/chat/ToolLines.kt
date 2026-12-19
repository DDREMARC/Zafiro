package com.dremarc.grokbot.ui.chat

/** How phone actions are written into a saved answer, so they stay visible in the history. */
object ToolLines {
    const val MARK = "⚡"

    fun format(actions: List<ToolLine>, answer: String): String {
        if (actions.isEmpty()) return answer
        val lines = actions.joinToString("\n") { line ->
            val status = when {
                line.failed -> "No se pudo: "
                else -> ""
            }
            "> $MARK $status${line.label}"
        }
        return if (answer.isBlank()) lines else "$lines\n\n$answer"
    }

    /** Separates the "> ⚡ action" lines written by the chat from the answer text. */
    fun splitActions(text: String): Pair<List<ToolLine>, String> {
        if (!text.startsWith("> $MARK")) return emptyList<ToolLine>() to text
        val lines = text.lines()
        val actionLines = lines.takeWhile { it.startsWith("> $MARK") }
        val actions = actionLines.map { line ->
            val label = line.removePrefix("> $MARK").trim()
            val failed = label.startsWith("No se pudo: ")
            ToolLine(label = label.removePrefix("No se pudo: "), done = true, failed = failed)
        }
        val body = lines.drop(actionLines.size).joinToString("\n").trim()
        return actions to body
    }
}
