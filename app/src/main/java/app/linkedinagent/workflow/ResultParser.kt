package app.linkedinagent.workflow

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Reads the JSON contract the prompts ask for. If the model does not return usable JSON,
 * the raw text is shown instead of pretending it was parsed.
 */
object ResultParser {

    fun parse(raw: String): WorkflowOutput {
        val cleaned = stripFences(raw)
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) return fallback(raw)
        val candidate = cleaned.substring(start, end + 1)
        // A wrong field type (for example "summary": {...} or "blocks": "text") must not crash the UI.
        val parsed = runCatching {
            val root = Json.parseToJsonElement(candidate).jsonObject
            val summary = root.string("summary")
            val footer = root.string("footer")
            val blocks = (root["blocks"] as? JsonArray)?.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                val body = obj.string("body").ifBlank { obj.string("text") }
                if (body.isBlank()) return@mapNotNull null
                ResultBlock(
                    label = obj.string("label"),
                    title = obj.string("title"),
                    body = body,
                    draft = obj["draft"]?.let { it as? JsonPrimitive }?.booleanOrNull ?: true,
                )
            }.orEmpty()
            if (blocks.isEmpty()) null else WorkflowOutput(
                summary = summary,
                blocks = blocks,
                footer = footer,
                raw = raw,
            )
        }.getOrNull()
        return parsed ?: fallback(raw)
    }

    private fun stripFences(text: String): String {
        var value = text.trim()
        if (value.startsWith("```")) {
            val firstNewline = value.indexOf('\n')
            if (firstNewline >= 0) value = value.substring(firstNewline + 1)
            val lastFence = value.lastIndexOf("```")
            if (lastFence >= 0) value = value.substring(0, lastFence)
        }
        return value.trim()
    }

    private fun fallback(raw: String): WorkflowOutput {
        val text = stripFences(raw).trim().ifBlank { raw.trim() }
        if (text.isBlank()) return WorkflowOutput(raw = raw)
        val block = ResultBlock(
            label = "",
            body = text,
            draft = false,
        )
        return WorkflowOutput(blocks = listOf(block), raw = raw)
    }

    private fun JsonObject.string(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
}
