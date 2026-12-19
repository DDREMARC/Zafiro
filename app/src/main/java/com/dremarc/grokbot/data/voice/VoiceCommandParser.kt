package com.dremarc.grokbot.data.voice

import java.text.Normalizer

/** What a spoken phrase means for the app before it is sent to Claude. */
sealed interface VoiceCommand {
    /** Start a new conversation. */
    data object NewChat : VoiceCommand

    /** Stop reading aloud. */
    data object StopSpeaking : VoiceCommand

    /** Leave conversation mode. */
    data object ExitConversation : VoiceCommand

    /** Send [query] with web search turned on. */
    data class WebSearch(val query: String) : VoiceCommand

    /** Not a command: send it to Claude as is. */
    data class Ask(val text: String) : VoiceCommand
}

/**
 * Recognises a few local voice commands. Only short, whole phrases count as commands,
 * so a normal question that happens to contain "para" is still sent to Claude.
 */
object VoiceCommandParser {

    private val newChat = setOf(
        "nuevo chat", "nueva conversacion", "nueva charla", "empieza de nuevo", "empecemos de nuevo",
        "borra todo y empieza de nuevo",
    )
    private val stop = setOf("para", "detente", "silencio", "callate", "stop", "basta", "ya basta", "para de hablar")
    private val exit = setOf(
        "salir", "sal", "termina", "terminar", "adios", "chau", "chao", "hasta luego", "eso es todo",
        "deja de escuchar", "salir del modo conversacion", "apaga el modo conversacion", "gracias eso es todo",
    )
    private val searchPrefixes = listOf(
        "busca en internet", "buscar en internet", "busca en la web", "buscar en la web",
        "busca en google", "investiga en internet",
    )

    fun parse(spoken: String): VoiceCommand {
        val original = spoken.trim()
        val n = normalize(original)
        if (n.isEmpty()) return VoiceCommand.Ask("")
        val bare = n.removePrefix("zafiro ").removePrefix("oye zafiro ").trim()
        when (bare) {
            in newChat -> return VoiceCommand.NewChat
            in stop -> return VoiceCommand.StopSpeaking
            in exit -> return VoiceCommand.ExitConversation
        }
        for (prefix in searchPrefixes) {
            if (bare.startsWith("$prefix ")) {
                // Drop the command words but keep the user's own wording (accents, capitals).
                val dropped = prefix.split(' ').size + (n.split(' ').size - bare.split(' ').size)
                var words = original.split(Regex("\\s+")).drop(dropped)
                if (words.firstOrNull()?.let { normalize(it) } in setOf("sobre", "que", "acerca")) words = words.drop(1)
                val query = words.joinToString(" ").trim().trim(',', ':', '.')
                if (query.isNotEmpty()) return VoiceCommand.WebSearch(query)
            }
        }
        return VoiceCommand.Ask(original)
    }

    /** Lowercase, no accents, no punctuation, single spaces. */
    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .replace(Regex("[^a-z0-9ñ ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}
