package app.linkedinagent.workflow

/**
 * Everything the repo's skills read from the user's files (voice.md, log.md), plus the
 * headline and current position that shape tone, topics, targeting and wording.
 */
data class UserContext(
    val name: String = "",
    val headline: String = "",
    val position: String = "",
    val voiceMarkdown: String = "",
    val contentLanguage: String = "English",
    val recentLog: String = "",
) {
    val hasProfileContext: Boolean
        get() = headline.isNotBlank() || position.isNotBlank()

    fun oneLine(): String = listOf(headline, position).filter { it.isNotBlank() }.joinToString(" · ")
}
