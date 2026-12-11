package com.orga.app.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.net.URLEncoder

data class WikiResponse(val query: WikiQuery? = null)
data class WikiQuery(val pages: Map<String, WikiPage>? = null)
data class WikiPage(val pageid: Int = 0, val title: String = "", val extract: String? = null)

interface WebSearchApi {
    @GET("https://html.duckduckgo.com/html/")
    suspend fun duckDuckGo(@Query("q") query: String): okhttp3.ResponseBody

    @GET("https://{lang}.wikipedia.org/w/api.php")
    suspend fun wikipedia(
        @Path("lang") lang: String,
        @Query("action") action: String = "query",
        @Query("generator") generator: String = "search",
        @Query("gsrsearch") search: String,
        @Query("gsrlimit") limit: Int = 5,
        @Query("prop") prop: String = "extracts",
        @Query("exintro") exintro: Int = 1,
        @Query("explaintext") explainText: Int = 1,
        @Query("exchars") exChars: Int = 500,
        @Query("format") format: String = "json"
    ): WikiResponse
}

class ApiStatusException(val code: Int, val detail: String?) : Exception("HTTP $code")

/**
 * Free web access: DuckDuckGo HTML search (no key), Wikipedia fallback (no key),
 * page reading, Pollinations image generation (free tier, no key) and the
 * optional user-controlled Linux bridge. All calls run on IO.
 */
class WebSearchService(
    private val client: OkHttpClient,
    private val searchApi: WebSearchApi
) {
    suspend fun search(query: String, languageTag: String): List<SearchResult> = withContext(Dispatchers.IO) {
        try {
            val html = searchApi.duckDuckGo(query).string()
            val results = parseDdgResults(html)
            if (results.isNotEmpty()) return@withContext results
        } catch (e: Exception) {
            // fall through to Wikipedia
        }
        val lang = languageTag.substringBefore('-').lowercase().takeIf { it.isNotBlank() } ?: "fr"
        val wikiLang = if (lang == "ar") "ar" else lang
        val response = searchApi.wikipedia(lang = wikiLang, search = query)
        response.query?.pages?.values.orEmpty().take(5).map { page ->
            SearchResult(
                title = page.title,
                url = "https://$wikiLang.wikipedia.org/?curid=${page.pageid}",
                snippet = page.extract?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
            )
        }.filter { it.title.isNotBlank() }
    }

    /** Fetches a page and returns its readable text (HTML stripped), capped in size. */
    suspend fun readPage(url: String, maxChars: Int = 6000): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Orga-Android-AI/2.0")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body ?: throw IOException("Réponse vide")
            val text = body.byteStream().use { it.readUpTo(MAX_PAGE_BYTES) }
            val asText = String(text, Charsets.UTF_8)
            if (looksLikeHtml(asText)) htmlToText(asText, maxChars) else asText.take(maxChars)
        }
    }

    /** Free text-to-image via Pollinations. Returns image bytes. */
    suspend fun generateImage(prompt: String): ByteArray = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(prompt.trim(), "UTF-8").replace("+", "%20")
        val url = "https://image.pollinations.ai/prompt/$encoded?width=1024&height=1024&nologo=true"
        val request = Request.Builder().url(url).header("User-Agent", "Orga-Android-AI/2.0").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} (génération d'image indisponible)")
            val contentType = response.body?.contentType()?.toString().orEmpty()
            val bytes = response.body?.byteStream()?.use { it.readUpTo(MAX_IMAGE_BYTES) }
                ?: throw IOException("Image vide")
            if (!contentType.startsWith("image/") && !looksLikeImage(bytes)) {
                throw IOException("Le service n'a pas renvoyé une image")
            }
            bytes
        }
    }

    /** Calls the user's Linux companion bridge (see companion/orga_bridge.py). */
    suspend fun runOnLinux(baseUrl: String, token: String, command: String): String =
        withContext(Dispatchers.IO) {
            val json = JSONObject().apply {
                put("token", token)
                put("command", command)
            }
            val request = Request.Builder()
                .url(normalizeLinuxEndpoint(baseUrl))
                .post(json.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("Pont Linux HTTP ${response.code} : ${bodyText.take(300)}")
                }
                val parsed = runCatching { JSONObject(bodyText) }.getOrNull()
                val output = parsed?.optString("output").orEmpty()
                val error = parsed?.optString("error").orEmpty()
                val code = parsed?.optInt("returncode", -1) ?: -1
                listOf(
                    "Code de sortie : $code",
                    if (output.isNotBlank()) "Sortie :\n${output.take(MAX_BRIDGE_OUTPUT)}" else "",
                    if (error.isNotBlank()) "Erreurs :\n${error.take(MAX_BRIDGE_OUTPUT)}" else ""
                ).filter { it.isNotBlank() }.joinToString("\n")
            }
        }

    private fun java.io.InputStream.readUpTo(cap: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (total < cap) {
            val read = read(buffer, 0, minOf(buffer.size, cap - total))
            if (read < 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun looksLikeHtml(text: String): Boolean {
        val head = text.take(512).lowercase()
        return head.contains("<html") || head.contains("<!doctype") || head.contains("<body")
    }

    private fun looksLikeImage(bytes: ByteArray): Boolean =
        bytes.size > 4 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() ||
            bytes.size > 4 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte()

    private companion object {
        const val MAX_PAGE_BYTES = 300_000
        const val MAX_IMAGE_BYTES = 5_000_000
        const val MAX_BRIDGE_OUTPUT = 12_000
    }
}
