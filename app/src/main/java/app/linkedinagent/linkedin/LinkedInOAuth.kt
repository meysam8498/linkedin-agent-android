package app.linkedinagent.linkedin

import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Base64

/**
 * Builds the authorization URL and reads the deep-link callback.
 * No Android classes are used here, so the unit tests can check both.
 */
object LinkedInOAuth {

    const val DEEP_LINK = "linkedinagent://oauth"

    sealed interface Callback {
        data class Success(val code: String, val state: String) : Callback
        data class Failure(val error: String, val description: String) : Callback
        data object Cancelled : Callback
    }

    fun newState(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(24)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun authorizationUrl(config: LinkedInConfig, state: String): String {
        val params = linkedMapOf(
            "response_type" to "code",
            "client_id" to config.clientId,
            "redirect_uri" to config.redirectUri,
            "state" to state,
            "scope" to LinkedInConfig.SCOPE,
        )
        val query = params.entries.joinToString("&") { (key, value) ->
            encode(key) + "=" + encode(value)
        }
        return LinkedInConfig.AUTHORIZATION_URL + "?" + query
    }

    /** Parses linkedinagent://oauth?code=...&state=... (or ?error=...). */
    fun parseCallback(uri: String): Callback {
        val queryStart = uri.indexOf('?')
        if (queryStart < 0) return Callback.Cancelled
        val query = uri.substring(queryStart + 1).substringBefore('#')
        val params = parseQuery(query)
        val error = params["error"]
        if (!error.isNullOrBlank()) {
            if (error.equals("user_cancelled_authorize", ignoreCase = true) ||
                error.equals("access_denied", ignoreCase = true)
            ) {
                return Callback.Cancelled
            }
            return Callback.Failure(error, params["error_description"].orEmpty())
        }
        val code = params["code"].orEmpty()
        if (code.isBlank()) return Callback.Cancelled
        return Callback.Success(code, params["state"].orEmpty())
    }

    fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split('&').mapNotNull { pair ->
            if (pair.isBlank()) return@mapNotNull null
            val index = pair.indexOf('=')
            if (index < 0) {
                decode(pair) to ""
            } else {
                decode(pair.substring(0, index)) to decode(pair.substring(index + 1))
            }
        }.toMap()
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun decode(value: String): String = runCatching {
        URLDecoder.decode(value, "UTF-8")
    }.getOrDefault(value)
}
