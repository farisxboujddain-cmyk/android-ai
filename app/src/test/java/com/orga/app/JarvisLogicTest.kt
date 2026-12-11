package com.orga.app

import com.orga.app.agent.Calculator
import com.orga.app.agent.describeToolCall
import com.orga.app.agent.parseToolCall
import com.orga.app.data.KIND_ERROR
import com.orga.app.data.KIND_TOOL
import com.orga.app.data.Message
import com.orga.app.memory.MemoryExtractor
import com.orga.app.memory.buildSystemContent
import com.orga.app.network.AiProvider
import com.orga.app.network.buildAuthHeader
import com.orga.app.network.buildEndpoint
import com.orga.app.network.buildWebContext
import com.orga.app.network.htmlToText
import com.orga.app.network.normalizeLinuxEndpoint
import com.orga.app.network.parseDdgResults
import com.orga.app.network.parseSseDelta
import com.orga.app.network.toRawGitHubUrl
import com.orga.app.network.unescapeJsonString
import com.orga.app.security.decryptWithKey
import com.orga.app.security.encryptWithKey
import com.orga.app.viewmodel.toApiHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.KeyGenerator

class JarvisLogicTest {

    // ---------- Streaming ----------

    @Test
    fun `sse delta extracts content and ignores done and role deltas`() {
        assertEquals(
            "Bonjour",
            parseSseDelta("""data: {"choices":[{"delta":{"content":"Bonjour"}}]}""")
        )
        assertEquals("", parseSseDelta("data: [DONE]"))
        assertEquals("", parseSseDelta("""data: {"choices":[{"delta":{"role":"assistant"}}]}"""))
        assertEquals("", parseSseDelta(": keep-alive"))
        assertEquals("", parseSseDelta(""))
    }

    @Test
    fun `sse delta unescapes json string`() {
        assertEquals(
            "a\"b\nc",
            parseSseDelta("""data: {"choices":[{"delta":{"content":"a\"b\nc"}}]}""")
        )
        assertEquals("café", unescapeJsonString("caf\\u00e9"))
    }

    // ---------- Providers ----------

    @Test
    fun `endpoints built per provider with override`() {
        assertEquals(
            "https://api.groq.com/openai/v1/chat/completions",
            buildEndpoint(AiProvider.GROQ, null)
        )
        assertEquals(
            "https://openrouter.ai/api/v1/chat/completions",
            buildEndpoint(AiProvider.OPENROUTER, "  ")
        )
        assertEquals(
            "http://192.168.1.20:11434/v1/chat/completions",
            buildEndpoint(AiProvider.OLLAMA_PC, "http://192.168.1.20:11434/v1/")
        )
    }

    @Test
    fun `auth header only when key present`() {
        assertEquals("Bearer gsk_x", buildAuthHeader(" gsk_x "))
        assertNull(buildAuthHeader(""))
        assertNull(buildAuthHeader(null))
    }

    // ---------- Web ----------

    @Test
    fun `ddg parser extracts titles urls and snippets`() {
        val html = """
            <div class="result">
              <a rel="nofollow" class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.com%2Fpage">Titre &amp; test</a>
              <a class="result__snippet" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.com">Résumé <b>gras</b></a>
            </div>
        """.trimIndent()
        val results = parseDdgResults(html)
        assertEquals(1, results.size)
        assertEquals("Titre & test", results[0].title)
        assertEquals("https://example.com/page", results[0].url)
        assertEquals("Résumé gras", results[0].snippet)
    }

    @Test
    fun `html to text strips scripts and tags`() {
        val html = "<html><head><style>x{}</style></head><body><script>evil()</script><h1>Salut</h1><p>le   monde &amp; toi</p></body></html>"
        assertEquals("Salut le monde & toi", htmlToText(html))
    }

    @Test
    fun `web context numbers sources`() {
        val context = buildWebContext(
            listOf(
                com.orga.app.network.SearchResult("A", "https://a.example", "alpha"),
                com.orga.app.network.SearchResult("B", "https://b.example", "beta")
            )
        )
        assertTrue(context.contains("[1] A"))
        assertTrue(context.contains("[2] B"))
    }

    @Test
    fun `github blob url becomes raw`() {
        assertEquals(
            "https://raw.githubusercontent.com/farisxboujddain-cmyk/android-ai/main/README.md",
            toRawGitHubUrl("https://github.com/farisxboujddain-cmyk/android-ai/blob/main/README.md")
        )
        assertNull(toRawGitHubUrl("https://example.com/x"))
        assertEquals(
            "https://raw.githubusercontent.com/a/b/main/f.kt",
            toRawGitHubUrl("https://raw.githubusercontent.com/a/b/main/f.kt")
        )
    }

    @Test
    fun `linux endpoint normalization`() {
        assertEquals("http://192.168.1.20:8765/run", normalizeLinuxEndpoint("http://192.168.1.20:8765/"))
        assertEquals("http://192.168.1.20:8765/run", normalizeLinuxEndpoint("http://192.168.1.20:8765/run"))
    }

    // ---------- Calculator ----------

    @Test
    fun `calculator evaluates arithmetic`() {
        assertEquals(14.0, Calculator.evaluate("2 + 3 * 4"), 1e-9)
        assertEquals(20.0, Calculator.evaluate("(2 + 3) * 4"), 1e-9)
        assertEquals(3.5, Calculator.evaluate("7 / 2"), 1e-9)
        assertEquals(15.0, Calculator.evaluate("sqrt(144) + 3"), 1e-9)
        assertEquals(45.0, Calculator.evaluate("sqrt(144 + 81) * 3"), 1e-9)
        assertEquals(8.0, Calculator.evaluate("2 ^ 3"), 1e-9)
        assertEquals(1.0, Calculator.evaluate("10 % 3"), 1e-9)
        assertEquals(5.0, Calculator.evaluate("max(2, 5, 1)"), 1e-9)
        assertEquals(-4.0, Calculator.evaluate("-abs(-4)"), 1e-9)
    }

    @Test
    fun `calculator rejects injection and errors`() {
        assertFails("1 / 0")
        assertFails("sqrt(-1)")
        assertFails("evil()")
        assertFails("2 +")
        assertFails("1; Drop")
        assertFails("System.exit(1)")
    }

    private fun assertFails(expression: String) {
        try {
            Calculator.evaluate(expression)
            throw AssertionError("Expected failure for: $expression")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }

    // ---------- Agent tool protocol ----------

    @Test
    fun `tool call parsed from model output`() {
        val call = parseToolCall("Je cherche.\nTOOL: {\"name\":\"search_web\",\"arguments\":{\"query\":\"IA 2026\"}}")
        assertEquals("search_web", call?.name)
        assertEquals("IA 2026", call?.arguments?.get("query"))
    }

    @Test
    fun `normal answer is not a tool call`() {
        assertNull(parseToolCall("Voici ma réponse normale."))
        assertNull(parseToolCall(""))
    }

    @Test
    fun `tool description includes arguments`() {
        val call = com.orga.app.agent.ToolCall("linux_run", mapOf("command" to "ls -la"))
        assertTrue(describeToolCall(call).contains("ls -la"))
    }

    // ---------- Memory ----------

    @Test
    fun `memory extraction patterns`() {
        assertEquals(
            listOf("L'utilisateur s'appelle Fares"),
            MemoryExtractor.extractFacts("Bonjour, je m'appelle Fares.")
        )
        assertTrue(MemoryExtractor.extractFacts("Souviens-toi que mon PC est sous Linux Mint").isNotEmpty())
        assertTrue(MemoryExtractor.extractFacts("Mon projet est un assistant Android").isNotEmpty())
        assertTrue(MemoryExtractor.extractFacts("What is the weather?").isEmpty())
    }

    @Test
    fun `secrets are never extracted as memories`() {
        assertTrue(MemoryExtractor.extractFacts("Souviens-toi que mon mot de passe est hunter2").isEmpty())
        assertTrue(MemoryExtractor.extractFacts("Souviens-toi que ma clé gsk_abc123 ne doit pas fuiter").isEmpty())
    }

    @Test
    fun `system content includes memories`() {
        assertEquals("Prompt.", buildSystemContent("Prompt.", emptyList()))
        val withMemory = buildSystemContent("Prompt.", listOf("Fait A"))
        assertTrue(withMemory.contains("Prompt."))
        assertTrue(withMemory.contains("Fait A"))
        assertTrue(withMemory.contains("Faits à retenir"))
    }

    @Test
    fun `history excludes tool and error rows`() {
        val stored = listOf(
            Message(content = "Salut", isUser = true),
            Message(content = "🔧 search_web", isUser = false, kind = KIND_TOOL),
            Message(content = "Erreur serveur (500).", isUser = false, kind = KIND_ERROR),
            Message(content = "Bonjour !", isUser = false)
        )
        val api = toApiHistory(stored)
        assertEquals(listOf("user", "assistant"), api.map { it.role })
        assertEquals(listOf("Salut", "Bonjour !"), api.map { it.content })
    }

    // ---------- Secure storage cipher (pure core) ----------

    @Test
    fun `aes gcm round trip and tamper detection`() {
        val generator = KeyGenerator.getInstance("AES")
        generator.init(256)
        val key = generator.generateKey()
        val encrypted = encryptWithKey(key, "gsk_super_secret")
        assertTrue(encrypted.startsWith("v1:"))
        assertEquals("gsk_super_secret", decryptWithKey(key, encrypted))
        val tampered = encrypted.dropLast(2) + "00"
        assertNull(decryptWithKey(key, tampered))
        assertNull(decryptWithKey(key, "pas-chiffre"))
    }
}
