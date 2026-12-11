package com.orga.app.network

/**
 * AI providers reachable through an OpenAI-compatible chat-completions endpoint.
 * Nothing is hardcoded with credentials: keys are user-entered and stored encrypted.
 */
enum class AiProvider(
    val id: String,
    val label: String,
    val defaultBaseUrl: String,
    val path: String,
    val defaultModel: String,
    val requiresKey: Boolean,
    val note: String
) {
    GROQ(
        id = "groq",
        label = "Groq",
        defaultBaseUrl = "https://api.groq.com",
        path = "/openai/v1/chat/completions",
        defaultModel = "llama-3.1-8b-instant",
        requiresKey = true,
        note = "Plan gratuit avec limites (console.groq.com)."
    ),
    OPENROUTER(
        id = "openrouter",
        label = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api",
        path = "/v1/chat/completions",
        defaultModel = "meta-llama/llama-3.2-3b-instruct:free",
        requiresKey = true,
        note = "Modèles « :free » gratuits ; le reste est payant selon le fournisseur."
    ),
    OLLAMA_PC(
        id = "ollama",
        label = "Ollama (PC local)",
        defaultBaseUrl = "http://10.0.2.2:11434/v1",
        path = "/chat/completions",
        defaultModel = "llama3.2",
        requiresKey = false,
        note = "Serveur Ollama sur votre PC (émulateur : 10.0.2.2, téléphone réel : IP locale du PC). Aucune clé."
    ),
    CUSTOM(
        id = "custom",
        label = "OpenAI-compatible",
        defaultBaseUrl = "https://api.openai.com/v1",
        path = "/chat/completions",
        defaultModel = "gpt-4o-mini",
        requiresKey = true,
        note = "Tout serveur compatible OpenAI. Attention : OpenAI est payant selon l'usage."
    );

    companion object {
        fun fromId(id: String?): AiProvider = entries.firstOrNull { it.id == id } ?: GROQ
    }
}

/** Builds the full chat-completions URL, honouring a user base-URL override. Pure — unit-tested. */
internal fun buildEndpoint(provider: AiProvider, baseUrlOverride: String?): String {
    val base = baseUrlOverride?.trim()?.trimEnd('/').takeIf { !it.isNullOrEmpty() }
        ?: provider.defaultBaseUrl.trimEnd('/')
    val path = if (provider.path.startsWith("/")) provider.path else "/${provider.path}"
    return base + path
}

/** Authorization header value, or null when no key is needed/available. Pure — unit-tested. */
internal fun buildAuthHeader(key: String?): String? =
    key?.trim()?.takeIf { it.isNotEmpty() }?.let { "Bearer $it" }
