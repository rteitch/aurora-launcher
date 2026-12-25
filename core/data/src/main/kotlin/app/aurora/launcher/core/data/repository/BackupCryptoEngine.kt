package app.aurora.launcher.core.data.repository

import app.aurora.launcher.core.common.SystemResult
import app.aurora.launcher.core.data.backup.AuroraBackupPayload
import app.aurora.launcher.core.data.backup.BackupPayloadCodec
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class EncryptedBackupEnvelope(
    val auroraBackupEncrypted: Boolean = true,
    val salt: String,
    val iv: String,
    val ciphertext: String,
    val iterations: Int = BackupCryptoEngine.PBKDF2_ITERATIONS,
    val version: Int = 1,
)

object BackupCryptoEngine {
    const val PBKDF2_ITERATIONS = 120_000
    const val MIN_PBKDF2_ITERATIONS = 100_000
    const val MAX_PBKDF2_ITERATIONS = 500_000
    const val MAX_ENVELOPE_BYTES = AuroraBackupPayload.MAX_ENCRYPTED_ENVELOPE_BYTES
    const val MAX_PLAINTEXT_BYTES = AuroraBackupPayload.MAX_BACKUP_BYTES
    const val KEY_LENGTH_BITS = 256
    const val SALT_LENGTH_BYTES = 16
    const val IV_LENGTH_BYTES = 12
    const val TAG_LENGTH_BITS = 128
    private const val TAG_LENGTH_BYTES = TAG_LENGTH_BITS / 8
    private const val MAX_CIPHERTEXT_BYTES = MAX_PLAINTEXT_BYTES + TAG_LENGTH_BYTES
    private const val MAX_BASE64_CIPHERTEXT_CHARS = ((MAX_CIPHERTEXT_BYTES + 2) / 3) * 4
    private const val MAX_BASE64_SALT_CHARS = 128
    private const val MAX_BASE64_IV_CHARS = 64

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val secureRandom = SecureRandom()

    fun isEncrypted(rawJson: String): Boolean {
        if (rawJson.isEmpty() || rawJson.length > MAX_ENVELOPE_BYTES) return false
        if (!rawJson.contains("\"auroraBackupEncrypted\"")) return false
        if (BackupPayloadCodec.exceedsMaxNestingDepth(rawJson, maxDepth = 8)) return false
        return try {
            val envelope = json.decodeFromString<EncryptedBackupEnvelope>(rawJson)
            envelope.auroraBackupEncrypted
        } catch (_: StackOverflowError) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun encrypt(plainText: String, passphrase: CharArray): String {
        val salt = ByteArray(SALT_LENGTH_BYTES)
        secureRandom.nextBytes(salt)

        val iv = ByteArray(IV_LENGTH_BYTES)
        secureRandom.nextBytes(iv)

        val keySpec = PBEKeySpec(passphrase, salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val secretKeyBytes: ByteArray
        try {
            val keyFactory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            secretKeyBytes = keyFactory.generateSecret(keySpec).encoded
        } finally {
            keySpec.clearPassword()
            passphrase.fill('\u0000')
        }
        val secretKey = SecretKeySpec(secretKeyBytes, "AES")
        java.util.Arrays.fill(secretKeyBytes, 0.toByte())

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val gcmSpec = GCMParameterSpec(TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, gcmSpec)

        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

        val envelope = EncryptedBackupEnvelope(
            auroraBackupEncrypted = true,
            salt = Base64.getEncoder().encodeToString(salt),
            iv = Base64.getEncoder().encodeToString(iv),
            ciphertext = Base64.getEncoder().encodeToString(cipherBytes),
            iterations = PBKDF2_ITERATIONS,
            version = 1,
        )
        return json.encodeToString(envelope)
    }

    fun decrypt(encryptedJson: String, passphrase: CharArray): SystemResult<String> {
        return try {
            if (encryptedJson.isEmpty()) {
                return SystemResult.Failure("Backup file is empty")
            }
            if (encryptedJson.length > MAX_ENVELOPE_BYTES ||
                encryptedJson.toByteArray(Charsets.UTF_8).size > MAX_ENVELOPE_BYTES
            ) {
                return SystemResult.Failure("Encrypted backup envelope exceeds 7 MB security limit")
            }
            if (BackupPayloadCodec.exceedsMaxNestingDepth(encryptedJson, maxDepth = 8)) {
                return SystemResult.Failure("Invalid encrypted backup JSON nesting depth")
            }

            val envelope = json.decodeFromString<EncryptedBackupEnvelope>(encryptedJson)
            if (!envelope.auroraBackupEncrypted) {
                return SystemResult.Failure("Payload is not an encrypted backup envelope")
            }
            if (envelope.version != 1) {
                return SystemResult.Failure("Unsupported encrypted backup envelope version: ${envelope.version}")
            }
            if (envelope.iterations !in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) {
                return SystemResult.Failure("Unsupported PBKDF2 iteration count: ${envelope.iterations}")
            }

            if (envelope.salt.isEmpty() || envelope.salt.length > MAX_BASE64_SALT_CHARS) {
                return SystemResult.Failure("Invalid cryptographic salt length")
            }
            val salt = Base64.getDecoder().decode(envelope.salt)
            if (salt.size !in 16..64) {
                return SystemResult.Failure("Invalid cryptographic salt length: ${salt.size}")
            }

            if (envelope.iv.isEmpty() || envelope.iv.length > MAX_BASE64_IV_CHARS) {
                return SystemResult.Failure("Invalid cryptographic IV length")
            }
            val iv = Base64.getDecoder().decode(envelope.iv)
            if (iv.size !in 12..16) {
                return SystemResult.Failure("Invalid cryptographic IV length: ${iv.size}")
            }

            if (envelope.ciphertext.isEmpty() || envelope.ciphertext.length > MAX_BASE64_CIPHERTEXT_CHARS) {
                return SystemResult.Failure("Invalid ciphertext payload size")
            }
            val cipherBytes = Base64.getDecoder().decode(envelope.ciphertext)
            if (cipherBytes.isEmpty() || cipherBytes.size > MAX_CIPHERTEXT_BYTES) {
                return SystemResult.Failure("Invalid ciphertext payload size")
            }

            val keySpec = PBEKeySpec(passphrase, salt, envelope.iterations, KEY_LENGTH_BITS)
            val secretKeyBytes: ByteArray
            try {
                val keyFactory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                secretKeyBytes = keyFactory.generateSecret(keySpec).encoded
            } finally {
                keySpec.clearPassword()
            }
            val secretKey = SecretKeySpec(secretKeyBytes, "AES")
            java.util.Arrays.fill(secretKeyBytes, 0.toByte())

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val gcmSpec = GCMParameterSpec(TAG_LENGTH_BITS, iv)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, gcmSpec)

            val decryptedBytes = cipher.doFinal(cipherBytes)
            if (decryptedBytes.size > MAX_PLAINTEXT_BYTES) {
                return SystemResult.Failure("Backup exceeds 5 MB security limit")
            }
            SystemResult.Success(String(decryptedBytes, Charsets.UTF_8))
        } catch (e: StackOverflowError) {
            SystemResult.Failure("Invalid encrypted backup JSON nesting depth", e)
        } catch (e: Exception) {
            SystemResult.Failure("Decryption failed. Incorrect passphrase or corrupted file.", e)
        } finally {
            passphrase.fill('\u0000')
        }
    }
}
