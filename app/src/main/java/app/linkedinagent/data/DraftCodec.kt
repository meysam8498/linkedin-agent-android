package app.linkedinagent.data

import app.linkedinagent.workflow.ResultBlock
import app.linkedinagent.workflow.WorkflowOutput
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Pure (no Context) encode/decode for [WorkflowDraft]. Used by [DraftRepository] and by tests. */
object DraftCodec {

    fun toJson(draft: WorkflowDraft): JsonObject = buildJsonObject {
        put("inputs", buildJsonObject {
            draft.inputs.forEach { (name, value) -> put(name, value) }
        })
        draft.output?.let { put("output", outputToJson(it)) }
        draft.hooksOutput?.let { put("hooks_output", outputToJson(it)) }
        put("hooks_visible", draft.hooksVisible)
        draft.chosenHook?.let { put("chosen_hook", blockToJson(it)) }
        put("feedback", draft.feedback)
        put("label", draft.label)
        put("pinned", draft.pinned)
        put("logged_indices", buildJsonArray {
            draft.loggedIndices.sorted().forEach { add(JsonPrimitive(it)) }
        })
        put("updated_at", draft.updatedAt)
    }

    fun fromJson(obj: JsonObject): WorkflowDraft? = runCatching {
        val inputs = (obj["inputs"] as? JsonObject)?.entries?.associate { (name, value) ->
            name to (value as? JsonPrimitive)?.contentOrNull.orEmpty()
        }.orEmpty()
        val logged = (obj["logged_indices"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.toIntOrNull() }
            ?.toSet()
            .orEmpty()
        WorkflowDraft(
            inputs = inputs,
            output = (obj["output"] as? JsonObject)?.let(::parseOutput),
            hooksOutput = (obj["hooks_output"] as? JsonObject)?.let(::parseOutput),
            hooksVisible = obj.bool("hooks_visible"),
            chosenHook = (obj["chosen_hook"] as? JsonObject)?.let(::parseBlock),
            feedback = obj.string("feedback"),
            label = obj.string("label"),
            pinned = obj.bool("pinned"),
            loggedIndices = logged,
            updatedAt = obj["updated_at"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
        )
    }.getOrNull()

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
        body = obj.body(),
        draft = obj.bool("draft", default = true),
    )

    private fun JsonObject.string(name: String): String =
        (this[name] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonObject.body(): String = string("body")

    private fun JsonObject.bool(name: String, default: Boolean = false): Boolean =
        (this[name] as? JsonPrimitive)?.booleanOrNull ?: default
}
