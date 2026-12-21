package app.linkedinagent.data

import app.linkedinagent.workflow.ResultBlock
import app.linkedinagent.workflow.WorkflowId
import app.linkedinagent.workflow.WorkflowOutput
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.File

/** Saved state of one workflow screen. Same shape as the Android class, so DraftCodec is shared. */
data class WorkflowDraft(
    val inputs: Map<String, String> = emptyMap(),
    val output: WorkflowOutput? = null,
    val hooksOutput: WorkflowOutput? = null,
    val hooksVisible: Boolean = false,
    val chosenHook: ResultBlock? = null,
    val loggedIndices: Set<Int> = emptySet(),
    val feedback: String = "",
    val label: String = "",
    val pinned: Boolean = false,
    val updatedAt: Long = 0L,
)

data class SavedDraft(val workflow: WorkflowId, val draft: WorkflowDraft)

/** Desktop copy of the draft repository, stored as one JSON file next to the settings. */
class DraftRepository(private val dir: File) {

    private val file = File(dir, "drafts.json")
    private var drafts: MutableMap<String, JsonObject> = load()

    fun load(workflow: WorkflowId): WorkflowDraft? =
        drafts[workflow.name]?.let { DraftCodec.fromJson(it) }

    fun save(workflow: WorkflowId, draft: WorkflowDraft) {
        val stamped = draft.copy(updatedAt = System.currentTimeMillis())
        drafts[workflow.name] = DraftCodec.toJson(stamped)
        flush()
    }

    fun clear(workflow: WorkflowId) {
        if (drafts.remove(workflow.name) != null) flush()
    }

    fun clearAll() {
        if (drafts.isNotEmpty()) {
            drafts = mutableMapOf()
            flush()
        }
    }

    fun list(): List<SavedDraft> = WorkflowId.entries
        .mapNotNull { workflow -> load(workflow)?.let { SavedDraft(workflow, it) } }
        .sortedWith(compareByDescending<SavedDraft> { it.draft.pinned }.thenByDescending { it.draft.updatedAt })

    fun setPinned(workflow: WorkflowId, pinned: Boolean) {
        val draft = load(workflow) ?: return
        save(workflow, draft.copy(pinned = pinned))
    }

    fun rename(workflow: WorkflowId, label: String) {
        val draft = load(workflow) ?: return
        save(workflow, draft.copy(label = label.trim()))
    }

    fun exportJson(): JsonArray = buildJsonArray {
        for (workflow in WorkflowId.entries) {
            load(workflow)?.let { draft ->
                add(buildJsonObject {
                    put("workflow", workflow.name)
                    put("draft", DraftCodec.toJson(draft))
                })
            }
        }
    }

    fun importJson(array: JsonArray) {
        for (element in array) {
            val obj = element as? JsonObject ?: continue
            val name = (obj["workflow"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val workflow = runCatching { WorkflowId.valueOf(name) }.getOrNull() ?: continue
            val draftObj = obj["draft"] as? JsonObject ?: continue
            DraftCodec.fromJson(draftObj)?.let { save(workflow, it) }
        }
    }

    private fun load(): MutableMap<String, JsonObject> {
        val raw = runCatching { file.readText() }.getOrNull() ?: return mutableMapOf()
        return runCatching {
            Json.parseToJsonElement(raw).jsonObject.mapNotNull { (key, value) ->
                (value as? JsonObject)?.let { key to it }
            }.toMap().toMutableMap()
        }.getOrDefault(mutableMapOf())
    }

    private fun flush() {
        dir.mkdirs()
        file.writeText(buildJsonObject { drafts.forEach { (key, value) -> put(key, value) } }.toString())
    }
}
