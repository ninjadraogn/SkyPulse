package com.example.data.mesh

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val MESH_SECURE_PREFS = "skypulse_secure_mesh_keys"
private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
private const val MESH_KEY_ALIAS = "skypulse_e2ee_mesh_passphrase_aes_gcm_v1"
private const val KEY_PASSPHRASE_CT = "circle_passphrase_ct"
private const val KEY_PASSPHRASE_IV = "circle_passphrase_iv"
private const val GCM_TAG_BITS = 128

/**
 * Hardware-backed AndroidKeyStore AES-256-GCM vault for the user's optional Private Circle
 * passphrase used in End-to-End Encrypted Weather Sharing.
 * Excluded from Android cloud backup & device transfer so circle keys never leave the device.
 */
class SecureMeshPassphraseStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        MESH_SECURE_PREFS,
        Context.MODE_PRIVATE
    )

    fun hasCirclePassphrase(): Boolean {
        return !prefs.getString(KEY_PASSPHRASE_CT, null).isNullOrBlank() &&
            !prefs.getString(KEY_PASSPHRASE_IV, null).isNullOrBlank()
    }

    fun saveCirclePassphrase(rawPassphrase: String): Boolean {
        val cleaned = rawPassphrase.trim()
        if (cleaned.isEmpty()) {
            clearCirclePassphrase()
            return true
        }
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val encrypted = cipher.doFinal(cleaned.toByteArray(Charsets.UTF_8))
            val iv = cipher.iv
            prefs.edit()
                .putString(KEY_PASSPHRASE_CT, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString(KEY_PASSPHRASE_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .apply()
            EncryptedWeatherMeshCrypto.clearDerivedKeyCache()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun loadCirclePassphrase(): String? {
        val ctB64 = prefs.getString(KEY_PASSPHRASE_CT, null) ?: return null
        val ivB64 = prefs.getString(KEY_PASSPHRASE_IV, null) ?: return null
        return try {
            val key = getOrCreateSecretKey()
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val ct = Base64.decode(ctB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8).takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    fun clearCirclePassphrase() {
        prefs.edit().remove(KEY_PASSPHRASE_CT).remove(KEY_PASSPHRASE_IV).apply()
        EncryptedWeatherMeshCrypto.clearDerivedKeyCache()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(MESH_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            MESH_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }
}
