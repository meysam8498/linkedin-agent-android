package app.linkedinagent.data

import app.linkedinagent.workflow.WorkflowId

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * Backup of the data the user typed: profile context, voice file, LLM base URL and model,
 * token saver setting, non-secret LinkedIn app fields and the post log.
 * API keys, the LinkedIn client secret and LinkedIn tokens are never exported.
 */
class BackupRepository(
    private val settings: SettingsRepository,
    private val logs: LogRepository,
    private val drafts: DraftRepository,
) {

    fun exportJson(now: Long = System.currentTimeMillis()): String {
        val value = settings.settings.value
        val root = buildJsonObject {
            put("app", "linkedin-agent-android")
            put("format", FORMAT_VERSION)
            put("exported_at", now)
            put("language", value.language)
            put("name", value.name)
            put("headline", value.headline)
            put("position", value.position)
            put("voice_markdown", value.voiceMarkdown)
            put("llm_base_url", value.llmBaseUrl)
            put("llm_model", value.llmModel)
            put("save_tokens", value.saveTokens)
            put("linkedin_client_id", value.linkedInClientId)
            put("linkedin_redirect_uri", value.linkedInRedirectUri)
            put("log", buildJsonArray {
                for (entry in logs.all()) {
                    add(buildJsonObject {
                        put("date", entry.dateMillis)
                        put("workflow", entry.workflow)
                        put("hook", entry.hook)
                        put("first_line", entry.firstLine)
                    })
                }
            })
            put("drafts", drafts.exportJson())
        }
        return Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), root)
    }

    /** Throws [IllegalArgumentException] with a short reason when the file is not a backup. */
    fun importJson(raw: String) {
        val root = runCatching { Json.parseToJsonElement(raw).jsonObject }
            .getOrElse { throw IllegalArgumentException("not valid JSON") }
        if (root.string("app") != "linkedin-agent-android") {
            throw IllegalArgumentException("not a LinkedIn Agent backup")
        }
        val format = root.int("format") ?: 0
        if (format < 1 || format > FORMAT_VERSION) {
            throw IllegalArgumentException("unsupported backup version $format")
        }
        val logEntries = (root["log"] as? JsonArray)?.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val firstLine = obj.string("first_line")
            if (firstLine.isBlank()) return@mapNotNull null
            PostLogEntry(
                dateMillis = obj.long("date") ?: 0L,
                workflow = obj.string("workflow"),
                hook = obj.string("hook"),
                firstLine = firstLine,
            )
        }.orEmpty()
        settings.applyBackup(
            language = root.string("language").ifBlank { "en" },
            name = root.string("name"),
            headline = root.string("headline"),
            position = root.string("position"),
            voiceMarkdown = root.string("voice_markdown"),
            llmBaseUrl = root.string("llm_base_url"),
            llmModel = root.string("llm_model"),
            saveTokens = (root["save_tokens"] as? JsonPrimitive)?.booleanOrNull ?: true,
            linkedInClientId = root.string("linkedin_client_id"),
            linkedInRedirectUri = root.string("linkedin_redirect_uri"),
        )
        logs.replaceAll(logEntries)
        (root["drafts"] as? JsonArray)?.let { drafts.importJson(it) }
    }

    private fun JsonObject.string(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()

    private companion object {
        const val FORMAT_VERSION = 2
    }
}
