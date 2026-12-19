package app.linkedinagent

import app.linkedinagent.linkedin.LinkedInConfig
import app.linkedinagent.linkedin.LinkedInOAuth
import app.linkedinagent.linkedin.RetryPolicyTestHook
import app.linkedinagent.linkedin.TokenPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkedInOAuthTest {

    private val config = LinkedInConfig(
        clientId = "my-client",
        clientSecret = "secret",
        redirectUri = "https://example.com/oauth/callback",
    )

    @Test
    fun `authorization url has the official endpoint and scopes`() {
        val url = LinkedInOAuth.authorizationUrl(config, "state-123")
        assertTrue(url.startsWith("https://www.linkedin.com/oauth/v2/authorization?"))
        assertTrue(url.contains("response_type=code"))
        assertTrue(url.contains("client_id=my-client"))
        assertTrue(url.contains("state=state-123"))
        assertTrue(url.contains("scope=openid%20profile%20email"))
        assertTrue(url.contains("redirect_uri=https%3A%2F%2Fexample.com%2Foauth%2Fcallback"))
        assertFalse(url.contains("secret"))
    }

    @Test
    fun `callback carries code and state`() {
        val parsed = LinkedInOAuth.parseCallback("linkedinagent://oauth?code=abc123&state=state-123")
        assertTrue(parsed is LinkedInOAuth.Callback.Success)
        parsed as LinkedInOAuth.Callback.Success
        assertEquals("abc123", parsed.code)
        assertEquals("state-123", parsed.state)
    }

    @Test
    fun `access denied is treated as a cancel`() {
        val parsed = LinkedInOAuth.parseCallback("linkedinagent://oauth?error=access_denied")
        assertEquals(LinkedInOAuth.Callback.Cancelled, parsed)
    }

    @Test
    fun `a real error keeps its description`() {
        val parsed = LinkedInOAuth.parseCallback(
            "linkedinagent://oauth?error=invalid_request&error_description=Missing%20scope",
        )
        assertTrue(parsed is LinkedInOAuth.Callback.Failure)
        parsed as LinkedInOAuth.Callback.Failure
        assertEquals("invalid_request", parsed.error)
        assertEquals("Missing scope", parsed.description)
        assertFalse(parsed.error.isBlank())
    }

    @Test
    fun `a callback without a query is a cancel`() {
        assertEquals(LinkedInOAuth.Callback.Cancelled, LinkedInOAuth.parseCallback("linkedinagent://oauth"))
    }

    @Test
    fun `token expiry uses the server value and refreshes early`() {
        val now = 1_000_000L
        assertEquals(now + 60_000L, TokenPolicy.expiryFrom(now, 60))
        assertTrue(TokenPolicy.needsRefresh(now + 4 * 60 * 1000, now))
        assertFalse(TokenPolicy.needsRefresh(now + 30 * 60 * 1000, now))
        assertTrue(TokenPolicy.isExpired(now, now))
        assertFalse(TokenPolicy.isExpired(now + 1, now))
    }

    @Test
    fun `retry waits for the server but never forever`() {
        assertEquals(3_000L, RetryPolicyTestHook.delayMillis(0, 3))
        assertEquals(15_000L, RetryPolicyTestHook.delayMillis(3, 120))
        assertTrue(RetryPolicyTestHook.shouldRetry(429))
        assertTrue(RetryPolicyTestHook.shouldRetry(503))
        assertFalse(RetryPolicyTestHook.shouldRetry(400))
        assertEquals(5, RetryPolicyTestHook.retryAfterSeconds(" 5 "))
        assertEquals(null, RetryPolicyTestHook.retryAfterSeconds("soon"))
    }
}
