package com.dremarc.grokbot.data.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextForSpeechTest {

    @Test
    fun `markdown, links and action lines are not read aloud`() {
        val text = """
            > ⚡ Poniendo música: lofi
            ## Listo
            - **Spotify** abierto con [tu lista](https://open.spotify.com/x)
            Más en https://example.com
        """.trimIndent()
        assertEquals("Listo Spotify abierto con tu lista Más en enlace", TextForSpeech.clean(text))
    }

    @Test
    fun `code blocks are summarised`() {
        val clean = TextForSpeech.clean("Mira:\n```kotlin\nval x = 1\n```\nfin")
        assertEquals("Mira: (bloque de código) fin", clean)
    }

    @Test
    fun `long text is split at sentence ends without losing words`() {
        val sentence = "Esta es una frase de prueba bastante normal. "
        val text = sentence.repeat(40).trim()
        val chunks = TextForSpeech.chunks(text, 200)
        assertTrue(chunks.all { it.length <= 200 })
        assertTrue(chunks.dropLast(1).all { it.endsWith(".") })
        assertEquals(text.replace(" ", ""), chunks.joinToString("").replace(" ", ""))
    }
}
