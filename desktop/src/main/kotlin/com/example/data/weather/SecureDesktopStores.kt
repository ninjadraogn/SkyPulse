package com.example.data.weather

import com.example.desktop.platform.WindowsDpapiSecretStore

data class PwsCredentials(
    val apiKey: String = "",
    val applicationKey: String = ""
) {
    val hasAnyCredential: Boolean
        get() = apiKey.isNotBlank() || applicationKey.isNotBlank()
}

/**
 * Windows DPAPI-backed credential stores replacing AndroidKeyStore stores:
 * - Personal Weather Station tokens/keys
 * - Optional AI API keys (OFF by default)
 * - Optional Encrypted Mesh private circle passphrase
 */
class SecurePwsCredentialStore(private val secrets: WindowsDpapiSecretStore) {
    private val keyPrimary = "pws_primary_key"
    private val keySecondary = "pws_secondary_key"

    fun saveCredentials(apiKey: String, applicationKey: String = ""): Boolean {
        val ok1 = secrets.putSecret(keyPrimary, apiKey)
        val ok2 = secrets.putSecret(keySecondary, applicationKey)
        return ok1 && ok2
    }

    fun loadCredentials(): PwsCredentials = PwsCredentials(
        apiKey = secrets.getSecret(keyPrimary).orEmpty(),
        applicationKey = secrets.getSecret(keySecondary).orEmpty()
    )

    fun hasCredentials(): Boolean = secrets.hasSecret(keyPrimary) || secrets.hasSecret(keySecondary)

    fun clearAll() {
        secrets.removeSecret(keyPrimary)
        secrets.removeSecret(keySecondary)
    }
}

class SecureAiKeyStore(private val secrets: WindowsDpapiSecretStore) {
    private val keyAi = "custom_ai_api_key"

    fun saveApiKey(value: String): Boolean = secrets.putSecret(keyAi, value)
    fun loadApiKey(): String? = secrets.getSecret(keyAi)
    fun hasApiKey(): Boolean = secrets.hasSecret(keyAi)
    fun clearAll() = secrets.removeSecret(keyAi)
}

class SecureMeshPassphraseStore(private val secrets: WindowsDpapiSecretStore) {
    private val keyPassphrase = "mesh_circle_passphrase"

    fun savePassphrase(value: String): Boolean = secrets.putSecret(keyPassphrase, value)
    fun loadPassphrase(): String? = secrets.getSecret(keyPassphrase)
    fun hasPassphrase(): Boolean = secrets.hasSecret(keyPassphrase)
    fun clearAll() = secrets.removeSecret(keyPassphrase)
}
