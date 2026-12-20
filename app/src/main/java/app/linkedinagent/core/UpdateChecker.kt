package app.linkedinagent.core

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Checks GitHub releases for a newer version of the app. */
object UpdateChecker {

    private const val ENDPOINT =
        "https://api.github.com/repos/meysam8498/linkedin-agent-android/releases/latest"

    /** Returns the latest release tag (e.g. "v1.1.0") or null on failure. */
    fun latestTag(): String? = runCatching {
        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        connection.inputStream.bufferedReader().use { reader ->
            JSONObject(reader.readText()).optString("tag_name").takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    /** True when [latest] is newer than [current] by a simple version compare. */
    fun isNewer(current: String, latest: String): Boolean {
        val c = versionNumbers(current)
        val l = versionNumbers(latest)
        val n = maxOf(c.size, l.size)
        for (i in 0 until n) {
            val cv = c.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (lv != cv) return lv > cv
        }
        return false
    }

    private fun versionNumbers(tag: String): List<Int> =
        tag.trim().trimStart('v', 'V').split('.')
            .mapNotNull { it.filter { ch -> ch.isDigit() }.toIntOrNull() }
}