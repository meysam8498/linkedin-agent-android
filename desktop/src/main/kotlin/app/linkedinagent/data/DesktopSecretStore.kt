package app.linkedinagent.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions

/** Small key/value store for secrets. On Android the Keystore class is used; this is the desktop one. */
interface SecretStore {
    fun put(key: String, value: String)
    fun get(key: String): String?
    fun remove(key: String)
}

/**
 * Desktop secret store: a JSON file with owner-only permissions where the OS supports it.
 * It is not hardware encrypted like the Android Keystore. Keep the data folder private.
 */
class FileSecretStore(private val file: File) : SecretStore {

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
        return runCatching {
            (Json.parseToJsonElement(raw) as JsonObject).entries
                .mapNotNull { (key, value) -> (value as? JsonPrimitive)?.contentOrNull?.let { key to it } }
                .toMap()
                .toMutableMap()
        }.getOrDefault(mutableMapOf())
    }

    private fun save() {
        file.parentFile?.mkdirs()
        file.writeText(
            buildJsonObject {
                for ((key, value) in values) put(key, value)
            }.toString(),
        )
        runCatching {
            Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("rw-------"))
        }
    }
}
