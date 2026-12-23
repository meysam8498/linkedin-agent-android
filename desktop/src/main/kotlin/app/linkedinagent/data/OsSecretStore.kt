package app.linkedinagent.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * Picks the safest secret store for this operating system:
 * - Windows: the user's DPAPI key (Windows Data Protection), through PowerShell.
 * - Linux: libsecret (secret-tool); macOS: Keychain (security).
 * - Anything else, or when the tool is missing: the plain file with owner-only permissions.
 */
object SecretStores {
    fun create(file: File): SecretStore = when {
        DpapiSecretStore.isAvailable() -> DpapiSecretStore(file)
        CliSecretStore.isAvailable() -> CliSecretStore(file)
        else -> FileSecretStore(file)
    }
}

/**
 * Encrypts the whole secrets file with Windows DPAPI for the current Windows user.
 * Another Windows user or another computer cannot read the file.
 */
class DpapiSecretStore(private val file: File) : SecretStore {

    private val values: MutableMap<String, String> = load()

    override fun put(key: String, value: String) {
        values[key] = value
        save()
    }

    override fun get(key: String): String? = values[key]

    override fun remove(key: String) {
        if (values.remove(key) != null) save()
    }

    private fun load(): MutableMap<String, String> {
        val raw = runCatching { file.readText() }.getOrNull() ?: return mutableMapOf()
        val json = runCatching {
            val root = Json.parseToJsonElement(raw) as JsonObject
            val encrypted = (root["dpapi"] as? JsonPrimitive)?.contentOrNull
            if (encrypted != null) {
                unprotect(encrypted)
            } else {
                raw
            }
        }.getOrNull() ?: return mutableMapOf()
        return runCatching {
            (Json.parseToJsonElement(json) as JsonObject).entries
                .mapNotNull { (key, value) -> (value as? JsonPrimitive)?.contentOrNull?.let { key to it } }
                .toMap()
                .toMutableMap()
        }.getOrDefault(mutableMapOf())
    }

    private fun save() {
        file.parentFile?.mkdirs()
        val plain = buildJsonObject {
            for ((key, value) in values) put(key, value)
        }.toString()
        val content = runCatching { protect(plain) }
            .fold(
                onSuccess = { buildJsonObject { put("dpapi", it) }.toString() },
                onFailure = { plain },
            )
        file.writeText(content)
        runCatching {
            Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("rw-------"))
        }
    }

    companion object {
        private val available: Boolean by lazy { detectWindows() }

        fun isAvailable(): Boolean = available

        private fun detectWindows(): Boolean {
            if (!System.getProperty("os.name").orEmpty().contains("Windows", ignoreCase = true)) return false
            return runCatching {
                val process = ProcessBuilder(
                    "powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
                    "Add-Type -AssemblyName System.Security; Write-Output ok",
                ).redirectErrorStream(true).start()
                val ok = process.waitFor(15, TimeUnit.SECONDS) && process.exitValue() == 0
                process.destroy()
                ok
            }.getOrDefault(false)
        }

        private fun protect(plain: String): String = runPowerShell(
            "\$ErrorActionPreference='Stop';Add-Type -AssemblyName System.Security;" +
                "\$v=[Console]::In.ReadToEnd().Trim();" +
                "[Convert]::ToBase64String([System.Security.Cryptography.ProtectedData]::Protect(" +
                "[Convert]::FromBase64String(\$v),\$null,[System.Security.Cryptography.DataProtectionScope]::CurrentUser))",
            Base64.getEncoder().encodeToString(plain.toByteArray(StandardCharsets.UTF_8)),
        )

        private fun unprotect(encrypted: String): String {
            val base64 = runPowerShell(
                "\$ErrorActionPreference='Stop';Add-Type -AssemblyName System.Security;" +
                    "\$v=[Console]::In.ReadToEnd().Trim();" +
                    "[Convert]::ToBase64String([System.Security.Cryptography.ProtectedData]::Unprotect(" +
                    "[Convert]::FromBase64String(\$v),\$null,[System.Security.Cryptography.DataProtectionScope]::CurrentUser))",
                encrypted,
            )
            return String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8)
        }

        private fun runPowerShell(script: String, input: String): String {
            val process = ProcessBuilder(
                "powershell.exe", "-NoProfile", "-NonInteractive", "-Command", script,
            ).redirectErrorStream(true).start()
            process.outputStream.use { it.write(input.toByteArray(StandardCharsets.UTF_8)) }
            val output = process.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }.trim()
            if (!process.waitFor(20, TimeUnit.SECONDS)) {
                process.destroy()
                error("DPAPI call timed out")
            }
            if (process.exitValue() != 0 || output.isEmpty()) {
                error("DPAPI call failed: ${output.take(200)}")
            }
            return output.lineSequence().last().trim()
        }
    }
}

/**
 * Uses the operating system keychain through its command line tool:
 * `secret-tool` on Linux, `security` on macOS. Each key is a separate keychain item.
 * Old values in the plain file are moved to the keychain on first use.
 */
class CliSecretStore(private val file: File) : SecretStore {

    private val mac = System.getProperty("os.name").orEmpty().contains("Mac", ignoreCase = true)
    private val cache = mutableMapOf<String, String?>()

    init {
        migrateLegacy()
    }

    override fun put(key: String, value: String) {
        cache[key] = value
        if (mac) {
            run("security", "add-generic-password", "-U", "-s", SERVICE, "-a", key, "-w", value)
        } else {
            run("secret-tool", "store", "--label=LinkedIn Agent", "service", SERVICE, "key", key, value, input = value)
        }
    }

    override fun get(key: String): String? {
        if (cache.containsKey(key)) return cache[key]
        val value = runCatching {
            if (mac) {
                run("security", "find-generic-password", "-s", SERVICE, "-a", key, "-w")
            } else {
                run("secret-tool", "lookup", "service", SERVICE, "key", key)
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
        cache[key] = value
        return value
    }

    override fun remove(key: String) {
        cache[key] = null
        runCatching {
            if (mac) {
                run("security", "delete-generic-password", "-s", SERVICE, "-a", key)
            } else {
                run("secret-tool", "clear", "service", SERVICE, "key", key)
            }
        }
    }

    private fun migrateLegacy() {
        val legacy = runCatching { file.readText() }.getOrNull() ?: return
        val values = runCatching {
            (Json.parseToJsonElement(legacy) as JsonObject).entries
                .mapNotNull { (key, value) -> (value as? JsonPrimitive)?.contentOrNull?.let { key to it } }
        }.getOrNull() ?: return
        val moved = runCatching {
            for ((key, value) in values) put(key, value)
            true
        }.getOrDefault(false)
        if (moved) runCatching { file.delete() }
    }

    private fun run(vararg command: String, input: String? = null): String {
        val process = ProcessBuilder(*command).redirectErrorStream(false).start()
        process.outputStream.use { stream -> if (input != null) stream.write(input.toByteArray(StandardCharsets.UTF_8)) }
        val output = process.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }.trim()
        process.errorStream.close()
        if (!process.waitFor(15, TimeUnit.SECONDS)) {
            process.destroy()
            error("${command.first()} timed out")
        }
        if (process.exitValue() != 0) error("${command.first()} failed")
        return output
    }

    companion object {
        private const val SERVICE = "linkedin-agent"

        fun isAvailable(): Boolean {
            val os = System.getProperty("os.name").orEmpty()
            val binary = when {
                os.contains("Mac", ignoreCase = true) -> "security"
                os.contains("Linux", ignoreCase = true) -> "secret-tool"
                else -> return false
            }
            return runCatching {
                val process = ProcessBuilder("sh", "-c", "command -v $binary").redirectErrorStream(true).start()
                val ok = process.waitFor(10, TimeUnit.SECONDS) && process.exitValue() == 0
                process.destroy()
                ok
            }.getOrDefault(false)
        }
    }
}
