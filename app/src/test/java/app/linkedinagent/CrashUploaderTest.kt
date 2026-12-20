package app.linkedinagent

import app.linkedinagent.core.CrashUploader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashUploaderTest {

    @Test
    fun `builds sentry envelope from a dsn`() {
        val request = CrashUploader.buildRequest(
            dsn = "https://abc123@o1.ingest.sentry.io/42",
            crashText = "java.lang.IllegalStateException: boom\n\tat Example.run(Example.kt:1)",
            now = 1_700_000_000_000L,
        )
        assertNotNull(request)
        assertEquals("https://o1.ingest.sentry.io/api/42/envelope/", request!!.endpoint)
        assertTrue(request.authHeader.contains("sentry_key=abc123"))
        assertTrue(request.envelope.contains("\"platform\":\"android\""))
        assertTrue(request.envelope.contains("IllegalStateException: boom"))
        assertTrue(request.envelope.contains("\"type\":\"event\""))
    }

    @Test
    fun `keeps a path prefix for self-hosted sentry`() {
        val request = CrashUploader.buildRequest(
            dsn = "https://key@sentry.example.com/sentry/7",
            crashText = "crash",
        )
        assertEquals("https://sentry.example.com/sentry/api/7/envelope/", request?.endpoint)
    }

    @Test
    fun `rejects a malformed dsn`() {
        assertNull(CrashUploader.buildRequest("not a dsn", "crash"))
        assertNull(CrashUploader.buildRequest("https://example.com/42", "crash"))
        assertNull(CrashUploader.buildRequest("ftp://key@example.com/42", "crash"))
    }
}
