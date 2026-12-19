package com.dremarc.grokbot.data.remote

import com.dremarc.grokbot.domain.model.AppError
import com.dremarc.grokbot.domain.model.AppSettings
import com.dremarc.grokbot.domain.model.Attachment
import com.dremarc.grokbot.domain.model.ChatException
import com.dremarc.grokbot.domain.model.ChatMessage
import com.dremarc.grokbot.domain.model.StreamEvent
import com.dremarc.grokbot.domain.repository.AssistantRepository
import com.dremarc.grokbot.domain.tools.ToolExecutor
import com.dremarc.grokbot.domain.tools.ToolResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException

/**
 * Streams replies from https://api.anthropic.com/v1/messages using Server-Sent Events.
 * Cancelling the collector cancels the underlying OkHttp call (Stop button).
 */
class AnthropicAssistantRepository(
    private val client: OkHttpClient,
) : AssistantRepository {

    override fun streamReply(
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
        tools: ToolExecutor?,
        voiceMode: Boolean,
    ): Flow<StreamEvent> = flow {
        if (settings.apiKey.isBlank()) throw ChatException(AppError.MissingApiKey)

        val deviceTools = tools?.definitions.orEmpty()
        val extraTurns = mutableListOf<JsonObject>()
        val decoder = StreamDecoder()

        // Tool loop: when Claude asks for a phone action, run it, send the result back
        // and let it continue the same answer. Bounded so a confused model cannot loop forever.
        for (round in 0 until MAX_TOOL_ROUNDS) {
            decoder.resetMessage()
            val body = MessagesRequestBuilder.build(
                settings = settings,
                history = history,
                userText = userText,
                attachments = attachments,
                extraTurns = extraTurns,
                deviceTools = deviceTools,
                voiceMode = voiceMode,
            )
            streamOnce(settings, body) { eventName, data ->
                for (event in decoder.decode(eventName, data)) emit(event)
            }

            val stop = decoder.stopReason
            val content = decoder.assistantContent()
            when {
                stop == "tool_use" && tools != null -> {
                    val calls = decoder.toolUses()
                    if (calls.isEmpty()) return@flow
                    extraTurns += assistantTurn(content)
                    val results = buildJsonArray {
                        for (call in calls) {
                            emit(StreamEvent.ToolActivity(tools.label(call.name, call.input)))
                            val result = try {
                                tools.execute(call.name, call.input)
                            } catch (e: Exception) {
                                if (e is kotlinx.coroutines.CancellationException) throw e
                                ToolResult("Falló la acción: ${e.message ?: "error"}", isError = true)
                            }
                            emit(
                                StreamEvent.ToolActivity(
                                    label = tools.label(call.name, call.input),
                                    result = result.text,
                                    isError = result.isError,
                                ),
                            )
                            add(
                                buildJsonObject {
                                    put("type", "tool_result")
                                    put("tool_use_id", call.id)
                                    put("content", result.text)
                                    if (result.isError) put("is_error", true)
                                },
                            )
                        }
                    }
                    extraTurns += buildJsonObject {
                        put("role", "user")
                        put("content", results)
                    }
                    // Separate the text before and after the action.
                    if (content.any { (it["type"] as? JsonPrimitive)?.content == "text" }) {
                        emit(StreamEvent.TextDelta("\n\n"))
                    }
                }
                // A long server-side search was paused: send it back so Claude continues.
                stop == "pause_turn" && content.isNotEmpty() -> extraTurns += assistantTurn(content)
                else -> return@flow
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun assistantTurn(content: List<JsonObject>): JsonObject = buildJsonObject {
        put("role", "assistant")
        put("content", JsonArray(content))
    }

    /** Sends one request and feeds every SSE event (name, data) to [onEvent]. */
    private suspend fun streamOnce(
        settings: AppSettings,
        body: JsonObject,
        onEvent: suspend (String?, String) -> Unit,
    ) {
        val request = Request.Builder()
            .url(ENDPOINT)
            .header("x-api-key", settings.apiKey.trim())
            .header("anthropic-version", API_VERSION)
            .header("accept", "text/event-stream")
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val call = client.newCall(request)
        // If the collector is cancelled while we block on the socket, abort the HTTP call.
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { call.cancel() }
        try {
            val response = try {
                call.execute()
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                throw ChatException(AppError.Network)
            }

            response.use { resp ->
                if (!resp.isSuccessful) {
                    throw ChatException(parseHttpError(resp))
                }
                val source = resp.body?.source()
                    ?: throw ChatException(AppError.Unknown("respuesta vacía"))
                var eventName: String? = null
                val data = StringBuilder()
                try {
                    while (true) {
                        val line = source.readUtf8Line() ?: break
                        when {
                            line.isEmpty() -> {
                                // A blank line terminates one SSE event.
                                if (data.isNotEmpty()) onEvent(eventName, data.toString())
                                eventName = null
                                data.setLength(0)
                            }
                            line.startsWith("event:") -> eventName = line.substringAfter(':').trim()
                            line.startsWith("data:") -> {
                                if (data.isNotEmpty()) data.append('\n')
                                data.append(line.substringAfter(':').trimStart())
                            }
                        }
                    }
                    if (data.isNotEmpty()) onEvent(eventName, data.toString())
                } catch (e: IOException) {
                    currentCoroutineContext().ensureActive()
                    throw ChatException(AppError.Network)
                }
            }
        } finally {
            cancelHandle?.dispose()
        }
    }

    private fun parseHttpError(response: Response): AppError {
        val detail = runCatching {
            val text = response.body?.string().orEmpty()
            Json.parseToJsonElement(text).jsonObject["error"]?.jsonObject
                ?.get("message")?.jsonPrimitive?.content
        }.getOrNull()

        return when (response.code) {
            401, 403 -> AppError.InvalidApiKey
            429 -> AppError.RateLimited
            else -> AppError.Server(detail ?: "HTTP ${response.code}")
        }
    }

    private companion object {
        const val ENDPOINT = "https://api.anthropic.com/v1/messages"
        const val API_VERSION = "2023-06-01"
        const val MAX_TOOL_ROUNDS = 6
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
