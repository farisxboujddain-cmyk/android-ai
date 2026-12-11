package com.orga.app.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.Key
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts secrets (API keys, bridge token) with an AES-256-GCM key held in the
 * Android Keystore. Ciphertext format: `v1:<hex iv>:<hex ciphertext>`
 * (hex avoids the API-26-only java.util.Base64). Plain values are never written
 * to SharedPreferences by this API.
 */
object SecureKeyStore {
    private const val ALIAS = "orga_secret_key_v1"
    private const val PREFIX = "v1:"
    private const val GCM_TAG_BITS = 128

    fun isEncrypted(value: String?): Boolean = value != null && value.startsWith(PREFIX)

    fun encrypt(plain: String): String? {
        if (plain.isBlank()) return ""
        return runCatching { encryptWithKey(getOrCreateKey(), plain) }.getOrNull()
    }

    fun decrypt(stored: String?): String? {
        if (stored.isNullOrEmpty()) return ""
        if (!isEncrypted(stored)) return null
        return runCatching { decryptWithKey(getOrCreateKey(), stored) }.getOrNull()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = java.security.KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)
        (keyStore.getEntry(ALIAS, null) as? java.security.KeyStore.SecretKeyEntry)
            ?.secretKey?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }
}

/** Pure AES-GCM encryption with an explicit key — unit-tested on the JVM. */
internal fun encryptWithKey(key: Key, plain: String): String {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key)
    return "v1:${cipher.iv.toHexString()}:${cipher.doFinal(plain.toByteArray(Charsets.UTF_8)).toHexString()}"
}

/** Pure AES-GCM decryption. Returns null on any malformed/tampered input. */
internal fun decryptWithKey(key: Key, stored: String): String? {
    if (!stored.startsWith("v1:")) return null
    val parts = stored.split(":")
    if (parts.size != 3) return null
    return runCatching {
        val iv = parts[1].hexToByteArray()
        val data = parts[2].hexToByteArray()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        String(cipher.doFinal(data), Charsets.UTF_8)
    }.getOrNull()
}

private fun ByteArray.toHexString(): String =
    joinToString(separator = "") { "%02x".format(it.toInt() and 0xff) }

private fun String.hexToByteArray(): ByteArray {
    require(length % 2 == 0) { "odd hex length" }
    return ByteArray(length / 2) { i ->
        val hi = Character.digit(this[2 * i], 16)
        val lo = Character.digit(this[2 * i + 1], 16)
        require(hi >= 0 && lo >= 0) { "invalid hex" }
        ((hi shl 4) + lo).toByte()
    }
}
