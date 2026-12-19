package app.linkedinagent.core

/**
 * Reads the repo files bundled in the APK's Java resources (app/src/main/resources).
 * The Gradle unit tests read the same files, so behaviour and test data stay in one place.
 */
object RepoAssets {
    fun read(path: String): String {
        val stream = RepoAssets::class.java.classLoader?.getResourceAsStream(path)
            ?: error("Bundled repo file not found: $path")
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    fun skillMarkdown(skillDir: String): String = read("skills/$skillDir/SKILL.md")

    fun voiceTemplate(): String = read("skills/li-post/voice-template.md")

    fun humanizerSkill(): String = read("skills/li-human/SKILL.md")

    fun repoLicense(): String = read("LICENSE-linkedin-agent-skill.txt")
}
