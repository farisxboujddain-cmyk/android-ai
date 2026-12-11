package com.orga.app.agent

import org.json.JSONObject

data class ToolCall(val name: String, val arguments: Map<String, String>)

/** Tools whose execution always needs an explicit user confirmation in the UI. */
val SENSITIVE_TOOLS = setOf("delete_note", "share_text", "linux_run", "write_project_file")

/**
 * Parses a model-emitted tool order, expected as a whole line:
 * `TOOL: {"name":"search_web","arguments":{"query":"…"}}`
 * Returns null for normal answers. Pure (org.json is stubbed on JVM tests,
 * so the parsing core below works on the raw string with a tiny JSON reader).
 */
internal fun parseToolCall(text: String): ToolCall? {
    val line = text.lines().firstOrNull { it.trim().startsWith("TOOL:") }?.trim() ?: return null
    val json = line.removePrefix("TOOL:").trim()
    val name = extractJsonStringField(json, "name") ?: return null
    val argsStart = json.indexOf("\"arguments\"")
    val arguments = mutableMapOf<String, String>()
    if (argsStart >= 0) {
        val objStart = json.indexOf('{', json.indexOf(':', argsStart))
        if (objStart >= 0) {
            parseFlatJsonObject(json, objStart)?.let { arguments.putAll(it) }
        }
    }
    return ToolCall(name.trim(), arguments)
}

private fun extractJsonStringField(json: String, field: String): String? {
    val regex = Regex(""""$field"\s*:\s*"((?:\\.|[^"\\])*)"""")
    val raw = regex.find(json)?.groupValues?.getOrNull(1) ?: return null
    return com.orga.app.network.unescapeJsonString(raw)
}

private fun parseFlatJsonObject(json: String, startIndex: Int): Map<String, String>? {
    val result = linkedMapOf<String, String>()
    var i = startIndex + 1
    fun skipWs() { while (i < json.length && json[i].isWhitespace()) i++ }
    fun parseString(): String? {
        if (i >= json.length || json[i] != '"') return null
        i++
        val raw = StringBuilder()
        while (i < json.length) {
            val c = json[i]
            if (c == '\\' && i + 1 < json.length) {
                raw.append(c).append(json[i + 1]); i += 2; continue
            }
            if (c == '"') { i++; return com.orga.app.network.unescapeJsonString(raw.toString()) }
            raw.append(c); i++
        }
        return null
    }
    skipWs()
    if (i < json.length && json[i] == '}') return result
    while (i < json.length) {
        skipWs()
        val key = parseString() ?: return null
        skipWs()
        if (i >= json.length || json[i] != ':') return null
        i++
        skipWs()
        val value = when {
            i < json.length && json[i] == '"' -> parseString() ?: return null
            i < json.length && (json[i] == '{' || json[i] == '[') -> {
                // nested value: capture raw until matching close at same depth (best effort)
                val start = i
                var depth = 0
                while (i < json.length) {
                    when (json[i]) {
                        '{', '[' -> depth++
                        '}', ']' -> { depth--; if (depth == 0) { i++; break } }
                    }
                    i++
                }
                json.substring(start, i)
            }
            else -> {
                val start = i
                while (i < json.length && json[i] != ',' && json[i] != '}') i++
                json.substring(start, i).trim()
            }
        }
        result[key] = value
        skipWs()
        if (i < json.length && json[i] == ',') { i++; continue }
        if (i < json.length && json[i] == '}') return result
        return null
    }
    return null
}

/** Human-readable label for the confirmation dialog. Pure — unit-tested. */
internal fun describeToolCall(call: ToolCall): String {
    val args = call.arguments.entries.joinToString(", ") { "${it.key} = ${it.value}" }
    return if (args.isBlank()) call.name else "${call.name} (${args.take(300)})"
}

internal fun toolArgumentsAsJson(arguments: Map<String, String>): String =
    JSONObject(arguments).toString()

/** System instructions describing the tool protocol to the model. */
internal val AGENT_SYSTEM_INSTRUCTIONS =
    """
    Tu es en mode Agent. Tu peux utiliser des outils pour accomplir la tâche.
    Pour utiliser un outil, réponds UNIQUEMENT par une ligne :
    TOOL: {"name":"search_web","arguments":{"query":"ta recherche"}}
    Outils disponibles :
    - search_web(query) : recherche web avec sources
    - read_url(url) : lit une page web ou un fichier brut GitHub
    - calculator(expression) : calcul arithmétique sûr
    - device_info() : infos appareil et date/heure
    - create_note(title, body), list_notes(), delete_note(id)
    - generate_image(prompt) : génère une image (peut prendre du temps)
    - list_project_files(), read_project_file(name)
    - linux_run(command) : commande sur le PC Linux de l'utilisateur (confirmation demandée)
    Après chaque résultat TOOL_RESULT, continue la tâche ou réponds normalement.
    N'invente jamais le résultat d'un outil. Si un outil échoue, explique l'erreur.
    Cite tes sources web avec [1], [2]… quand tu utilises search_web.
    """.trimIndent()
