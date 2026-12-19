package app.linkedinagent.linkedin

/**
 * The LinkedIn developer app credentials. The client secret is entered by the user and stored
 * encrypted; it is never compiled into the APK.
 *
 * Scopes are the only ones LinkedIn offers to a self-serve app for this job:
 * openid, profile, email (Sign In with LinkedIn using OpenID Connect).
 * The repo never posts for the user, so w_member_social is not requested.
 */
data class LinkedInConfig(
    val clientId: String,
    val clientSecret: String,
    val redirectUri: String,
) {
    val isComplete: Boolean
        get() = clientId.isNotBlank() && clientSecret.isNotBlank() && redirectUri.isNotBlank()

    companion object {
        const val AUTHORIZATION_URL = "https://www.linkedin.com/oauth/v2/authorization"
        const val TOKEN_URL = "https://www.linkedin.com/oauth/v2/accessToken"
        const val USERINFO_URL = "https://api.linkedin.com/v2/userinfo"
        const val SCOPE = "openid profile email"
    }
}

data class LinkedInUser(
    val subject: String,
    val name: String,
    val email: String,
    val picture: String,
)

data class LinkedInToken(
    val accessToken: String,
    val refreshToken: String?,
    val expiresAtMillis: Long,
    val scope: String,
)

/** Expiry rules kept pure so the unit tests cover refresh and expiry handling. */
object TokenPolicy {
    const val REFRESH_SKEW_MILLIS = 5 * 60 * 1000L

    fun expiryFrom(nowMillis: Long, expiresInSeconds: Long): Long =
        nowMillis + expiresInSeconds.coerceAtLeast(0) * 1000L

    fun isExpired(expiresAtMillis: Long, nowMillis: Long): Boolean = nowMillis >= expiresAtMillis

    fun needsRefresh(
        expiresAtMillis: Long,
        nowMillis: Long,
        skewMillis: Long = REFRESH_SKEW_MILLIS,
    ): Boolean = expiresAtMillis - nowMillis <= skewMillis
}
