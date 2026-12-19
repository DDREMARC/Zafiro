package com.dremarc.grokbot.data.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceCommandParserTest {

    @Test
    fun `short phrases are commands`() {
        assertEquals(VoiceCommand.NewChat, VoiceCommandParser.parse("Nuevo chat"))
        assertEquals(VoiceCommand.NewChat, VoiceCommandParser.parse("Zafiro, nueva conversación."))
        assertEquals(VoiceCommand.StopSpeaking, VoiceCommandParser.parse("¡Para!"))
        assertEquals(VoiceCommand.StopSpeaking, VoiceCommandParser.parse("cállate"))
        assertEquals(VoiceCommand.ExitConversation, VoiceCommandParser.parse("Adiós"))
        assertEquals(VoiceCommand.ExitConversation, VoiceCommandParser.parse("salir del modo conversación"))
    }

    @Test
    fun `questions that contain command words are sent to Claude`() {
        val text = "para qué sirve la fotosíntesis"
        assertEquals(VoiceCommand.Ask(text), VoiceCommandParser.parse(text))
        assertEquals(VoiceCommand.Ask("Pon música para salir a correr"), VoiceCommandParser.parse("Pon música para salir a correr"))
    }

    @Test
    fun `web search keeps the user's wording`() {
        assertEquals(
            VoiceCommand.WebSearch("el clima en Lima mañana"),
            VoiceCommandParser.parse("Busca en internet el clima en Lima mañana"),
        )
        assertEquals(
            VoiceCommand.WebSearch("la última versión de Kotlin"),
            VoiceCommandParser.parse("Zafiro, busca en la web sobre la última versión de Kotlin"),
        )
        // Nothing to search: it is just sent as a question.
        assertEquals(VoiceCommand.Ask("busca en internet"), VoiceCommandParser.parse("busca en internet"))
    }
}
