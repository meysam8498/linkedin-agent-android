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
/** Summary shown before a restore replaces current data. */
data class BackupPreview(
    val format: Int,
    val name: String,
    val headline: String,
    val logCount: Int,
    val draftCount: Int,
    val encrypted: Boolean,
)

class BackupRepository(
    private val settings: SettingsRepository,
    private val logs: LogRepository,
    private val drafts: DraftRepository,
) {

    fun exportJson(now: Long = System.currentTimeMillis(), password: String? = null): String {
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
        val raw = Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), root)
        return if (!password.isNullOrBlank()) BackupCrypto.encrypt(raw, password) else raw
    }

    /** Reads the backup header and counts without changing any app data. */
    fun previewJson(raw: String, password: String? = null): BackupPreview {
        val root = parseBackup(raw, password)
        val logCount = (root["log"] as? JsonArray)?.size ?: 0
        val draftCount = (root["drafts"] as? JsonArray)?.size ?: 0
        return BackupPreview(
            format = root.int("format") ?: 0,
            name = root.string("name"),
            headline = root.string("headline"),
            logCount = logCount,
            draftCount = draftCount,
            encrypted = BackupCrypto.isEncrypted(raw),
        )
    }

    /** Throws [IllegalArgumentException] with a short reason when the file is not a backup. */
    fun importJson(raw: String, password: String? = null) {
        val root = parseBackup(raw, password)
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

    private fun parseBackup(raw: String, password: String?): JsonObject {
        val plain = if (BackupCrypto.isEncrypted(raw)) {
            BackupCrypto.decrypt(raw, password.orEmpty())
        } else {
            raw
        }
        val root = runCatching { Json.parseToJsonElement(plain).jsonObject }
            .getOrElse { throw IllegalArgumentException("not valid JSON") }
        if (root.string("app") != "linkedin-agent-android") {
            throw IllegalArgumentException("not a LinkedIn Agent backup")
        }
        val format = root.int("format") ?: 0
        if (format < 1 || format > FORMAT_VERSION) {
            throw IllegalArgumentException("unsupported backup version $format")
        }
        return root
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
