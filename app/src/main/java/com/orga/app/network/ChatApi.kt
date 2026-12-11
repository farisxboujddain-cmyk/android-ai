package com.orga.app.network

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Url

data class ApiMessage(val role: String, val content: String)

data class GroqRequest(
    val model: String = "llama-3.1-8b-instant",
    val messages: List<ApiMessage>,
    val stream: Boolean = false
)

data class Choice(val message: ApiMessage)

data class GroqResponse(val choices: List<Choice>)

interface ChatApi {
    /** Streaming (SSE) chat completion against any OpenAI-compatible endpoint. */
    @POST
    suspend fun streamChat(
        @Url url: String,
        @Header("Authorization") auth: String?,
        @Body request: GroqRequest
    ): Response<ResponseBody>
}

/** Decodes JSON string escapes (\" \\ \n \uXXXX …). Pure — unit-tested. */
internal fun unescapeJsonString(raw: String): String {
    val out = StringBuilder(raw.length)
    var i = 0
    while (i < raw.length) {
        val c = raw[i]
        if (c == '\\' && i + 1 < raw.length) {
            when (val n = raw[i + 1]) {
                '"', '\\', '/' -> { out.append(n); i += 2 }
                'n' -> { out.append('\n'); i += 2 }
                't' -> { out.append('\t'); i += 2 }
                'r' -> { out.append('\r'); i += 2 }
                'b' -> { out.append('\b'); i += 2 }
                'f' -> { out.append('\u000C'); i += 2 }
                'u' -> {
                    val hex = raw.substring(i + 2, minOf(i + 6, raw.length))
                    val code = hex.toIntOrNull(16)
                    if (code != null && hex.length == 4) {
                        out.append(code.toChar()); i += 6
                    } else { out.append(n); i += 2 }
                }
                else -> { out.append(n); i += 2 }
            }
        } else {
            out.append(c); i++
        }
    }
    return out.toString()
}

/** Extracts an API error detail (`{"error":{"message":"…"}}`) from a response body. Pure — unit-tested. */
internal fun extractApiErrorMessage(body: String?): String? {
    if (body.isNullOrBlank()) return null
    val match = Regex(""""message"\s*:\s*"((?:\\.|[^"\\])*)"""").find(body) ?: return null
    return unescapeJsonString(match.groupValues[1]).trim().ifBlank { null }
}

/**
 * Extracts the text delta from one SSE line (`data: {"choices":[{"delta":{"content":"…"}}]}`).
 * Returns "" for [DONE], role-only deltas, keep-alive and non-data lines. Pure — unit-tested.
 */
internal fun parseSseDelta(line: String): String {
    val trimmed = line.trim()
    if (!trimmed.startsWith("data:")) return ""
    val payload = trimmed.removePrefix("data:").trim()
    if (payload.isEmpty() || payload == "[DONE]") return ""
    val match = Regex(""""content"\s*:\s*"((?:\\.|[^"\\])*)"""").find(payload) ?: return ""
    return unescapeJsonString(match.groupValues[1])
}
