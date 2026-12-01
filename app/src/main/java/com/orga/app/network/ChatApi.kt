package com.orga.app.network

import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

data class ApiMessage(val role: String, val content: String)

data class GroqRequest(
    val model: String = "llama-3.1-8b-instant",
    val messages: List<ApiMessage>
)

data class Choice(val message: ApiMessage)

data class GroqResponse(val choices: List<Choice>)

interface ChatApi {
    @POST("openai/v1/chat/completions")
    suspend fun sendChat(
        @Header("Authorization") auth: String,
        @Body request: GroqRequest
    ): GroqResponse
}