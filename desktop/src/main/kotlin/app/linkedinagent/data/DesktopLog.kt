package app.linkedinagent.data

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
import java.io.File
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

/** Desktop copy of the post log. Same JSON shape as the Android log and backup files. */
class LogRepository(private val dir: File) {

    private val file = File(dir, "log.json")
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

    fun csv(): String = buildString {
        appendLine("date,workflow,hook,first_line")
        for (entry in _entries.value) {
            appendLine(
                listOf(
                    entry.formattedDate(),
                    entry.workflow,
                    entry.hook,
                    entry.firstLine,
                ).joinToString(",") { field -> "\"" + field.replace("\"", "\"\"") + "\"" },
            )
        }
    }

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

    fun recentForPrompt(now: Long = System.currentTimeMillis(), days: Long = 14): String {
        val cutoff = now - days * 24 * 60 * 60 * 1000
        return _entries.value
            .filter { it.dateMillis >= cutoff }
            .joinToString("\n") { entry ->
                "${entry.formattedDate()} | ${entry.workflow} | ${entry.hook} | ${entry.firstLine}"
            }
    }

    private fun load(): List<PostLogEntry> {
        val raw = runCatching { file.readText() }.getOrNull() ?: return emptyList()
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
        }.toString()
        writeJsonArray(array)
    }

    private fun writeJsonArray(array: String) {
        dir.mkdirs()
        file.writeText(array)
    }

    private fun JsonObject.string(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

    private companion object {
        const val MAX_ENTRIES = 200
    }
}
