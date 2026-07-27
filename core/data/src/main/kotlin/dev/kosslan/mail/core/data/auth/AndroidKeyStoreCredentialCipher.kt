package dev.kosslan.mail.core.data.auth

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class AndroidKeyStoreCredentialCipher : CredentialCipher {
    private val secretKey: SecretKey by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        loadOrCreateSecretKey()
    }

    override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray {
        val cipher =
            Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.ENCRYPT_MODE, secretKey)
                updateAAD(associatedData)
            }
        val encrypted = cipher.doFinal(plaintext)
        val initializationVector = cipher.iv
        return ByteBuffer
            .allocate(HEADER_SIZE + initializationVector.size + encrypted.size)
            .putInt(FILE_MAGIC)
            .put(FILE_VERSION)
            .put(initializationVector.size.toByte())
            .put(initializationVector)
            .put(encrypted)
            .array()
    }

    override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray {
        val envelope = parseEnvelope(ciphertext)
        val cipher =
            Cipher.getInstance(TRANSFORMATION).apply {
                init(
                    Cipher.DECRYPT_MODE,
                    secretKey,
                    GCMParameterSpec(GCM_TAG_BITS, envelope.initializationVector),
                )
                updateAAD(associatedData)
            }
        return cipher.doFinal(envelope.ciphertext)
    }

    private fun loadOrCreateSecretKey(): SecretKey {
        val keyStore =
            KeyStore.getInstance(ANDROID_KEY_STORE).apply {
                load(null)
            }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) {
            return existing
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        val specification =
            KeyGenParameterSpec
                .Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_SIZE_BITS)
                .build()
        generator.init(specification)
        return generator.generateKey()
    }

    private fun parseEnvelope(bytes: ByteArray): CipherEnvelope {
        if (bytes.size < HEADER_SIZE + MINIMUM_GCM_CIPHERTEXT_BYTES) {
            throw GeneralSecurityException("Invalid credential ciphertext")
        }
        val buffer = ByteBuffer.wrap(bytes)
        val magic = buffer.int
        val version = buffer.get()
        val initializationVectorSize = buffer.get().toInt() and BYTE_MASK
        val invalidEnvelope =
            magic != FILE_MAGIC ||
                version != FILE_VERSION ||
                initializationVectorSize <= 0 ||
                buffer.remaining() < initializationVectorSize + MINIMUM_GCM_CIPHERTEXT_BYTES
        if (invalidEnvelope) {
            throw GeneralSecurityException("Unsupported or truncated credential ciphertext")
        }
        val initializationVector = ByteArray(initializationVectorSize).also(buffer::get)
        val encrypted = ByteArray(buffer.remaining()).also(buffer::get)
        return CipherEnvelope(initializationVector, encrypted)
    }
}

private data class CipherEnvelope(val initializationVector: ByteArray, val ciphertext: ByteArray)

private const val ANDROID_KEY_STORE: String = "AndroidKeyStore"
private const val KEY_ALIAS: String = "dev.kosslan.mail.credentials.v1"
private const val TRANSFORMATION: String = "AES/GCM/NoPadding"
private const val KEY_SIZE_BITS: Int = 256
private const val GCM_TAG_BITS: Int = 128
private const val FILE_MAGIC: Int = 0x424d4352
private const val FILE_VERSION: Byte = 1
private const val HEADER_SIZE: Int = Int.SIZE_BYTES + Byte.SIZE_BYTES + Byte.SIZE_BYTES
private const val MINIMUM_GCM_CIPHERTEXT_BYTES: Int = GCM_TAG_BITS / Byte.SIZE_BITS
private const val BYTE_MASK: Int = 0xff
