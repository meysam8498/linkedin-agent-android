package app.linkedinagent.linkedin

import app.linkedinagent.net.RetryPolicy

/** Thin test alias so the OAuth tests can check the shared retry rule. */
object RetryPolicyTestHook {
    fun delayMillis(attempt: Int, retryAfter: Int?): Long = RetryPolicy.delayMillis(attempt, retryAfter)
    fun shouldRetry(status: Int): Boolean = RetryPolicy.shouldRetry(status)
    fun retryAfterSeconds(header: String?): Int? = RetryPolicy.retryAfterSeconds(header)
}
