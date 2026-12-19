package com.dremarc.grokbot.ui.chat

import com.dremarc.grokbot.ui.chat.ToolLines.splitActions
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolLinesTest {

    @Test
    fun `actions survive a save and load round trip`() {
        val actions = listOf(
            ToolLine("Poniendo música: lofi", done = true),
            ToolLine("Abriendo TikTok", done = true, failed = true),
        )
        val stored = ToolLines.format(actions, "Listo, ya suena.")
        val (loaded, body) = splitActions(stored)
        assertEquals(actions.map { it.label }, loaded.map { it.label })
        assertEquals(listOf(false, true), loaded.map { it.failed })
        assertEquals("Listo, ya suena.", body)
    }

    @Test
    fun `plain answers are untouched`() {
        assertEquals(emptyList<ToolLine>() to "> una cita normal", splitActions("> una cita normal"))
        assertEquals("hola", ToolLines.format(emptyList(), "hola"))
    }
}
