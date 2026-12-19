package com.dremarc.grokbot.domain.tools

import kotlinx.serialization.json.JsonObject

/** Result of running one phone action that Claude asked for. */
data class ToolResult(
    val text: String,
    val isError: Boolean = false,
)

/**
 * Runs the phone actions that Claude can request through tool use
 * (open WhatsApp with a message ready, play music, set an alarm...).
 */
interface ToolExecutor {
    /** Tool definitions sent to the Messages API in the `tools` array. */
    val definitions: List<JsonObject>

    /** Short Spanish label shown while the tool runs, e.g. "Abriendo WhatsApp". */
    fun label(name: String, input: JsonObject): String

    suspend fun execute(name: String, input: JsonObject): ToolResult
}
