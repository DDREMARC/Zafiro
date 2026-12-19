package com.dremarc.grokbot.data.remote

import com.dremarc.grokbot.domain.model.AppError
import com.dremarc.grokbot.domain.model.ChatException
import com.dremarc.grokbot.domain.model.StreamEvent
import com.dremarc.grokbot.domain.model.WebSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Turns Anthropic SSE events into domain [StreamEvent]s and, at the same time,
 * rebuilds the assistant's full content blocks so a tool-use turn can be sent back.
 *
 * Handled events:
 * - content_block_start  -> remembers the block (text, tool_use, server_tool_use, web_search_tool_result)
 * - content_block_delta  -> text_delta (TextDelta), input_json_delta (tool input), citations_delta (Sources)
 * - message_delta        -> stop_reason ("end_turn", "tool_use", "pause_turn"...)
 * - error                -> throws ChatException
 */
internal class StreamDecoder {

    private val sources = LinkedHashMap<String, WebSource>()
    private val blocks = sortedMapOf<Int, BlockBuilder>()

    /** Why the model stopped this message, once known. */
    var stopReason: String? = null
        private set

    /** Content blocks of the assistant message, in order, ready to be sent back. */
    fun assistantContent(): List<JsonObject> = blocks.values.mapNotNull { it.build() }

    /** Client tool calls the model made in this message (tool_use blocks only). */
    fun toolUses(): List<ToolUse> = blocks.values.mapNotNull { it.toolUse() }

    /** Starts a new message (next round of a tool loop); web sources are kept. */
    fun resetMessage() {
        blocks.clear()
        stopReason = null
    }

    fun decode(eventName: String?, data: String): List<StreamEvent> {
        val json = runCatching { Json.parseToJsonElement(data).jsonObject }.getOrNull()
            ?: return emptyList()
        val type = eventName ?: json.str("type") ?: return emptyList()

        return when (type) {
            "content_block_start" -> {
                val block = json["content_block"] as? JsonObject ?: return emptyList()
                val index = json.int("index") ?: blocks.size
                blocks[index] = BlockBuilder(block)
                if (block.str("type") == "web_search_tool_result") {
                    addSearchResults(block["content"] as? JsonArray)
                } else {
                    emptyList()
                }
            }

            "content_block_delta" -> {
                val delta = json["delta"] as? JsonObject ?: return emptyList()
                val builder = json.int("index")?.let { blocks[it] }
                when (delta.str("type")) {
                    "text_delta" -> {
                        val text = delta.str("text").orEmpty()
                        builder?.text?.append(text)
                        listOf(StreamEvent.TextDelta(text))
                    }
                    "input_json_delta" -> {
                        builder?.inputJson?.append(delta.str("partial_json").orEmpty())
                        emptyList()
                    }
                    "citations_delta" -> {
                        val citation = delta["citation"] as? JsonObject
                        val url = citation?.str("url")
                        if (citation != null && url != null && addSource(url, citation.str("title"))) {
                            listOf(StreamEvent.Sources(sources.values.toList()))
                        } else {
                            emptyList()
                        }
                    }
                    else -> emptyList()
                }
            }

            "message_delta" -> {
                (json["delta"] as? JsonObject)?.str("stop_reason")?.let { stopReason = it }
                emptyList()
            }

            "error" -> {
                val error = json["error"] as? JsonObject
                val message = error?.str("message") ?: "error desconocido"
                throw ChatException(
                    when (error?.str("type")) {
                        "authentication_error", "permission_error" -> AppError.InvalidApiKey
                        "rate_limit_error" -> AppError.RateLimited
                        else -> AppError.Server(message)
                    },
                )
            }

            else -> emptyList()
        }
    }

    private fun addSearchResults(results: JsonArray?): List<StreamEvent> {
        if (results == null) return emptyList()
        var changed = false
        for (item in results) {
            val obj = item as? JsonObject ?: continue
            val url = obj.str("url") ?: continue
            if (addSource(url, obj.str("title"))) changed = true
        }
        return if (changed) listOf(StreamEvent.Sources(sources.values.toList())) else emptyList()
    }

    /** Returns true when the URL was not seen before. */
    private fun addSource(url: String, title: String?): Boolean {
        if (sources.containsKey(url)) return false
        sources[url] = WebSource(title = title?.takeIf { it.isNotBlank() } ?: url, url = url)
        return true
    }

    /** One tool call requested by the model. */
    data class ToolUse(val id: String, val name: String, val input: JsonObject)

    private class BlockBuilder(val start: JsonObject) {
        val type: String? = start.str("type")
        val text = StringBuilder()
        val inputJson = StringBuilder()

        private fun input(): JsonObject {
            val raw = inputJson.toString().trim()
            if (raw.isEmpty()) return (start["input"] as? JsonObject) ?: JsonObject(emptyMap())
            return runCatching { Json.parseToJsonElement(raw) as JsonObject }
                .getOrDefault(JsonObject(emptyMap()))
        }

        fun toolUse(): ToolUse? {
            if (type != "tool_use") return null
            val id = start.str("id") ?: return null
            val name = start.str("name") ?: return null
            return ToolUse(id, name, input())
        }

        /** The block as it must be echoed back in the next request. */
        fun build(): JsonObject? = when (type) {
            "text" -> {
                // Citations are dropped on purpose: only the text is needed to continue.
                val value = start.str("text").orEmpty() + text.toString()
                if (value.isEmpty()) {
                    null
                } else {
                    JsonObject(mapOf("type" to JsonPrimitive("text"), "text" to JsonPrimitive(value)))
                }
            }
            "tool_use", "server_tool_use" -> {
                val fields = LinkedHashMap<String, JsonElement>(start)
                fields["input"] = input()
                JsonObject(fields)
            }
            null -> null
            // web_search_tool_result and others arrive complete in content_block_start.
            else -> start
        }
    }
}

private fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.int(key: String): Int? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
