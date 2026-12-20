package app.linkedinagent.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Optional password protection for backup files. PBKDF2-HMAC-SHA256 derives the key and
 * AES-256-GCM encrypts the backup JSON. The password is never stored.
 */
object BackupCrypto {

    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val PREFIX_VERSION = 3

    fun encrypt(plainJson: String, password: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))
        val encoder = Base64.getEncoder()
        return buildJsonObject {
            put("app", "linkedin-agent-android")
            put("format", PREFIX_VERSION)
            put("encrypted", buildJsonObject {
                put("version", 1)
                put("salt", encoder.encodeToString(salt))
                put("iv", encoder.encodeToString(iv))
                put("data", encoder.encodeToString(encrypted))
            })
        }.toString()
    }

    fun isEncrypted(raw: String): Boolean = runCatching {
        val obj = Json.parseToJsonElement(raw).jsonObject
        obj["encrypted"] is JsonObject
    }.getOrDefault(false)

    /** Returns the plain backup JSON, or throws [IllegalArgumentException] on a wrong password. */
    fun decrypt(raw: String, password: String): String {
        val root = runCatching { Json.parseToJsonElement(raw).jsonObject }
            .getOrElse { throw IllegalArgumentException("not valid JSON") }
        val encrypted = root["encrypted"] as? JsonObject
            ?: throw IllegalArgumentException("backup is not encrypted")
        if (password.isBlank()) throw IllegalArgumentException("password is required")
        return runCatching {
            val decoder = Base64.getDecoder()
            val salt = decoder.decode((encrypted["salt"] as? JsonPrimitive)?.contentOrNull.orEmpty())
            val iv = decoder.decode((encrypted["iv"] as? JsonPrimitive)?.contentOrNull.orEmpty())
            val data = decoder.decode((encrypted["data"] as? JsonPrimitive)?.contentOrNull.orEmpty())
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        }.getOrElse { throw IllegalArgumentException("wrong password or damaged backup") }
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }
}
