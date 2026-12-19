package com.dremarc.grokbot.data.remote

import com.dremarc.grokbot.domain.model.StreamEvent
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class StreamDecoderTest {

    private fun StreamDecoder.feed(vararg events: Pair<String, String>): List<StreamEvent> =
        events.flatMap { (name, data) -> decode(name, data) }

    @Test
    fun `tool use input is assembled from json deltas`() {
        val decoder = StreamDecoder()
        val emitted = decoder.feed(
            "content_block_start" to """{"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}}""",
            "content_block_delta" to """{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"Te pongo "}}""",
            "content_block_delta" to """{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"música."}}""",
            "content_block_start" to """{"type":"content_block_start","index":1,"content_block":{"type":"tool_use","id":"toolu_1","name":"reproducir_musica","input":{}}}""",
            "content_block_delta" to """{"type":"content_block_delta","index":1,"delta":{"type":"input_json_delta","partial_json":"{\"consulta\": \"lo"}}""",
            "content_block_delta" to """{"type":"content_block_delta","index":1,"delta":{"type":"input_json_delta","partial_json":"fi\"}"}}""",
            "content_block_stop" to """{"type":"content_block_stop","index":1}""",
            "message_delta" to """{"type":"message_delta","delta":{"stop_reason":"tool_use"}}""",
        )

        assertEquals(listOf(StreamEvent.TextDelta("Te pongo "), StreamEvent.TextDelta("música.")), emitted)
        assertEquals("tool_use", decoder.stopReason)
        val call = decoder.toolUses().single()
        assertEquals("toolu_1", call.id)
        assertEquals("reproducir_musica", call.name)
        assertEquals("lofi", (call.input["consulta"] as JsonPrimitive).content)

        val content = decoder.assistantContent()
        assertEquals(2, content.size)
        assertEquals("Te pongo música.", (content[0]["text"] as JsonPrimitive).content)
        assertEquals("lofi", ((content[1]["input"] as kotlinx.serialization.json.JsonObject)["consulta"] as JsonPrimitive).content)
    }

    @Test
    fun `reset starts a new message but keeps nothing from the old blocks`() {
        val decoder = StreamDecoder()
        decoder.feed(
            "content_block_start" to """{"type":"content_block_start","index":0,"content_block":{"type":"tool_use","id":"a","name":"linterna","input":{}}}""",
            "message_delta" to """{"type":"message_delta","delta":{"stop_reason":"tool_use"}}""",
        )
        decoder.resetMessage()
        assertEquals(null, decoder.stopReason)
        assertEquals(emptyList<Any>(), decoder.toolUses())
    }

    @Test
    fun `web search results become sources`() {
        val decoder = StreamDecoder()
        val emitted = decoder.feed(
            "content_block_start" to """{"type":"content_block_start","index":0,"content_block":{"type":"web_search_tool_result","tool_use_id":"s1","content":[{"type":"web_search_result","url":"https://a.pe","title":"A"}]}}""",
        )
        val sources = (emitted.single() as StreamEvent.Sources).sources
        assertEquals("https://a.pe", sources.single().url)
        // The block is echoed back untouched so a paused turn can continue.
        assertEquals("web_search_tool_result", (decoder.assistantContent().single()["type"] as JsonPrimitive).content)
    }
}
