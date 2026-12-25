package app.aurora.launcher.core.data.repository

import app.aurora.launcher.core.common.SystemResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoEngineTest {

    private val sampleJson = """{"schemaVersion":1,"exportedAtEpochMs":1760000000000,"gridColumns":4,"gridRows":6,"dockSlots":4,"pages":[],"dockItems":[]}"""
    private val passphrase = "super-secret-enterprise-passphrase"

    @Test
    fun `isEncrypted returns true for encrypted envelope and false for plaintext`() {
        assertFalse(BackupCryptoEngine.isEncrypted(sampleJson))
        assertFalse(BackupCryptoEngine.isEncrypted("{invalid json"))
        assertFalse(BackupCryptoEngine.isEncrypted(""))

        val encrypted = BackupCryptoEngine.encrypt(sampleJson, passphrase.toCharArray())
        assertTrue(BackupCryptoEngine.isEncrypted(encrypted))
    }

    @Test
    fun `encrypt and decrypt roundtrip restores original plaintext`() {
        val encrypted = BackupCryptoEngine.encrypt(sampleJson, passphrase.toCharArray())
        assertTrue(encrypted.contains("auroraBackupEncrypted"))
        assertTrue(encrypted.contains("salt"))
        assertTrue(encrypted.contains("iv"))
        assertTrue(encrypted.contains("ciphertext"))

        val decryptResult = BackupCryptoEngine.decrypt(encrypted, passphrase.toCharArray())
        assertTrue(decryptResult is SystemResult.Success)
        val decryptedText = (decryptResult as SystemResult.Success).data
        assertEquals(sampleJson, decryptedText)
    }

    @Test
    fun `decrypt with incorrect passphrase returns Failure without crashing`() {
        val encrypted = BackupCryptoEngine.encrypt(sampleJson, passphrase.toCharArray())
        val wrongPassResult = BackupCryptoEngine.decrypt(encrypted, "wrong-password".toCharArray())
        assertTrue(wrongPassResult is SystemResult.Failure)
    }

    @Test
    fun `decrypt with corrupted ciphertext returns Failure`() {
        val encrypted = BackupCryptoEngine.encrypt(sampleJson, passphrase.toCharArray())
        val corrupted = encrypted.replace("ciphertext\":\"", "ciphertext\":\"corrupted_data_")
        val result = BackupCryptoEngine.decrypt(corrupted, passphrase.toCharArray())
        assertTrue(result is SystemResult.Failure)
    }

    @Test
    fun `decrypt rejects malicious or out-of-bounds PBKDF2 iterations and invalid versions`() {
        val encrypted = BackupCryptoEngine.encrypt(sampleJson, passphrase.toCharArray())
        
        // Excessive iterations (DoS attack protection)
        val excessiveIterations = encrypted.replace("\"iterations\":120000", "\"iterations\":1000000")
        val resExcessive = BackupCryptoEngine.decrypt(excessiveIterations, passphrase.toCharArray())
        assertTrue(resExcessive is SystemResult.Failure)

        // Weak iterations (< 100,000 downgrade protection)
        val weakIterations = encrypted.replace("\"iterations\":120000", "\"iterations\":10000")
        val resWeak = BackupCryptoEngine.decrypt(weakIterations, passphrase.toCharArray())
        assertTrue(resWeak is SystemResult.Failure)

        val veryWeakIterations = encrypted.replace("\"iterations\":120000", "\"iterations\":500")
        val resVeryWeak = BackupCryptoEngine.decrypt(veryWeakIterations, passphrase.toCharArray())
        assertTrue(resVeryWeak is SystemResult.Failure)

        // Unsupported version
        val badVersion = encrypted.replace("\"version\":1", "\"version\":99")
        val resVersion = BackupCryptoEngine.decrypt(badVersion, passphrase.toCharArray())
        assertTrue(resVersion is SystemResult.Failure)
    }

    @Test
    fun `decrypt enforces 7 MB envelope cap, pre-decode Base64 caps, and rejects deeply nested JSON`() {
        val over7Mb = "a".repeat(BackupCryptoEngine.MAX_ENVELOPE_BYTES + 64)
        assertFalse(BackupCryptoEngine.isEncrypted(over7Mb))
        val pass1 = passphrase.toCharArray()
        val over7MbRes = BackupCryptoEngine.decrypt(over7Mb, pass1)
        assertTrue(over7MbRes is SystemResult.Failure)
        assertTrue(pass1.all { it == '\u0000' })

        val deepNested = "{".repeat(200) + "\"auroraBackupEncrypted\":true" + "}".repeat(200)
        assertFalse(BackupCryptoEngine.isEncrypted(deepNested))
        assertTrue(BackupCryptoEngine.decrypt(deepNested, passphrase.toCharArray()) is SystemResult.Failure)

        val oversizedSalt = """{"auroraBackupEncrypted":true,"salt":"${"A".repeat(256)}","iv":"AAAAAAAAAAAAAAAA","ciphertext":"AAAA","iterations":120000,"version":1}"""
        assertTrue(BackupCryptoEngine.decrypt(oversizedSalt, passphrase.toCharArray()) is SystemResult.Failure)
    }

    @Test
    fun `encrypt and decrypt round-trips payload near 5 MB plaintext whose Base64 envelope exceeds 5 MB`() {
        val near5MbPlaintext = "{\"pad\":\"" + "x".repeat(4_600_000) + "\"}"
        assertTrue(near5MbPlaintext.length < BackupCryptoEngine.MAX_PLAINTEXT_BYTES)
        val encrypted = BackupCryptoEngine.encrypt(near5MbPlaintext, passphrase.toCharArray())
        assertTrue("Base64 envelope should exceed 5 MB", encrypted.length > BackupCryptoEngine.MAX_PLAINTEXT_BYTES)
        assertTrue("Base64 envelope must stay within 7 MB cap", encrypted.length <= BackupCryptoEngine.MAX_ENVELOPE_BYTES)
        val decrypted = BackupCryptoEngine.decrypt(encrypted, passphrase.toCharArray())
        assertTrue(decrypted is SystemResult.Success)
        assertEquals(near5MbPlaintext, (decrypted as SystemResult.Success).data)
    }

    @Test
    fun `encrypt and decrypt zero supplied passphrase char arrays`() {
        val encryptPass = passphrase.toCharArray()
        val encrypted = BackupCryptoEngine.encrypt(sampleJson, encryptPass)
        assertTrue(encryptPass.all { it == '\u0000' })

        val decryptPass = passphrase.toCharArray()
        assertTrue(BackupCryptoEngine.decrypt(encrypted, decryptPass) is SystemResult.Success)
        assertTrue(decryptPass.all { it == '\u0000' })

        val wrongPass = "wrong-password".toCharArray()
        assertTrue(BackupCryptoEngine.decrypt(encrypted, wrongPass) is SystemResult.Failure)
        assertTrue(wrongPass.all { it == '\u0000' })
    }
}
