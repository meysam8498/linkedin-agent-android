package app.linkedinagent.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class PostLogEntry(
    val dateMillis: Long,
    val workflow: String,
    val hook: String,
    val firstLine: String,
) {
    fun formattedDate(): String = DateTimeFormatter.ISO_LOCAL_DATE
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(dateMillis))
}

/**
 * The repo's log.md: the date, the hook and the first line of each post the user approved.
 * The app writes it when the user taps "Mark as posted"; nothing is sent to LinkedIn.
 */
class LogRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<PostLogEntry>> = _entries.asStateFlow()

    fun add(workflow: String, hook: String, firstLine: String, now: Long = System.currentTimeMillis()) {
        val entry = PostLogEntry(
            dateMillis = now,
            workflow = workflow,
            hook = hook.trim(),
            firstLine = firstLine.trim().lineSequence().firstOrNull().orEmpty(),
        )
        val updated = (_entries.value + entry).takeLast(MAX_ENTRIES)
        save(updated)
        _entries.value = updated
    }

    fun deleteAt(index: Int) {
        val current = _entries.value
        if (index !in current.indices) return
        val updated = current.toMutableList().apply { removeAt(index) }
        save(updated)
        _entries.value = updated
    }

    fun updateAt(index: Int, workflow: String, hook: String, firstLine: String) {
        val current = _entries.value
        if (index !in current.indices) return
        val updated = current.toMutableList()
        updated[index] = updated[index].copy(
            workflow = workflow.trim(),
            hook = hook.trim(),
            firstLine = firstLine.trim().lineSequence().firstOrNull().orEmpty(),
        )
        save(updated)
        _entries.value = updated
    }

    fun all(): List<PostLogEntry> = _entries.value

    fun replaceAll(entries: List<PostLogEntry>) {
        val cleaned = entries.takeLast(MAX_ENTRIES)
        save(cleaned)
        _entries.value = cleaned
    }

    /** CSV export of all log entries. */
    fun csv(): String = buildString {
        appendLine("date,workflow,hook,first_line")
        for (entry in _entries.value) {
            appendLine(
                listOf(
                    entry.formattedDate(),
                    entry.workflow,
                    entry.hook,
                    entry.firstLine,
                ).joinToString(",") { field ->
                    "\"" + field.replace("\"", "\"\"") + "\""
                },
            )
        }
    }

    /** Markdown export, in the same shape as the repo's log.md. */
    fun markdown(): String = buildString {
        appendLine("# Post log")
        appendLine()
        if (_entries.value.isEmpty()) {
            appendLine("No posts logged yet.")
        } else {
            for (entry in _entries.value) {
                val hook = if (entry.hook.isNotBlank()) " · ${entry.hook}" else ""
                appendLine("- ${entry.formattedDate()} · ${entry.workflow}$hook")
                appendLine("  ${entry.firstLine}")
            }
        }
    }

    /** Text for the plan prompt. Keeps the last [days] days so the week does not repeat itself. */
    fun recentForPrompt(now: Long = System.currentTimeMillis(), days: Long = 14): String {
        val cutoff = now - days * 24 * 60 * 60 * 1000
        return _entries.value
            .filter { it.dateMillis >= cutoff }
            .joinToString("\n") { entry ->
                "${entry.formattedDate()} | ${entry.workflow} | ${entry.hook} | ${entry.firstLine}"
            }
    }

    private fun load(): List<PostLogEntry> {
        val raw = prefs.getString(KEY_LOG, null) ?: return emptyList()
        return runCatching {
            Json.parseToJsonElement(raw).jsonArray.mapNotNull { element ->
                val obj = element.jsonObject
                PostLogEntry(
                    dateMillis = obj["date"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                    workflow = obj.string("workflow"),
                    hook = obj.string("hook"),
                    firstLine = obj.string("first_line"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun save(entries: List<PostLogEntry>) {
        val array = buildJsonArray {
            entries.forEach { entry ->
                add(buildJsonObject {
                    put("date", entry.dateMillis)
                    put("workflow", entry.workflow)
                    put("hook", entry.hook)
                    put("first_line", entry.firstLine)
                })
            }
        }
        prefs.edit().putString(KEY_LOG, array.toString()).apply()
    }

    private fun JsonObject.string(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

    private companion object {
        const val PREFS_NAME = "linkedin_agent_log"
        const val KEY_LOG = "post_log"
        const val MAX_ENTRIES = 200
    }
}
