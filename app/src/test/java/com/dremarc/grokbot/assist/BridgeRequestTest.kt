package com.dremarc.grokbot.assist

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeRequestTest {

    private val token = "abc123"
    private val actions = listOf("reproducir_musica", "linterna")

    @Test
    fun `valid action link is accepted`() {
        val link = "zafiro://accion?nombre=reproducir_musica&args=%7B%22consulta%22%3A%22lo%20fi%22%7D&token=abc123&id=r-1"
        val request = BridgeRequest.parse(link, token, actions) as BridgeRequest.Action
        assertEquals("reproducir_musica", request.name)
        assertEquals("lo fi", (request.args["consulta"] as JsonPrimitive).content)
        assertEquals("r-1", request.requestId)
    }

    @Test
    fun `ask link keeps accents and plus signs`() {
        val link = "zafiro://preguntar?texto=%C2%BFCu%C3%A1nto%20es%202+2%3F&token=abc123"
        val request = BridgeRequest.parse(link, token, actions) as BridgeRequest.Ask
        assertEquals("¿Cuánto es 2+2?", request.text)
    }

    @Test
    fun `wrong or missing token is rejected`() {
        assertTrue(BridgeRequest.parse("zafiro://accion?nombre=linterna&token=nope", token, actions) is BridgeRequest.Rejected)
        assertTrue(BridgeRequest.parse("zafiro://accion?nombre=linterna", token, actions) is BridgeRequest.Rejected)
        // An empty expected token never matches.
        assertTrue(BridgeRequest.parse("zafiro://accion?nombre=linterna&token=", "", actions) is BridgeRequest.Rejected)
    }

    @Test
    fun `unknown actions and bad json are rejected`() {
        assertTrue(BridgeRequest.parse("zafiro://accion?nombre=borrar_todo&token=abc123", token, actions) is BridgeRequest.Rejected)
        assertTrue(BridgeRequest.parse("zafiro://accion?nombre=linterna&args=%5B1%5D&token=abc123", token, actions) is BridgeRequest.Rejected)
        assertTrue(BridgeRequest.parse("https://evil.example/accion?token=abc123", token, actions) is BridgeRequest.Rejected)
    }
}
