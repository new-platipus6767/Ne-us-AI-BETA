package com.example.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object CryptoManager {
    private const val E2EE_PREFIX = "enc:v1:"
    private const val VAULT_VERIFIER_TOKEN = "NEXUS_VAULT_VERIFIED_V1"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEYSTORE_ALIAS = "nexus_ai_device_master_key_v1"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val AES_KEY_BITS = 256
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private val secureRandom = SecureRandom()

    fun generateSaltBase64(): String {
        val salt = ByteArray(16)
        secureRandom.nextBytes(salt)
        return Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    fun deriveVaultKey(passphrase: String, saltBase64: String): SecretKey {
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, AES_KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    fun keyFromRawBytes(rawBytes: ByteArray): SecretKey = SecretKeySpec(rawBytes, "AES")

    fun createVaultVerifier(key: SecretKey): String = encrypt(VAULT_VERIFIER_TOKEN, key)

    fun verifyVaultKey(verifierCiphertext: String, key: SecretKey): Boolean {
        return try {
            decrypt(verifierCiphertext, key) == VAULT_VERIFIER_TOKEN
        } catch (_: Exception) {
            false
        }
    }

    fun isEncrypted(value: String): Boolean = value.startsWith(E2EE_PREFIX)

    fun encrypt(plaintext: String, key: SecretKey): String {
        val iv = ByteArray(GCM_IV_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val cipherB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$E2EE_PREFIX$ivB64:$cipherB64"
    }

    fun decrypt(payload: String, key: SecretKey?): String {
        if (!isEncrypted(payload)) return payload
        if (key == null) return "[Contenido cifrado E2EE — Desbloquea tu bóveda]"
        return try {
            val body = payload.removePrefix(E2EE_PREFIX)
            val parts = body.split(":", limit = 2)
            if (parts.size != 2) return "[Formato E2EE inválido]"
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            "[Error de descifrado E2EE — Verifica tu clave de bóveda]"
        }
    }

    fun keyFingerprint(key: SecretKey): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.encoded)
        return digest.take(8).joinToString(":") { "%02X".format(it) }
    }

    private fun getOrCreateDeviceKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun encryptWithDeviceKeystore(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        val key = getOrCreateDeviceKeystoreKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val cipherB64 = Base64.encodeToString(
            cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8)),
            Base64.NO_WRAP
        )
        return "$ivB64:$cipherB64"
    }

    fun decryptWithDeviceKeystore(payload: String): String {
        if (payload.isBlank() || !payload.contains(":")) return ""
        return try {
            val parts = payload.split(":", limit = 2)
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val key = getOrCreateDeviceKeystoreKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    fun wrapKeyBytesForDevice(rawKeyBytes: ByteArray): String {
        val b64 = Base64.encodeToString(rawKeyBytes, Base64.NO_WRAP)
        return encryptWithDeviceKeystore(b64)
    }

    fun unwrapKeyBytesForDevice(wrapped: String): SecretKey? {
        val b64 = decryptWithDeviceKeystore(wrapped)
        if (b64.isBlank()) return null
        return try {
            keyFromRawBytes(Base64.decode(b64, Base64.NO_WRAP))
        } catch (_: Exception) {
            null
        }
    }
}
