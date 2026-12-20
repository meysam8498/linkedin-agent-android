package app.linkedinagent.data

import android.content.Context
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

/** Saved state of one workflow screen: inputs and the last result, so nothing is lost. */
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

/** One saved draft with its workflow, for the drafts list. */
data class SavedDraft(val workflow: WorkflowId, val draft: WorkflowDraft)

/**
 * Local drafts, one per workflow. Only the text the model returned is stored; the humanizer
 * report is rebuilt on the phone when the draft is opened again.
 */
class DraftRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(workflow: WorkflowId): WorkflowDraft? {
        val raw = prefs.getString(key(workflow), null) ?: return null
        return runCatching {
            DraftCodec.fromJson(Json.parseToJsonElement(raw).jsonObject)
        }.getOrNull()
    }

    fun save(workflow: WorkflowId, draft: WorkflowDraft) {
        val stamped = draft.copy(updatedAt = System.currentTimeMillis())
        prefs.edit().putString(key(workflow), DraftCodec.toJson(stamped).toString()).apply()
    }

    fun clear(workflow: WorkflowId) {
        prefs.edit().remove(key(workflow)).apply()
    }

    fun clearAll() {
        WorkflowId.entries.forEach { clear(it) }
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

    private fun key(workflow: WorkflowId): String = "draft_${workflow.name}"

    private companion object {
        const val PREFS_NAME = "linkedin_agent_drafts"
    }
}
