package app.linkedinagent.net

/**
 * Shared retry rule for the LLM and LinkedIn clients. Pure functions so the unit tests
 * can check the behaviour without a network.
 */
object RetryPolicy {
    /** Two retries: the first request plus two more. */
    const val MAX_RETRIES = 2

    /** The server's Retry-After wins, capped so the UI never waits forever. */
    fun delayMillis(attempt: Int, retryAfterSeconds: Int?, capMillis: Long = 15_000): Long {
        val server = retryAfterSeconds?.coerceAtLeast(0)?.times(1000L)
        val fallback = 1_000L shl attempt.coerceIn(0, 5)
        return (server ?: fallback).coerceIn(0L, capMillis)
    }

    fun shouldRetry(status: Int): Boolean = status == 429 || status in 500..599

    fun retryAfterSeconds(header: String?): Int? = header?.trim()?.toIntOrNull()?.takeIf { it >= 0 }
}
