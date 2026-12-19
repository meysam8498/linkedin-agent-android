package app.linkedinagent.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The humanizer word lists, loaded from words.json (a copy of the repo's file).
 */
class HumanizerData(
    val swaps: Map<String, String>,
    val cuts: List<String>,
    val watch: List<String>,
) {
    companion object {
        fun fromJson(text: String): HumanizerData {
            val root = Json.parseToJsonElement(text).jsonObject
            val swaps = root["swap"]?.jsonObject.orEmpty()
                .mapValues { (_, value) -> value.jsonPrimitive.content }
            val cuts = root["cut"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content }
            val watch = root["watch"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content }
            return HumanizerData(swaps, cuts, watch)
        }

        fun bundled(): HumanizerData = fromJson(RepoAssets.read("repo/words.json"))
    }
}
