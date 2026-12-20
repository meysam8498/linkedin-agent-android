package app.linkedinagent.data

import android.content.Context
import app.linkedinagent.workflow.ResultBlock
import app.linkedinagent.workflow.WorkflowId
import app.linkedinagent.workflow.WorkflowOutput
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Saved state of one workflow screen: inputs and the last result, so nothing is lost. */
data class WorkflowDraft(
    val inputs: Map<String, String> = emptyMap(),
    val output: WorkflowOutput? = null,
    val hooksOutput: WorkflowOutput? = null,
    val hooksVisible: Boolean = false,
    val chosenHook: ResultBlock? = null,
    val loggedIndices: Set<Int> = emptySet(),
    val updatedAt: Long = 0L,
)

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
            parseDraft(Json.parseToJsonElement(raw).jsonObject)
        }.getOrNull()
    }

    fun save(workflow: WorkflowId, draft: WorkflowDraft) {
        val stamped = draft.copy(updatedAt = System.currentTimeMillis())
        prefs.edit().putString(key(workflow), draftToJson(stamped).toString()).apply()
    }

    fun clear(workflow: WorkflowId) {
        prefs.edit().remove(key(workflow)).apply()
    }

    fun clearAll() {
        WorkflowId.entries.forEach { clear(it) }
    }

    fun exportJson(): JsonArray = buildJsonArray {
        for (workflow in WorkflowId.entries) {
            load(workflow)?.let { draft ->
                add(buildJsonObject {
                    put("workflow", workflow.name)
                    put("draft", draftToJson(draft))
                })
            }
        }
    }

    fun importJson(array: JsonArray) {
        for (element in array) {
            val obj = element as? JsonObject ?: continue
            val name = obj.string("workflow")
            val workflow = runCatching { WorkflowId.valueOf(name) }.getOrNull() ?: continue
            val draftObj = obj["draft"] as? JsonObject ?: continue
            runCatching { parseDraft(draftObj) }.getOrNull()?.let { save(workflow, it) }
        }
    }

    private fun key(workflow: WorkflowId): String = "draft_${workflow.name}"

    private fun draftToJson(draft: WorkflowDraft): JsonObject = buildJsonObject {
        put("inputs", buildJsonObject {
            draft.inputs.forEach { (name, value) -> put(name, value) }
        })
        draft.output?.let { put("output", outputToJson(it)) }
        draft.hooksOutput?.let { put("hooks_output", outputToJson(it)) }
        put("hooks_visible", draft.hooksVisible)
        draft.chosenHook?.let { put("chosen_hook", blockToJson(it)) }
        put("logged_indices", buildJsonArray {
            draft.loggedIndices.sorted().forEach { add(JsonPrimitive(it)) }
        })
        put("updated_at", draft.updatedAt)
    }

    private fun outputToJson(output: WorkflowOutput): JsonObject = buildJsonObject {
        put("summary", output.summary)
        put("footer", output.footer)
        put("raw", output.raw)
        put("blocks", buildJsonArray {
            output.blocks.forEach { add(blockToJson(it)) }
        })
    }

    private fun blockToJson(block: ResultBlock): JsonObject = buildJsonObject {
        put("label", block.label)
        put("title", block.title)
        put("body", block.body)
        put("draft", block.draft)
    }

    private fun parseDraft(obj: JsonObject): WorkflowDraft {
        val inputs = (obj["inputs"] as? JsonObject)?.entries?.associate { (name, value) ->
            name to (value as? JsonPrimitive)?.contentOrNull.orEmpty()
        }.orEmpty()
        val logged = (obj["logged_indices"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.toIntOrNull() }
            ?.toSet()
            .orEmpty()
        return WorkflowDraft(
            inputs = inputs,
            output = (obj["output"] as? JsonObject)?.let(::parseOutput),
            hooksOutput = (obj["hooks_output"] as? JsonObject)?.let(::parseOutput),
            hooksVisible = obj.bool("hooks_visible"),
            chosenHook = (obj["chosen_hook"] as? JsonObject)?.let(::parseBlock),
            loggedIndices = logged,
            updatedAt = obj["updated_at"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
        )
    }

    private fun parseOutput(obj: JsonObject): WorkflowOutput = WorkflowOutput(
        summary = obj.string("summary"),
        footer = obj.string("footer"),
        raw = obj.string("raw"),
        blocks = (obj["blocks"] as? JsonArray)?.mapNotNull { element ->
            (element as? JsonObject)?.let(::parseBlock)
        }.orEmpty(),
    )

    private fun parseBlock(obj: JsonObject): ResultBlock = ResultBlock(
        label = obj.string("label"),
        title = obj.string("title"),
        body = obj.string("body"),
        draft = obj.bool("draft", default = true),
    )

    private fun JsonObject.string(name: String): String =
        (this[name] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonObject.bool(name: String, default: Boolean = false): Boolean =
        (this[name] as? JsonPrimitive)?.booleanOrNull ?: default

    private companion object {
        const val PREFS_NAME = "linkedin_agent_drafts"
    }
}
