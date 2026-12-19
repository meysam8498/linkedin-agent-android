package app.linkedinagent.workflow

import app.linkedinagent.core.RepoAssets
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class Hook(
    val number: Int,
    val name: String,
    val pattern: String,
    val example: String,
    val useWhen: String,
    val goesWrong: String,
)

data class RubricPart(
    val part: String,
    val points: Int,
    val topScore: String,
)

/**
 * Loads the repo's data files (copies bundled in app/src/main/resources).
 */
class RepoCatalog(
    private val hooksJson: String = RepoAssets.read("repo/hooks.json"),
    private val rubricJson: String = RepoAssets.read("repo/rubric.json"),
    val humanizerSkillMarkdown: String = RepoAssets.humanizerSkill(),
) {
    val hooks: List<Hook> by lazy {
        Json.parseToJsonElement(hooksJson).jsonObject["hooks"]?.jsonArray.orEmpty().map { element ->
            val obj = element.jsonObject
            Hook(
                number = obj.int("n"),
                name = obj.string("name"),
                pattern = obj.string("pattern"),
                example = obj.string("example"),
                useWhen = obj.string("use_when"),
                goesWrong = obj.string("goes_wrong"),
            )
        }
    }

    val rubric: List<RubricPart> by lazy {
        Json.parseToJsonElement(rubricJson).jsonObject["parts"]?.jsonArray.orEmpty().map { element ->
            val obj = element.jsonObject
            RubricPart(
                part = obj.string("part"),
                points = obj.int("points"),
                topScore = obj.string("top_score"),
            )
        }
    }

    val rubricTotal: Int by lazy { rubric.sumOf { it.points } }

    fun hookReference(): String = hooks.joinToString("\n") { hook ->
        "#${hook.number} ${hook.name} | pattern: ${hook.pattern} | use when: ${hook.useWhen} | goes wrong: ${hook.goesWrong}"
    }

    fun rubricReference(): String = rubric.joinToString("\n") { part ->
        "${part.part} (${part.points} points): ${part.topScore}"
    }

    private fun JsonObject.string(key: String): String = this[key]?.jsonPrimitive?.content.orEmpty()

    private fun JsonObject.int(key: String): Int = this[key]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
}
