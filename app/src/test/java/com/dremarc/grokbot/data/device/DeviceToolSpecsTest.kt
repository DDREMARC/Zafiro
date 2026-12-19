package com.dremarc.grokbot.data.device

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceToolSpecsTest {

    @Test
    fun `every tool has a unique valid name, a description and an object schema`() {
        val names = DeviceToolSpecs.names
        assertEquals(names.size, names.toSet().size)
        for (tool in DeviceToolSpecs.definitions) {
            val name = (tool["name"] as JsonPrimitive).content
            // API rule: ^[a-zA-Z0-9_-]{1,64}$
            assertTrue(name, Regex("^[a-zA-Z0-9_-]{1,64}$").matches(name))
            assertTrue((tool["description"] as JsonPrimitive).content.isNotBlank())
            val schema = tool["input_schema"] as JsonObject
            assertEquals("object", (schema["type"] as JsonPrimitive).content)
            val properties = schema["properties"] as JsonObject
            val required = (schema["required"] as? JsonArray)?.map { (it as JsonPrimitive).content }.orEmpty()
            required.forEach { assertTrue("$name requires unknown $it", properties.containsKey(it)) }
        }
    }

    @Test
    fun `peruvian mobile numbers get the country code`() {
        assertEquals("51987654321", DeviceToolSpecs.normalizePhone("987 654 321"))
        assertEquals("51987654321", DeviceToolSpecs.normalizePhone("+51 987-654-321"))
        assertEquals("34600111222", DeviceToolSpecs.normalizePhone("+34 600 111 222"))
        assertNull(DeviceToolSpecs.normalizePhone("123"))
        assertNull(DeviceToolSpecs.normalizePhone(null))
    }

    @Test
    fun `whatsapp link encodes the message`() {
        assertEquals(
            "https://wa.me/51987654321?text=Hola%20%C2%BFqu%C3%A9%20tal%3F%20%26%20chau",
            DeviceToolSpecs.whatsappUrl("51987654321", "Hola ¿qué tal? & chau"),
        )
        assertEquals("https://wa.me/?text=hola", DeviceToolSpecs.whatsappUrl(null, "hola"))
    }

    @Test
    fun `app names match without accents or case`() {
        val labels = listOf("Calculadora", "Cámara", "Ajustes", "TikTok", "Spotify: música")
        assertEquals(1, DeviceToolSpecs.bestMatch("camara", labels))
        assertEquals(3, DeviceToolSpecs.bestMatch("tik tok".replace(" ", ""), labels))
        assertEquals(4, DeviceToolSpecs.bestMatch("spotify", labels))
        assertEquals(2, DeviceToolSpecs.bestMatch("AJUSTES", labels))
        assertEquals(-1, DeviceToolSpecs.bestMatch("whatsapp", labels))
    }

    @Test
    fun `local date time is parsed and validated`() {
        assertArrayEquals(intArrayOf(2026, 12, 20, 15, 30), DeviceToolSpecs.parseLocalDateTime("2026-12-20T15:30"))
        assertArrayEquals(intArrayOf(2026, 1, 2, 7, 5), DeviceToolSpecs.parseLocalDateTime("2026-01-02 7:05:00"))
        assertNull(DeviceToolSpecs.parseLocalDateTime("2026-13-01T10:00"))
        assertNull(DeviceToolSpecs.parseLocalDateTime("mañana a las 3"))
    }

    @Test
    fun `labels read naturally`() {
        val input = buildJsonObject {
            put("contacto", "Ana")
            put("mensaje", "hola")
        }
        assertEquals("Preparando WhatsApp para Ana", DeviceToolSpecs.label(DeviceToolSpecs.WHATSAPP, input))
        val off = buildJsonObject { put("encender", false) }
        assertEquals("Apagando linterna", DeviceToolSpecs.label(DeviceToolSpecs.FLASHLIGHT, off))
    }
}
