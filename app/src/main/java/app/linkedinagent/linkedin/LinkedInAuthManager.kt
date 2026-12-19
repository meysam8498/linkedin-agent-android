package app.linkedinagent.linkedin

import app.linkedinagent.data.SettingsRepository
import app.linkedinagent.data.TokenRepository

enum class AuthFailure {
    NOT_CONFIGURED,
    STATE_MISMATCH,
    CANCELLED,
    UNAUTHORIZED,
    RATE_LIMITED,
    NETWORK,
    TIMEOUT,
    SERVER,
}

sealed interface AuthResult {
    data class Success(val user: LinkedInUser) : AuthResult
    data class Failed(
        val failure: AuthFailure,
        val detail: String? = null,
        val retryAfterSeconds: Int? = null,
    ) : AuthResult
}

/**
 * Runs LinkedIn's authorization code flow:
 * 1. build the authorize URL and remember the state value,
 * 2. receive code and state through the deep link,
 * 3. exchange the code and read /v2/userinfo,
 * 4. keep the token encrypted and refresh it when LinkedIn issued a refresh token.
 *
 * Headline and current position are not in the userinfo response. The app asks the user once.
 */
class LinkedInAuthManager(
    private val api: LinkedInApiClient,
    private val settings: SettingsRepository,
    private val tokens: TokenRepository,
) {
    /** Returns the URL to open in the browser, or throws if the app credentials are missing. */
    fun beginAuthorization(): String {
        val config = settings.linkedInConfig()
        if (!config.isComplete) throw LinkedInException.NotConfigured
        val state = LinkedInOAuth.newState()
        // Persisted, because Android may kill the app while the browser is in front.
        settings.setPendingOAuthState(state)
        return LinkedInOAuth.authorizationUrl(config, state)
    }

    suspend fun completeAuthorization(callbackUri: String): AuthResult {
        val expectedState = settings.takePendingOAuthState()
        return when (val callback = LinkedInOAuth.parseCallback(callbackUri)) {
            is LinkedInOAuth.Callback.Cancelled -> AuthResult.Failed(AuthFailure.CANCELLED)
            is LinkedInOAuth.Callback.Failure -> AuthResult.Failed(
                failure = AuthFailure.SERVER,
                detail = callback.description.ifBlank { callback.error },
            )
            is LinkedInOAuth.Callback.Success -> {
                if (expectedState == null || callback.state != expectedState) {
                    AuthResult.Failed(AuthFailure.STATE_MISMATCH)
                } else {
                    exchangeAndSave(callback.code)
                }
            }
        }
    }

    private suspend fun exchangeAndSave(code: String): AuthResult = try {
        val token = api.exchangeCode(settings.linkedInConfig(), code)
        val user = api.userInfo(token.accessToken)
        tokens.save(token)
        settings.setLinkedInSession(user, token)
        AuthResult.Success(user)
    } catch (error: LinkedInException) {
        error.toAuthResult()
    }

    /**
     * A token for the LinkedIn API, refreshed when needed. Returns null when there is no
     * usable token (connect again). Network failures fall back to a still-valid token.
     */
    suspend fun validAccessToken(now: Long = System.currentTimeMillis()): String? {
        val token = tokens.load() ?: return null
        if (!TokenPolicy.needsRefresh(token.expiresAtMillis, now)) return token.accessToken
        val refresh = token.refreshToken
        val config = settings.linkedInConfig()
        if (refresh != null && config.isComplete) {
            try {
                val refreshed = api.refresh(config, refresh)
                tokens.save(refreshed)
                settings.markLinkedInToken(refreshed)
                return refreshed.accessToken
            } catch (error: LinkedInException.Unauthorized) {
                tokens.clear()
                settings.clearLinkedInSession()
                return null
            } catch (error: LinkedInException) {
                if (!TokenPolicy.isExpired(token.expiresAtMillis, now)) return token.accessToken
                throw error
            }
        }
        if (TokenPolicy.isExpired(token.expiresAtMillis, now)) {
            tokens.clear()
            settings.clearLinkedInSession()
            return null
        }
        return token.accessToken
    }

    fun disconnect() {
        tokens.clear()
        settings.clearLinkedInSession()
    }

    private fun LinkedInException.toAuthResult(): AuthResult.Failed = when (this) {
        LinkedInException.NotConfigured -> AuthResult.Failed(AuthFailure.NOT_CONFIGURED)
        LinkedInException.Unauthorized -> AuthResult.Failed(AuthFailure.UNAUTHORIZED)
        is LinkedInException.RateLimited -> AuthResult.Failed(
            AuthFailure.RATE_LIMITED,
            retryAfterSeconds = retryAfterSeconds,
        )
        LinkedInException.Network -> AuthResult.Failed(AuthFailure.NETWORK)
        LinkedInException.Timeout -> AuthResult.Failed(AuthFailure.TIMEOUT)
        is LinkedInException.Server -> AuthResult.Failed(AuthFailure.SERVER, detail = "HTTP $status")
        is LinkedInException.BadResponse -> AuthResult.Failed(AuthFailure.SERVER, detail = detail)
    }
}
