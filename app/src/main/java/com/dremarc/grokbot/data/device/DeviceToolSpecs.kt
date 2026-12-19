package com.dremarc.grokbot.data.device

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.net.URLEncoder
import java.text.Normalizer

/**
 * Pure (Android-free) description of the phone actions Zafiro offers to Claude,
 * plus the small helpers they need. Kept separate so it can be unit tested on the JVM.
 */
object DeviceToolSpecs {

    const val WHATSAPP = "whatsapp_preparar_mensaje"
    const val SMS = "sms_preparar_mensaje"
    const val CALL = "llamar"
    const val FIND_CONTACT = "buscar_contacto"
    const val MUSIC = "reproducir_musica"
    const val OPEN_APP = "abrir_app"
    const val ALARM = "poner_alarma"
    const val TIMER = "poner_temporizador"
    const val EVENT = "crear_evento"
    const val MAP = "abrir_mapa"
    const val OPEN_LINK = "abrir_enlace"
    const val WEB_SEARCH = "buscar_en_navegador"
    const val FLASHLIGHT = "linterna"
    const val PHONE_STATUS = "estado_telefono"
    const val COPY = "copiar_texto"
    const val SHARE = "compartir_texto"

    /** Names accepted by the zafiro:// bridge and the MCP server. */
    val names: List<String> get() = definitions.map { (it["name"] as JsonPrimitive).content }

    val definitions: List<JsonObject> = listOf(
        tool(
            WHATSAPP,
            "Abre WhatsApp con un mensaje listo para que el usuario lo revise y lo envíe. " +
                "Nunca se envía solo. Usa 'telefono' si lo conoces; si solo tienes un nombre, usa 'contacto'. " +
                "Sin teléfono ni contacto, WhatsApp deja elegir el chat.",
            required = listOf("mensaje"),
        ) {
            string("mensaje", "Texto del mensaje, escrito como lo escribiría el usuario.")
            string("telefono", "Número con código de país, por ejemplo 51987654321. Opcional.")
            string("contacto", "Nombre del contacto tal como está guardado en el teléfono. Opcional.")
        },
        tool(
            SMS,
            "Abre la app de mensajes (SMS) con el texto listo. El usuario confirma el envío.",
            required = listOf("mensaje"),
        ) {
            string("mensaje", "Texto del SMS.")
            string("telefono", "Número de destino. Opcional.")
            string("contacto", "Nombre del contacto. Opcional.")
        },
        tool(
            CALL,
            "Abre el marcador con el número listo. El usuario pulsa llamar.",
        ) {
            string("telefono", "Número a marcar. Opcional si das 'contacto'.")
            string("contacto", "Nombre del contacto. Opcional.")
        },
        tool(
            FIND_CONTACT,
            "Busca contactos del teléfono por nombre y devuelve nombre y número (máximo 5).",
            required = listOf("nombre"),
        ) {
            string("nombre", "Nombre o parte del nombre.")
        },
        tool(
            MUSIC,
            "Busca y reproduce música (canción, artista, álbum, género o lista) en una app de música.",
            required = listOf("consulta"),
        ) {
            string("consulta", "Qué poner, por ejemplo 'lo-fi para estudiar' o 'Bad Bunny'.")
            enumString(
                "app",
                "App preferida. 'cualquiera' deja que el teléfono elija.",
                listOf("cualquiera", "spotify", "youtube_music", "youtube"),
            )
        },
        tool(
            OPEN_APP,
            "Abre una app instalada por su nombre visible (por ejemplo 'Cámara', 'TikTok', 'Ajustes').",
            required = listOf("nombre"),
        ) {
            string("nombre", "Nombre de la app.")
        },
        tool(
            ALARM,
            "Crea una alarma en el reloj del teléfono.",
            required = listOf("hora", "minuto"),
        ) {
            integer("hora", "Hora en formato 24 h (0-23).")
            integer("minuto", "Minuto (0-59).")
            string("etiqueta", "Nombre de la alarma. Opcional.")
        },
        tool(
            TIMER,
            "Inicia un temporizador.",
            required = listOf("segundos"),
        ) {
            integer("segundos", "Duración en segundos.")
            string("etiqueta", "Nombre del temporizador. Opcional.")
        },
        tool(
            EVENT,
            "Abre el calendario con un evento nuevo relleno para que el usuario lo guarde.",
            required = listOf("titulo", "inicio"),
        ) {
            string("titulo", "Título del evento.")
            string("inicio", "Fecha y hora local de inicio, formato AAAA-MM-DDTHH:MM.")
            string("fin", "Fecha y hora local de fin, mismo formato. Opcional.")
            string("lugar", "Lugar. Opcional.")
            string("descripcion", "Notas. Opcional.")
        },
        tool(
            MAP,
            "Abre el mapa en un lugar o inicia la navegación hacia él.",
            required = listOf("destino"),
        ) {
            string("destino", "Dirección o nombre del lugar.")
            boolean("navegar", "true para iniciar la ruta, false solo para mostrarlo.")
        },
        tool(
            OPEN_LINK,
            "Abre una página web (solo http o https) en el navegador.",
            required = listOf("url"),
        ) {
            string("url", "Dirección completa.")
        },
        tool(
            WEB_SEARCH,
            "Abre el navegador con una búsqueda de Google para que el usuario vea los resultados.",
            required = listOf("consulta"),
        ) {
            string("consulta", "Qué buscar.")
        },
        tool(
            FLASHLIGHT,
            "Enciende o apaga la linterna del teléfono.",
            required = listOf("encender"),
        ) {
            boolean("encender", "true para encender, false para apagar.")
        },
        tool(
            PHONE_STATUS,
            "Devuelve la fecha, la hora y la batería del teléfono.",
        ) {},
        tool(
            COPY,
            "Copia un texto al portapapeles.",
            required = listOf("texto"),
        ) {
            string("texto", "Texto a copiar.")
        },
        tool(
            SHARE,
            "Abre el menú de compartir de Android con un texto, para mandarlo a cualquier app.",
            required = listOf("texto"),
        ) {
            string("texto", "Texto a compartir.")
        },
    )

    /** Short Spanish label shown in the chat while an action runs. */
    fun label(name: String, input: JsonObject): String = when (name) {
        WHATSAPP -> "Preparando WhatsApp" + (input.str("contacto")?.let { " para $it" } ?: "")
        SMS -> "Preparando SMS"
        CALL -> "Abriendo el marcador"
        FIND_CONTACT -> "Buscando contacto"
        MUSIC -> "Poniendo música: " + (input.str("consulta") ?: "")
        OPEN_APP -> "Abriendo " + (input.str("nombre") ?: "app")
        ALARM -> "Creando alarma"
        TIMER -> "Iniciando temporizador"
        EVENT -> "Creando evento"
        MAP -> "Abriendo el mapa"
        OPEN_LINK -> "Abriendo enlace"
        WEB_SEARCH -> "Buscando en el navegador"
        FLASHLIGHT -> if (input.str("encender") == "false") "Apagando linterna" else "Encendiendo linterna"
        PHONE_STATUS -> "Mirando el teléfono"
        COPY -> "Copiando texto"
        SHARE -> "Compartiendo"
        else -> "Usando $name"
    }.trim()

    /**
     * Keeps only digits (and a leading +). A 9-digit Peruvian mobile number (starts with 9)
     * gets the country code [defaultCountryCode]. Returns null when nothing usable is left.
     */
    fun normalizePhone(raw: String?, defaultCountryCode: String = "51"): String? {
        if (raw.isNullOrBlank()) return null
        val digits = raw.filter { it.isDigit() }.trimStart('0')
        if (digits.length < 6) return null
        return if (digits.length == 9 && digits.startsWith("9")) defaultCountryCode + digits else digits
    }

    /** wa.me link that opens a chat with [phone] and the text ready. */
    fun whatsappUrl(phone: String?, message: String): String {
        val text = encode(message)
        return if (phone.isNullOrBlank()) "https://wa.me/?text=$text" else "https://wa.me/$phone?text=$text"
    }

    fun spotifySearchUri(query: String): String = "spotify:search:" + encode(query)
    fun youtubeMusicSearchUrl(query: String): String = "https://music.youtube.com/search?q=" + encode(query)
    fun youtubeSearchUrl(query: String): String = "https://www.youtube.com/results?search_query=" + encode(query)
    fun googleSearchUrl(query: String): String = "https://www.google.com/search?q=" + encode(query)

    /** Percent-encodes for a URL query (spaces as %20, which every target app accepts). */
    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    /** Lowercase, no accents, single spaces: "Cámara " -> "camara". For fuzzy name matching. */
    fun normalizeForMatch(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .trim()

    /**
     * Picks the best label for [query]: exact match first, then prefix, then contains.
     * Returns the index in [labels], or -1.
     */
    fun bestMatch(query: String, labels: List<String>): Int {
        val q = normalizeForMatch(query)
        if (q.isEmpty()) return -1
        val normalized = labels.map { normalizeForMatch(it) }
        normalized.indexOfFirst { it == q }.takeIf { it >= 0 }?.let { return it }
        normalized.indexOfFirst { it.startsWith(q) }.takeIf { it >= 0 }?.let { return it }
        normalized.indexOfFirst { it.contains(q) }.takeIf { it >= 0 }?.let { return it }
        return normalized.indexOfFirst { q.contains(it) && it.length >= 3 }
    }

    /** Parses "AAAA-MM-DDTHH:MM" (seconds optional, space allowed) into its parts, or null. */
    fun parseLocalDateTime(text: String?): IntArray? {
        if (text.isNullOrBlank()) return null
        val match = Regex("""^(\d{4})-(\d{2})-(\d{2})[T ](\d{1,2}):(\d{2})""").find(text.trim()) ?: return null
        val parts = match.groupValues.drop(1).map { it.toInt() }
        val (_, month, day, hour, minute) = parts
        if (month !in 1..12 || day !in 1..31 || hour !in 0..23 || minute !in 0..59) return null
        return parts.toIntArray()
    }

    fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.toDoubleOrNull()?.toInt()

    fun JsonObject.bool(key: String): Boolean? =
        when ((this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.lowercase()) {
            "true", "1", "si", "sí" -> true
            "false", "0", "no" -> false
            else -> null
        }

    // --- Small DSL to keep the JSON schemas readable -------------------------------------

    private class Props {
        val entries = LinkedHashMap<String, JsonObject>()
        fun string(name: String, description: String) {
            entries[name] = buildJsonObject {
                put("type", "string")
                put("description", description)
            }
        }
        fun integer(name: String, description: String) {
            entries[name] = buildJsonObject {
                put("type", "integer")
                put("description", description)
            }
        }
        fun boolean(name: String, description: String) {
            entries[name] = buildJsonObject {
                put("type", "boolean")
                put("description", description)
            }
        }
        fun enumString(name: String, description: String, values: List<String>) {
            entries[name] = buildJsonObject {
                put("type", "string")
                put("description", description)
                putJsonArray("enum") { values.forEach { add(JsonPrimitive(it)) } }
            }
        }
    }

    private fun tool(
        name: String,
        description: String,
        required: List<String> = emptyList(),
        properties: Props.() -> Unit,
    ): JsonObject {
        val props = Props().apply(properties)
        return buildJsonObject {
            put("name", name)
            put("description", description)
            putJsonObject("input_schema") {
                put("type", "object")
                putJsonObject("properties") {
                    props.entries.forEach { (key, value) -> put(key, value) }
                }
                if (required.isNotEmpty()) {
                    putJsonArray("required") { required.forEach { add(JsonPrimitive(it)) } }
                }
            }
        }
    }
}
