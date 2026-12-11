package com.orga.app.memory

/**
 * Extracts durable facts from a user message (« souviens-toi que… », « je
 * m'appelle… »). Anything secret-looking is rejected wholesale: passwords,
 * API keys and tokens are never turned into memories.
 */
object MemoryExtractor {

    private val secretPattern = Regex(
        "(?i)mot de passe|password|api[ _-]?key|gsk_|secret|token|code pin|otp"
    )

    private data class Rule(val regex: Regex, val toFact: (String) -> String)

    private val rules = listOf(
        Rule(Regex("(?i)souviens-toi(?:\\s+que)?\\s+(.+)", RegexOption.DOT_MATCHES_ALL)) { it },
        Rule(Regex("(?i)remember\\s+(?:that\\s+)?(.+)", RegexOption.DOT_MATCHES_ALL)) { it },
        Rule(Regex("(?i)je m'appelle\\s+([^.!?\n]+)")) { "L'utilisateur s'appelle ${it.trim()}" },
        Rule(Regex("(?i)mon nom est\\s+([^.!?\n]+)")) { "L'utilisateur s'appelle ${it.trim()}" },
        Rule(Regex("(?i)my name is\\s+([^.!?\n]+)")) { "The user's name is ${it.trim()}" },
        Rule(Regex("(?i)je préfère\\s+([^.!?\n]+)")) { "L'utilisateur préfère ${it.trim()}" },
        Rule(Regex("(?i)je prefere\\s+([^.!?\n]+)")) { "L'utilisateur préfère ${it.trim()}" },
        Rule(Regex("(?i)mon projet (?:est|s'appelle|consiste à|consiste a)\\s+([^.!?\n]+)")) {
            "Projet de l'utilisateur : ${it.trim()}"
        },
        Rule(Regex("(?i)my project is\\s+([^.!?\n]+)")) { "User project: ${it.trim()}" },
        Rule(Regex("(?i)je travaille sur\\s+([^.!?\n]+)")) { "L'utilisateur travaille sur ${it.trim()}" }
    )

    fun containsSecret(text: String): Boolean = secretPattern.containsMatchIn(text)

    fun extractFacts(message: String): List<String> {
        if (containsSecret(message)) return emptyList()
        val facts = mutableListOf<String>()
        for (rule in rules) {
            val match = rule.regex.find(message) ?: continue
            val captured = match.groupValues.getOrNull(1)?.trim()?.trimEnd('.', '!', '?') ?: continue
            if (captured.isBlank()) continue
            val fact = rule.toFact(captured).replace(Regex("\\s+"), " ").take(MAX_FACT_LENGTH).trim()
            if (fact.isNotBlank() && !containsSecret(fact) && fact !in facts) facts.add(fact)
        }
        return facts
    }

    private const val MAX_FACT_LENGTH = 200
}

/** System content combining the user prompt and remembered facts. Pure — unit-tested. */
internal fun buildSystemContent(systemPrompt: String, memories: List<String>): String {
    val prompt = systemPrompt.trim()
    val cleanMemories = memories.map { it.trim() }.filter { it.isNotEmpty() }
    if (cleanMemories.isEmpty()) return prompt
    val memoryBlock = cleanMemories.joinToString("\n") { "- $it" }
    val block = "Faits à retenir sur l'utilisateur :\n$memoryBlock"
    return if (prompt.isEmpty()) block else "$prompt\n\n$block"
}
