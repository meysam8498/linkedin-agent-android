package app.linkedinagent.data

import app.linkedinagent.linkedin.LinkedInToken
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Stores the LinkedIn token as one encrypted JSON value. */
class TokenRepository(private val secrets: SecretStore) {

    fun save(token: LinkedInToken) {
        val json = buildJsonObject {
            put("access_token", token.accessToken)
            put("refresh_token", token.refreshToken.orEmpty())
            put("expires_at", token.expiresAtMillis)
            put("scope", token.scope)
        }.toString()
        secrets.put(KEY, json)
    }

    fun load(): LinkedInToken? {
        val raw = secrets.get(KEY) ?: return null
        return runCatching {
            val obj = Json.parseToJsonElement(raw).jsonObject
            val access = obj.string("access_token")
            if (access.isBlank()) return null
            LinkedInToken(
                accessToken = access,
                refreshToken = obj.string("refresh_token").ifBlank { null },
                expiresAtMillis = obj["expires_at"]?.jsonPrimitive?.longOrNull ?: 0L,
                scope = obj.string("scope"),
            )
        }.getOrNull()
    }

    fun clear() = secrets.remove(KEY)

    private fun JsonObject.string(key: String): String =
        this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

    private companion object {
        const val KEY = "linkedin_token"
    }
}
