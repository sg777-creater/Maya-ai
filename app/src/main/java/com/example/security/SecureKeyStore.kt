package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore AES-256-GCM storage for optional user-entered credentials
 * (such as custom webhook tokens or secondary provider keys). Ciphertext is stored in private
 * SharedPreferences excluded from Android cloud backups and device transfers.
 */
class SecureKeyStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun putSecret(key: String, value: String): Boolean {
        return try {
            if (value.isBlank()) {
                removeSecret(key)
                return true
            }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val encodedIv = Base64.encodeToString(iv, Base64.NO_WRAP)
            val encodedCipher = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            prefs.edit().putString(key, "$encodedIv:$encodedCipher").apply()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to encrypt secret for key=$key", e)
            false
        }
    }

    fun getSecret(key: String): String {
        return try {
            val stored = prefs.getString(key, null) ?: return ""
            val parts = stored.split(":")
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_LENGTH, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt secret for key=$key", e)
            ""
        }
    }

    fun hasSecret(key: String): Boolean = prefs.contains(key) && getSecret(key).isNotBlank()

    fun maskedPreview(key: String): String {
        val value = getSecret(key)
        if (value.isBlank()) return ""
        return if (value.length <= 8) "••••••••" else "${value.take(4)}••••••••${value.takeLast(4)}"
    }

    fun removeSecret(key: String) {
        prefs.edit().remove(key).apply()
    }

    companion object {
        private const val TAG = "SecureKeyStore"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "maya_aes_gcm_master_key"
        private const val PREFS_NAME = "maya_secure_prefs"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH = 128

        const val KEY_OPTIONAL_BACKUP_KEY = "optional_backup_api_key"
        const val KEY_OPTIONAL_WEBHOOK_TOKEN = "optional_webhook_token"
    }
}
