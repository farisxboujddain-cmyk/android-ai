package com.orga.app

import com.orga.app.data.Message
import com.orga.app.network.GroqRequest
import com.orga.app.viewmodel.DEFAULT_MODEL
import com.orga.app.viewmodel.toApiHistory
import org.junit.Assert.assertEquals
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
}
