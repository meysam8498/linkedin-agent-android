package app.linkedinagent

import app.linkedinagent.data.BackupCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoTest {

    @Test
    fun `encrypted backup round trips`() {
        val plain = """{"app":"linkedin-agent-android","format":2,"name":"Sam"}"""
        val encrypted = BackupCrypto.encrypt(plain, "correct horse")
        assertTrue(BackupCrypto.isEncrypted(encrypted))
        assertFalse(encrypted.contains("Sam"))
        assertEquals(plain, BackupCrypto.decrypt(encrypted, "correct horse"))
    }

    @Test
    fun `wrong password fails clearly`() {
        val encrypted = BackupCrypto.encrypt("""{"app":"linkedin-agent-android"}""", "right")
        val error = assertThrows(IllegalArgumentException::class.java) {
            BackupCrypto.decrypt(encrypted, "wrong")
        }
        assertTrue(error.message.orEmpty().contains("wrong password"))
    }

    @Test
    fun `plain backup is not treated as encrypted`() {
        assertFalse(BackupCrypto.isEncrypted("""{"app":"linkedin-agent-android","format":2}"""))
    }
}
