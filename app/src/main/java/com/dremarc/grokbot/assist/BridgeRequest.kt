package com.dremarc.grokbot.assist

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest

/**
 * A request that arrives through a zafiro:// link, sent by the MCP server on the laptop
 * (through `adb shell am start`). Every link must carry the secret token shown in Settings.
 *
 *  - zafiro://accion?nombre=reproducir_musica&args={"consulta":"lofi"}&token=...&id=...
 *  - zafiro://preguntar?texto=¿Qué tiempo hace?&token=...&id=...
 */
sealed interface BridgeRequest {
    val requestId: String

    data class Action(val name: String, val args: JsonObject, override val requestId: String) : BridgeRequest
    data class Ask(val text: String, override val requestId: String) : BridgeRequest

    /** Why a link was refused (shown to the user and logged for the MCP server). */
    data class Rejected(val reason: String, override val requestId: String) : BridgeRequest

    companion object {
        private const val MAX_TEXT = 4_000

        fun parse(link: String, expectedToken: String, knownActions: Collection<String>): BridgeRequest {
            val uri = runCatching { URI(link) }.getOrNull()
                ?: return Rejected("Enlace no válido", "")
            val params = query(uri.rawQuery)
            val id = params["id"].orEmpty().take(64).filter { it.isLetterOrDigit() || it == '-' }
            if (uri.scheme != "zafiro") return Rejected("Esquema no válido", id)
            if (expectedToken.isBlank() || !sameToken(params["token"].orEmpty(), expectedToken)) {
                return Rejected("Clave incorrecta: copia la clave de Ajustes > Conexión con Claude Code", id)
            }
            return when (uri.host) {
                "accion" -> {
                    val name = params["nombre"].orEmpty()
                    if (name !in knownActions) return Rejected("Acción desconocida: $name", id)
                    val args = params["args"]?.takeIf { it.isNotBlank() }?.let {
                        runCatching { Json.parseToJsonElement(it) as JsonObject }.getOrNull()
                            ?: return Rejected("Los argumentos no son un objeto JSON", id)
                    } ?: JsonObject(emptyMap())
                    Action(name, args, id)
                }
                "preguntar" -> {
                    val text = params["texto"].orEmpty().trim().take(MAX_TEXT)
                    if (text.isEmpty()) Rejected("Falta el texto", id) else Ask(text, id)
                }
                else -> Rejected("Ruta desconocida: ${uri.host}", id)
            }
        }

        private fun query(raw: String?): Map<String, String> {
            if (raw.isNullOrEmpty()) return emptyMap()
            return raw.split('&').mapNotNull { pair ->
                val key = pair.substringBefore('=', "")
                if (key.isEmpty()) return@mapNotNull null
                val value = pair.substringAfter('=', "")
                decode(key) to decode(value)
            }.toMap()
        }

        // Only %XX escapes are decoded; a literal '+' stays '+' (the MCP server uses %20 for spaces).
        private fun decode(value: String): String = URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")

        /** Constant-time comparison so the token cannot be guessed by timing. */
        private fun sameToken(given: String, expected: String): Boolean =
            MessageDigest.isEqual(given.toByteArray(), expected.toByteArray())
    }
}
