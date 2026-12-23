package app.linkedinagent.core

import android.content.Context
import app.linkedinagent.data.SettingsRepository
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.UUID

/**
 * Opt-in upload of a crash report to a Sentry-compatible endpoint. The user enters a DSN in
 * Settings. Nothing is sent while the option is off or the DSN is empty.
 */
object CrashUploader {

    data class Request(val endpoint: String, val authHeader: String, val envelope: String)

    /** Builds the Sentry envelope from a DSN such as https://publickey@host/42. */
    fun buildRequest(dsn: String, crashText: String, now: Long = System.currentTimeMillis()): Request? {
        val parsed = parseDsn(dsn) ?: return null
        val eventId = UUID.randomUUID().toString().replace("-", "")
        val timestamp = now / 1000.0
        val event = buildJsonObject {
            put("event_id", eventId)
            put("timestamp", timestamp)
            put("platform", "android")
            put("level", "fatal")
            put("logger", "linkedin-agent")
            put("message", buildJsonObject { put("formatted", crashText.lineSequence().firstOrNull().orEmpty().take(200)) })
            put("extra", buildJsonObject { put("crash_log", crashText.take(16_000)) })
        }
        val envelope = buildString {
            appendLine(buildJsonObject { put("event_id", eventId) }.toString())
            appendLine("""{"type":"event","content_type":"application/json"}""")
            appendLine(Json.encodeToString(JsonObject.serializer(), event))
        }
        return Request(
            endpoint = parsed.endpoint,
            authHeader = "Sentry sentry_version=7, sentry_key=${parsed.key}, sentry_client=linkedin-agent/1.5.0",
            envelope = envelope,
        )
    }

    /** Sends the report on a background thread, for example when the user turns the option on. */
    fun uploadAsync(context: Context, crashText: String) {
        if (crashText.isBlank()) return
        val (enabled, dsn) = SettingsRepository.readCrashReporting(context)
        if (!enabled || dsn.isBlank()) return
        val request = buildRequest(dsn, crashText) ?: return
        Thread {
            try {
                send(request)
            } catch (_: Throwable) {
                // Best effort.
            }
        }.start()
    }

    /** Sends before the crash handler ends the process. Uses short timeouts. */
    fun uploadBlocking(context: Context, crashText: String) {
        if (crashText.isBlank()) return
        val (enabled, dsn) = SettingsRepository.readCrashReporting(context)
        if (!enabled || dsn.isBlank()) return
        val request = buildRequest(dsn, crashText) ?: return
        try {
            send(request)
        } catch (_: Throwable) {
            // Best effort before the process ends.
        }
    }

    private fun send(request: Request) {
        val connection = (URL(request.endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 5_000
            readTimeout = 5_000
            doOutput = true
            setRequestProperty("Content-Type", "application/x-sentry-envelope")
            setRequestProperty("X-Sentry-Auth", request.authHeader)
        }
        connection.outputStream.use { it.write(request.envelope.toByteArray(Charsets.UTF_8)) }
        connection.inputStream?.close()
        connection.disconnect()
    }

    private data class ParsedDsn(val endpoint: String, val key: String)

    private fun parseDsn(dsn: String): ParsedDsn? {
        val uri = runCatching { URI(dsn.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        val key = uri.userInfo?.substringBefore(':')?.takeIf { it.isNotBlank() } ?: return null
        if (scheme != "https" && scheme != "http") return null
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        val prefix = uri.path.orEmpty().trim('/').substringBeforeLast('/', "")
        val parts = uri.path.orEmpty().trim('/').split('/').filter { it.isNotBlank() }
        val projectId = parts.lastOrNull()?.takeIf { it.all(Char::isDigit) } ?: return null
        val basePath = if (prefix.isBlank()) "" else "/$prefix"
        val port = if (uri.port > 0) ":${uri.port}" else ""
        return ParsedDsn("$scheme://$host$port$basePath/api/$projectId/envelope/", key)
    }
}
