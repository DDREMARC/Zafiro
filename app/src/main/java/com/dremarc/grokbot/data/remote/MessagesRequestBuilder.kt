package com.dremarc.grokbot.data.remote

import com.dremarc.grokbot.domain.model.AppSettings
import com.dremarc.grokbot.domain.model.Attachment
import com.dremarc.grokbot.domain.model.ChatMessage
import com.dremarc.grokbot.domain.model.Role
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Builds the JSON body of POST /v1/messages (Messages API, streaming enabled). */
internal object MessagesRequestBuilder {

    private const val MAX_TOKENS = 4096
    private const val WEB_SEARCH_MAX_USES = 5

    fun build(
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachments: List<Attachment>,
        extraTurns: List<JsonObject> = emptyList(),
        deviceTools: List<JsonObject> = emptyList(),
        voiceMode: Boolean = false,
    ): JsonObject = buildJsonObject {
        put("model", settings.model.ifBlank { AppSettings.DEFAULT_MODEL })
        put("max_tokens", MAX_TOKENS)
        put("stream", true)
        val system = systemPrompt(settings.systemPrompt, deviceTools.isNotEmpty(), voiceMode)
        if (system.isNotBlank()) {
            put("system", system)
        }

        putJsonArray("messages") {
            for (message in history) {
                if (message.text.isBlank()) continue
                add(
                    buildJsonObject {
                        put("role", message.role.apiName())
                        put("content", message.text)
                    },
                )
            }
            // The current turn: attachments first, then the user's text.
            add(
                buildJsonObject {
                    put("role", "user")
                    put(
                        "content",
                        buildJsonArray {
                            attachments.forEach { add(it.toContentBlock()) }
                            add(
                                buildJsonObject {
                                    put("type", "text")
                                    put("text", userText.ifBlank { "Analiza los adjuntos." })
                                },
                            )
                        },
                    )
                },
            )
            // Earlier rounds of this same turn: assistant tool calls and their results.
            extraTurns.forEach { add(it) }
        }

        if (settings.webSearchEnabled || deviceTools.isNotEmpty()) {
            putJsonArray("tools") {
                if (settings.webSearchEnabled) {
                    add(
                        buildJsonObject {
                            put("type", "web_search_20250305")
                            put("name", "web_search")
                            put("max_uses", WEB_SEARCH_MAX_USES)
                        },
                    )
                }
                deviceTools.forEach { add(it) }
            }
        }
    }

    /** The user's personality prompt plus what Zafiro can do on the phone. */
    fun systemPrompt(base: String, hasDeviceTools: Boolean, voiceMode: Boolean): String = buildString {
        append(base.trim())
        if (hasDeviceTools) {
            if (isNotEmpty()) append("\n\n")
            append(DEVICE_PROMPT)
        }
        if (voiceMode) {
            if (isNotEmpty()) append("\n\n")
            append(VOICE_PROMPT)
        }
    }

    private val DEVICE_PROMPT = """
        Vives dentro del teléfono Android del usuario como la app Zafiro. Tienes herramientas para
        actuar en el teléfono: preparar mensajes de WhatsApp o SMS, poner música, abrir apps,
        poner alarmas y temporizadores, crear eventos, abrir mapas, encender la linterna y más.
        Úsalas cuando el usuario pida una acción en su teléfono. Los mensajes nunca se envían solos:
        la app correspondiente se abre con el texto listo y el usuario confirma el envío. Díselo así,
        sin afirmar que ya se envió. Si falta un dato imprescindible (por ejemplo, a quién escribir),
        pregúntalo antes de usar la herramienta.
    """.trimIndent()

    private val VOICE_PROMPT = """
        Ahora hablas por voz: tu respuesta se leerá en voz alta. Responde en una a tres frases cortas,
        con lenguaje natural y sin markdown, listas, tablas, emojis ni enlaces.
    """.trimIndent()

    private fun Role.apiName(): String = when (this) {
        Role.USER -> "user"
        Role.ASSISTANT -> "assistant"
    }

    private fun Attachment.toContentBlock(): JsonObject = when (this) {
        is Attachment.Image -> buildJsonObject {
            put("type", "image")
            putJsonObject("source") {
                put("type", "base64")
                put("media_type", mediaType)
                put("data", base64)
            }
        }
        is Attachment.Pdf -> buildJsonObject {
            put("type", "document")
            putJsonObject("source") {
                put("type", "base64")
                put("media_type", "application/pdf")
                put("data", base64)
            }
        }
        is Attachment.Text -> buildJsonObject {
            put("type", "text")
            put("text", "Contenido del archivo \"$name\":\n\n$content")
        }
    }
}
