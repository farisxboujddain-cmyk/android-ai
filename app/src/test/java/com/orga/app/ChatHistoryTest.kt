package com.orga.app

import com.orga.app.data.Message
import com.orga.app.network.GroqRequest
import com.orga.app.viewmodel.DEFAULT_MODEL
import com.orga.app.viewmodel.buildApiMessages
import com.orga.app.viewmodel.extractApiErrorMessage
import com.orga.app.viewmodel.formatHttpError
import com.orga.app.viewmodel.toApiHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatHistoryTest {

    @Test
    fun `maps user and assistant roles in order`() {
        val stored = listOf(
            Message(content = "Bonjour", isUser = true),
            Message(content = "Salut !", isUser = false),
            Message(content = "Peux-tu m'aider ?", isUser = true)
        )
        val api = toApiHistory(stored)
        assertEquals(listOf("user", "assistant", "user"), api.map { it.role })
        assertEquals(listOf("Bonjour", "Salut !", "Peux-tu m'aider ?"), api.map { it.content })
    }

    @Test
    fun `empty history stays empty`() {
        assertTrue(toApiHistory(emptyList()).isEmpty())
    }

    @Test
    fun `default model is a concrete Groq model name`() {
        assertTrue(DEFAULT_MODEL.isNotBlank())
        assertEquals(DEFAULT_MODEL, GroqRequest(messages = emptyList()).model)
    }

    @Test
    fun `system prompt is prepended trimmed`() {
        val stored = listOf(Message(content = "Bonjour", isUser = true))
        val api = buildApiMessages(stored, "  Réponds en français.  ")
        assertEquals(listOf("system", "user"), api.map { it.role })
        assertEquals("Réponds en français.", api.first().content)
    }

    @Test
    fun `blank system prompt adds no system message`() {
        val stored = listOf(Message(content = "Bonjour", isUser = true))
        val api = buildApiMessages(stored, "   ")
        assertEquals(listOf("user"), api.map { it.role })
    }

    @Test
    fun `extracts groq nested error message`() {
        val body = """{"error":{"message":"Invalid API Key","type":"invalid_request_error","code":401}}"""
        assertEquals("Invalid API Key", extractApiErrorMessage(body))
    }

    @Test
    fun `extract error message handles escapes and missing bodies`() {
        assertEquals("Rate \"limit\" reached", extractApiErrorMessage("""{"error":{"message":"Rate \"limit\" reached"}}"""))
        assertNull(extractApiErrorMessage(null))
        assertNull(extractApiErrorMessage(""))
        assertNull(extractApiErrorMessage("""{"error":{}}"""))
        assertNull(extractApiErrorMessage("not json"))
    }

    @Test
    fun `formats http errors in french with detail`() {
        assertTrue(formatHttpError(401, "Invalid API Key").contains("401"))
        assertTrue(formatHttpError(401, "Invalid API Key").contains("Invalid API Key"))
        assertEquals("Clé API invalide (401).", formatHttpError(401, null))
        assertTrue(formatHttpError(429, null).contains("429"))
        assertTrue(formatHttpError(404, "model not found").contains("404"))
        assertTrue(formatHttpError(500, null).contains("500"))
    }
}
