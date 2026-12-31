package com.example.data.weather

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val PWS_SECURE_PREFS_NAME = "skypulse_secure_pws_keys"
private const val PWS_KEYSTORE_PROVIDER = "AndroidKeyStore"
private const val PWS_KEY_ALIAS = "skypulse_pws_creds_aes_gcm_v1"
private const val KEY_PWS_CT = "pws_creds_ct"
private const val KEY_PWS_IV = "pws_creds_iv"
private const val PWS_GCM_TAG_BITS = 128

data class PwsCredentials(
    val apiKey: String = "",
    val applicationKey: String = ""
) {
    val hasAnyCredential: Boolean
        get() = apiKey.isNotBlank() || applicationKey.isNotBlank()
}

/**
 * Encrypts personal weather station API tokens and application keys at rest
 * using hardware-backed AndroidKeyStore AES-256-GCM. Excluded from Android
 * cloud backup and device transfer so station keys stay strictly on-device.
 */
class SecurePwsCredentialStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PWS_SECURE_PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun hasCredentials(): Boolean {
        return !prefs.getString(KEY_PWS_CT, null).isNullOrBlank() &&
            !prefs.getString(KEY_PWS_IV, null).isNullOrBlank()
    }

    fun saveCredentials(apiKey: String, applicationKey: String = ""): Boolean {
        val cleanApi = apiKey.trim()
        val cleanApp = applicationKey.trim()
        if (cleanApi.isEmpty() && cleanApp.isEmpty()) {
            clearCredentials()
            return true
        }
        return try {
            val payload = JSONObject()
                .put("apiKey", cleanApi)
                .put("appKey", cleanApp)
                .toString()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val encrypted = cipher.doFinal(payload.toByteArray(Charsets.UTF_8))
            val iv = cipher.iv
            prefs.edit()
                .putString(KEY_PWS_CT, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString(KEY_PWS_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun loadCredentials(): PwsCredentials? {
        val ctB64 = prefs.getString(KEY_PWS_CT, null) ?: return null
        val ivB64 = prefs.getString(KEY_PWS_IV, null) ?: return null
        return try {
            val key = getOrCreateSecretKey()
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val ct = Base64.decode(ctB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(PWS_GCM_TAG_BITS, iv))
            val json = JSONObject(String(cipher.doFinal(ct), Charsets.UTF_8))
            val creds = PwsCredentials(
                apiKey = json.optString("apiKey", "").trim(),
                applicationKey = json.optString("appKey", "").trim()
            )
            creds.takeIf { it.hasAnyCredential }
        } catch (_: Exception) {
            null
        }
    }

    fun clearCredentials() {
        prefs.edit().remove(KEY_PWS_CT).remove(KEY_PWS_IV).apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(PWS_KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(PWS_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PWS_KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            PWS_KEY_ALIAS,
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
