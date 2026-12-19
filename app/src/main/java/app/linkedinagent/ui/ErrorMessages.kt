package app.linkedinagent.ui

import android.content.Context
import app.linkedinagent.R
import app.linkedinagent.net.LlmException

object ErrorMessages {

    fun llm(context: Context, error: Throwable): String = when (error) {
        LlmException.NoKey -> context.getString(R.string.error_no_key)
        LlmException.Unauthorized -> context.getString(R.string.error_bad_key)
        LlmException.BadUrl -> context.getString(R.string.error_bad_url)
        is LlmException.RateLimited -> context.getString(R.string.error_rate_limited, error.retryAfterSeconds)
        is LlmException.Server -> context.getString(R.string.error_server, error.status)
        LlmException.Network -> context.getString(R.string.error_network)
        LlmException.Timeout -> context.getString(R.string.error_timeout)
        is LlmException.BadResponse -> context.getString(R.string.error_bad_response)
        else -> context.getString(R.string.error_unknown, error.message.orEmpty())
    }
}
