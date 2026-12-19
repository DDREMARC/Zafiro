package com.dremarc.grokbot.data.device

import android.Manifest
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.dremarc.grokbot.data.device.DeviceToolSpecs.bool
import com.dremarc.grokbot.data.device.DeviceToolSpecs.int
import com.dremarc.grokbot.data.device.DeviceToolSpecs.str
import com.dremarc.grokbot.domain.tools.ToolExecutor
import com.dremarc.grokbot.domain.tools.ToolResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Runs the actions of [DeviceToolSpecs] with plain Android intents. Nothing is sent on the
 * user's behalf: messaging apps open with the text ready and the user confirms there.
 */
class AndroidDeviceActions(context: Context) : ToolExecutor {

    private val app = context.applicationContext

    override val definitions: List<JsonObject> get() = DeviceToolSpecs.definitions

    override fun label(name: String, input: JsonObject): String = DeviceToolSpecs.label(name, input)

    override suspend fun execute(name: String, input: JsonObject): ToolResult = withContext(Dispatchers.Main) {
        when (name) {
            DeviceToolSpecs.WHATSAPP -> whatsapp(input)
            DeviceToolSpecs.SMS -> sms(input)
            DeviceToolSpecs.CALL -> call(input)
            DeviceToolSpecs.FIND_CONTACT -> findContactTool(input)
            DeviceToolSpecs.MUSIC -> music(input)
            DeviceToolSpecs.OPEN_APP -> openApp(input)
            DeviceToolSpecs.ALARM -> alarm(input)
            DeviceToolSpecs.TIMER -> timer(input)
            DeviceToolSpecs.EVENT -> event(input)
            DeviceToolSpecs.MAP -> map(input)
            DeviceToolSpecs.OPEN_LINK -> openLink(input)
            DeviceToolSpecs.WEB_SEARCH -> webSearch(input)
            DeviceToolSpecs.FLASHLIGHT -> flashlight(input)
            DeviceToolSpecs.PHONE_STATUS -> phoneStatus()
            DeviceToolSpecs.COPY -> copy(input)
            DeviceToolSpecs.SHARE -> share(input)
            else -> ToolResult("La acción '$name' no existe en Zafiro.", isError = true)
        }
    }

    // --- Messaging ---------------------------------------------------------------------------

    private fun whatsapp(input: JsonObject): ToolResult {
        val message = input.str("mensaje") ?: return missing("mensaje")
        val phone = resolvePhone(input) ?: return contactProblem(input)
        val waPackage = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { isInstalled(it) }

        if (phone.isEmpty()) {
            // No recipient: WhatsApp opens its chat picker with the text.
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                waPackage?.let { setPackage(it) }
            }
            return launch(intent, "WhatsApp abierto con el mensaje listo; el usuario elige el chat y lo envía.")
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(DeviceToolSpecs.whatsappUrl(phone, message)))
        waPackage?.let { intent.setPackage(it) }
        return launch(intent, "WhatsApp abierto en el chat de +$phone con el mensaje escrito; falta que el usuario pulse enviar.")
    }

    private fun sms(input: JsonObject): ToolResult {
        val message = input.str("mensaje") ?: return missing("mensaje")
        val phone = resolvePhone(input) ?: return contactProblem(input)
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
            putExtra("sms_body", message)
        }
        return launch(intent, "App de mensajes abierta con el SMS listo; falta que el usuario lo envíe.")
    }

    private fun call(input: JsonObject): ToolResult {
        val phone = resolvePhone(input) ?: return contactProblem(input)
        if (phone.isEmpty()) return missing("telefono o contacto")
        return launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:+$phone")), "Marcador abierto con +$phone; el usuario pulsa llamar.")
    }

    /**
     * Phone for a message: "" when none was given (the app will let the user choose),
     * the digits when found, or null when a contact name was given but not found.
     */
    private fun resolvePhone(input: JsonObject): String? {
        DeviceToolSpecs.normalizePhone(input.str("telefono"))?.let { return it }
        val name = input.str("contacto") ?: return ""
        val matches = findContacts(name) ?: return null
        return if (matches.size == 1) DeviceToolSpecs.normalizePhone(matches.first().second) else null
    }

    private fun contactProblem(input: JsonObject): ToolResult {
        val name = input.str("contacto").orEmpty()
        val matches = findContacts(name)
        return when {
            matches == null -> ToolResult(
                "No tengo permiso para leer los contactos. Pide al usuario el número, o que active " +
                    "'Contactos' en Ajustes de Zafiro.",
                isError = true,
            )
            matches.isEmpty() -> ToolResult("No encontré ningún contacto llamado '$name'. Pide el número.", isError = true)
            else -> ToolResult(
                "Hay varios contactos que coinciden. Pregunta cuál: " +
                    matches.joinToString("; ") { "${it.first} (${it.second})" },
                isError = true,
            )
        }
    }

    private fun findContactTool(input: JsonObject): ToolResult {
        val name = input.str("nombre") ?: return missing("nombre")
        val matches = findContacts(name)
            ?: return ToolResult("Sin permiso de contactos. El usuario puede activarlo en Ajustes de Zafiro.", isError = true)
        if (matches.isEmpty()) return ToolResult("No hay contactos que coincidan con '$name'.")
        return ToolResult(matches.joinToString("\n") { "${it.first}: ${it.second}" })
    }

    /** Up to 5 (name, number) pairs, or null without the READ_CONTACTS permission. */
    private fun findContacts(name: String): List<Pair<String, String>>? {
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        if (name.isBlank()) return emptyList()
        val result = LinkedHashMap<String, Pair<String, String>>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        app.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$name%"),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext() && result.size < MAX_CONTACTS) {
                val display = cursor.getString(0) ?: continue
                val number = cursor.getString(1) ?: continue
                val key = DeviceToolSpecs.normalizePhone(number) ?: continue
                result.putIfAbsent(key, display to number)
            }
        }
        return result.values.toList()
    }

    // --- Media, apps and web -------------------------------------------------------------

    private fun music(input: JsonObject): ToolResult {
        val query = input.str("consulta") ?: return missing("consulta")
        val preferred = when (input.str("app")) {
            "spotify" -> SPOTIFY
            "youtube_music" -> YT_MUSIC
            "youtube" -> YOUTUBE
            else -> null
        }
        // 1) Ask the music app to search and play directly.
        val playPackage = preferred ?: listOf(SPOTIFY, YT_MUSIC).firstOrNull { isInstalled(it) }
        if (playPackage != null && playPackage != YOUTUBE && isInstalled(playPackage)) {
            val play = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                putExtra(SearchManager.QUERY, query)
                setPackage(playPackage)
            }
            if (tryStart(play)) return ToolResult("Reproduciendo '$query' en ${appName(playPackage)}.")
        }
        // 2) Open the search screen of the app (or its website).
        val fallback = when (playPackage) {
            SPOTIFY -> Intent(Intent.ACTION_VIEW, Uri.parse(DeviceToolSpecs.spotifySearchUri(query)))
            YOUTUBE -> Intent(Intent.ACTION_VIEW, Uri.parse(DeviceToolSpecs.youtubeSearchUrl(query)))
            else -> Intent(Intent.ACTION_VIEW, Uri.parse(DeviceToolSpecs.youtubeMusicSearchUrl(query)))
        }
        if (tryStart(fallback)) return ToolResult("Abrí la búsqueda de '$query'; el usuario elige qué reproducir.")
        // 3) Let any player handle it.
        val generic = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
        }
        return launch(generic, "Le pedí al reproductor del teléfono que ponga '$query'.")
    }

    private fun openApp(input: JsonObject): ToolResult {
        val name = input.str("nombre") ?: return missing("nombre")
        val pm = app.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcher, 0)
        val labels = apps.map { it.loadLabel(pm).toString() }
        val index = DeviceToolSpecs.bestMatch(name, labels)
        if (index < 0) return ToolResult("No encontré una app llamada '$name' en el teléfono.", isError = true)
        val info = apps[index].activityInfo
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(info.packageName, info.name)
        return launch(intent, "Abrí ${labels[index]}.")
    }

    private fun openLink(input: JsonObject): ToolResult {
        val url = input.str("url") ?: return missing("url")
        val uri = Uri.parse(url)
        if (uri.scheme != "https" && uri.scheme != "http") {
            return ToolResult("Solo puedo abrir enlaces http o https.", isError = true)
        }
        return launch(Intent(Intent.ACTION_VIEW, uri), "Abrí $url en el navegador.")
    }

    private fun webSearch(input: JsonObject): ToolResult {
        val query = input.str("consulta") ?: return missing("consulta")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(DeviceToolSpecs.googleSearchUrl(query)))
        return launch(intent, "Abrí la búsqueda de '$query' en el navegador.")
    }

    private fun map(input: JsonObject): ToolResult {
        val destination = input.str("destino") ?: return missing("destino")
        val encoded = DeviceToolSpecs.encode(destination)
        val navigate = input.bool("navegar") == true
        val uri = if (navigate) "google.navigation:q=$encoded" else "geo:0,0?q=$encoded"
        if (tryStart(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))) {
            return ToolResult(if (navigate) "Ruta a '$destination' iniciada en el mapa." else "Mapa abierto en '$destination'.")
        }
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=$encoded"))
        return launch(web, "Abrí '$destination' en Google Maps web.")
    }

    // --- Clock and calendar --------------------------------------------------------------

    private fun alarm(input: JsonObject): ToolResult {
        val hour = input.int("hora")?.takeIf { it in 0..23 } ?: return missing("hora (0-23)")
        val minute = input.int("minuto")?.takeIf { it in 0..59 } ?: 0
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            input.str("etiqueta")?.let { putExtra(AlarmClock.EXTRA_MESSAGE, it) }
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        return launch(intent, "Alarma puesta a las %02d:%02d.".format(hour, minute))
    }

    private fun timer(input: JsonObject): ToolResult {
        val seconds = input.int("segundos")?.takeIf { it in 1..86_400 } ?: return missing("segundos")
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            input.str("etiqueta")?.let { putExtra(AlarmClock.EXTRA_MESSAGE, it) }
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        return launch(intent, "Temporizador de $seconds segundos iniciado.")
    }

    private fun event(input: JsonObject): ToolResult {
        val title = input.str("titulo") ?: return missing("titulo")
        val start = DeviceToolSpecs.parseLocalDateTime(input.str("inicio"))
            ?: return ToolResult("La fecha de inicio debe tener el formato AAAA-MM-DDTHH:MM.", isError = true)
        val end = DeviceToolSpecs.parseLocalDateTime(input.str("fin"))
        val startMillis = millis(start)
        val endMillis = end?.let { millis(it) } ?: (startMillis + 60 * 60 * 1000L)
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            input.str("lugar")?.let { putExtra(CalendarContract.Events.EVENT_LOCATION, it) }
            input.str("descripcion")?.let { putExtra(CalendarContract.Events.DESCRIPTION, it) }
        }
        return launch(intent, "Calendario abierto con el evento '$title' relleno; el usuario lo guarda.")
    }

    private fun millis(parts: IntArray): Long = Calendar.getInstance().apply {
        set(parts[0], parts[1] - 1, parts[2], parts[3], parts[4], 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    // --- Device ---------------------------------------------------------------------------

    private fun flashlight(input: JsonObject): ToolResult {
        val on = input.bool("encender") ?: return missing("encender")
        val camera = app.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return ToolResult("Este teléfono no tiene linterna disponible.", isError = true)
        return try {
            val id = camera.cameraIdList.firstOrNull { id ->
                camera.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return ToolResult("No encontré una cámara con flash.", isError = true)
            camera.setTorchMode(id, on)
            ToolResult(if (on) "Linterna encendida." else "Linterna apagada.")
        } catch (e: Exception) {
            ToolResult("No pude usar la linterna: ${e.message ?: "error"}", isError = true)
        }
    }

    private fun phoneStatus(): ToolResult {
        val battery = app.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val level = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = battery?.isCharging == true
        val now = SimpleDateFormat("EEEE d 'de' MMMM 'de' yyyy, HH:mm", Locale("es")).format(Date())
        val batteryText = when {
            level == null || level < 0 -> "desconocida"
            charging -> "$level % (cargando)"
            else -> "$level %"
        }
        return ToolResult("Ahora es $now. Batería: $batteryText.")
    }

    private fun copy(input: JsonObject): ToolResult {
        val text = input.str("texto") ?: return missing("texto")
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return ToolResult("Portapapeles no disponible.", isError = true)
        clipboard.setPrimaryClip(ClipData.newPlainText("Z4firo", text))
        return ToolResult("Texto copiado al portapapeles.")
    }

    private fun share(input: JsonObject): ToolResult {
        val text = input.str("texto") ?: return missing("texto")
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        return launch(Intent.createChooser(send, "Compartir con"), "Menú de compartir abierto; el usuario elige la app.")
    }

    // --- Helpers --------------------------------------------------------------------------

    private fun missing(what: String) = ToolResult("Falta el dato: $what.", isError = true)

    private fun isInstalled(packageName: String): Boolean = try {
        app.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    private fun appName(packageName: String): String = when (packageName) {
        SPOTIFY -> "Spotify"
        YT_MUSIC -> "YouTube Music"
        YOUTUBE -> "YouTube"
        else -> packageName
    }

    private fun tryStart(intent: Intent): Boolean = try {
        app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }

    private fun launch(intent: Intent, success: String): ToolResult =
        if (tryStart(intent)) {
            ToolResult(success)
        } else {
            ToolResult("No hay ninguna app en el teléfono que pueda hacer esto.", isError = true)
        }

    private companion object {
        const val MAX_CONTACTS = 5
        const val SPOTIFY = "com.spotify.music"
        const val YT_MUSIC = "com.google.android.apps.youtube.music"
        const val YOUTUBE = "com.google.android.youtube"
    }
}
