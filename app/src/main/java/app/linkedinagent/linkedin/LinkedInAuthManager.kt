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

/** Real state of the saved LinkedIn session, checked against the stored token and its expiry. */
sealed interface LinkedInSession {
    data object NotConnected : LinkedInSession
    data class Valid(
        val expiresAtMillis: Long,
        val refreshed: Boolean,
        val refreshable: Boolean,
    ) : LinkedInSession
    /** A refresh was tried but failed; [expired] is true when the old token can no longer be used. */
    data class RefreshFailed(val expired: Boolean) : LinkedInSession
    /** The token was rejected or has expired with no way to refresh it. The user must connect again. */
    data class NeedsReconnect(val reason: String) : LinkedInSession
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
    /** Returns the URL to open in a browser, or throws if the app credentials are missing. */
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

    /** Checks the saved session, refreshes the token when it is near expiry, and reports the truth. */
    suspend fun checkSession(now: Long = System.currentTimeMillis()): LinkedInSession =
        resolveToken(now).first

    /**
     * A token for the LinkedIn API, refreshed when needed. Returns null when there is no
     * usable token (connect again). Network failures fall back to a still-valid token.
     */
    suspend fun validAccessToken(now: Long = System.currentTimeMillis()): String? =
        resolveToken(now).second

    private suspend fun resolveToken(
        now: Long,
    ): Pair<LinkedInSession, String?> {
        val token = tokens.load()
        if (token == null) {
            if (settings.settings.value.isLinkedInConnected) settings.clearLinkedInSession()
            return LinkedInSession.NotConnected to null
        }
        val refreshable = token.refreshToken != null
        if (!TokenPolicy.needsRefresh(token.expiresAtMillis, now)) {
            return LinkedInSession.Valid(token.expiresAtMillis, refreshed = false, refreshable = refreshable) to
                token.accessToken
        }
        val refresh = token.refreshToken
        val config = settings.linkedInConfig()
        if (refresh != null && config.isComplete) {
            return try {
                val refreshed = api.refresh(config, refresh)
                tokens.save(refreshed)
                settings.markLinkedInToken(refreshed)
                LinkedInSession.Valid(
                    expiresAtMillis = refreshed.expiresAtMillis,
                    refreshed = true,
                    refreshable = refreshed.refreshToken != null,
                ) to refreshed.accessToken
            } catch (error: LinkedInException.Unauthorized) {
                tokens.clear()
                settings.clearLinkedInSession()
                LinkedInSession.NeedsReconnect("rejected") to null
            } catch (error: LinkedInException) {
                if (TokenPolicy.isExpired(token.expiresAtMillis, now)) {
                    // Keep the stored token so the user can try again when the network is back.
                    LinkedInSession.RefreshFailed(expired = true) to null
                } else {
                    LinkedInSession.Valid(
                        expiresAtMillis = token.expiresAtMillis,
                        refreshed = false,
                        refreshable = true,
                    ) to token.accessToken
                }
            }
        }
        if (TokenPolicy.isExpired(token.expiresAtMillis, now)) {
            tokens.clear()
            settings.clearLinkedInSession()
            return LinkedInSession.NeedsReconnect("expired") to null
        }
        return LinkedInSession.Valid(token.expiresAtMillis, refreshed = false, refreshable = false) to
            token.accessToken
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
