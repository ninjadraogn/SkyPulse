package com.example.desktop.platform

import com.sun.jna.platform.win32.Crypt32Util
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * OS-backed encrypted credential storage for SkyPulse Weather Desktop (Windows & Linux).
 *
 * - On Windows: Uses native Windows DPAPI (`CryptProtectData` / `CryptUnprotectData`,
 *   CurrentUser scope) via JNA so API keys, PWS tokens, and mesh passphrases are NEVER
 *   stored in plaintext JSON or registry keys.
 * - On Linux: Encrypts every secret with AES-256-GCM using a 256-bit master key stored in
 *   the Freedesktop Secret Service keyring (GNOME Keyring / KWallet via `secret-tool`) when
 *   available, falling back cleanly to a `0600` owner-only local key file in headless/CI
 *   sessions. All files written on POSIX systems receive strict `0600` owner-only permissions.
 */
class WindowsDpapiSecretStore(
    private val paths: WindowsAppDataPaths,
    private val isWindowsOs: Boolean = DesktopPlatform.isWindows,
    private val isLinuxOs: Boolean = DesktopPlatform.isLinux,
    private val enableLinuxSecretService: Boolean = isLinuxOs
) {
    private val lock = Any()
    private val safeKeyPattern = Regex("^[A-Za-z0-9_\\-]{1,64}$")

    @Volatile
    private var cachedMasterKey: ByteArray? = null

    fun putSecret(key: String, plaintext: String): Boolean {
        val cleanKey = sanitizeKey(key) ?: return false
        val cleanValue = plaintext.trim()
        if (cleanValue.isEmpty()) {
            removeSecret(cleanKey)
            return true
        }
        return synchronized(lock) {
            runCatching {
                paths.ensureDirectories()
                val rawBytes = cleanValue.toByteArray(Charsets.UTF_8)
                val encrypted = protectBytes(rawBytes)
                val target = secretFileFor(cleanKey)
                val tmp = File(paths.secretsDir, "$cleanKey.dpapi.tmp")
                tmp.writeBytes(encrypted)
                WindowsAppDataPaths.enforceOwnerOnlyFilePermissions(tmp)
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    target.writeBytes(encrypted)
                    tmp.delete()
                }
                WindowsAppDataPaths.enforceOwnerOnlyFilePermissions(target)
                rawBytes.fill(0)
                true
            }.getOrDefault(false)
        }
    }

    fun getSecret(key: String): String? {
        val cleanKey = sanitizeKey(key) ?: return null
        return synchronized(lock) {
            val file = secretFileFor(cleanKey)
            if (!file.exists()) return@synchronized null
            runCatching {
                val protectedBytes = file.readBytes()
                val decrypted = unprotectBytes(protectedBytes)
                val text = String(decrypted, Charsets.UTF_8).trim()
                decrypted.fill(0)
                text.takeIf { it.isNotEmpty() }
            }.getOrNull()
        }
    }

    fun hasSecret(key: String): Boolean {
        val cleanKey = sanitizeKey(key) ?: return false
        return synchronized(lock) {
            val file = secretFileFor(cleanKey)
            file.exists() && file.length() > 0L
        }
    }

    fun removeSecret(key: String) {
        val cleanKey = sanitizeKey(key) ?: return
        synchronized(lock) {
            val file = secretFileFor(cleanKey)
            if (file.exists()) file.delete()
        }
    }

    fun clearAll() {
        synchronized(lock) {
            cachedMasterKey?.fill(0)
            cachedMasterKey = null
            if (paths.secretsDir.exists()) {
                paths.secretsDir.listFiles()?.forEach { it.delete() }
            }
            if (isLinuxOs && enableLinuxSecretService) {
                clearLinuxKeyringMasterKey()
            }
        }
    }

    fun secretFileFor(key: String): File = File(paths.secretsDir, "${sanitizeKey(key) ?: "invalid"}.dpapi")

    private fun sanitizeKey(key: String): String? {
        val trimmed = key.trim()
        return trimmed.takeIf { safeKeyPattern.matches(it) }
    }

    private fun protectBytes(plaintext: ByteArray): ByteArray {
        if (isWindowsOs) {
            return Crypt32Util.cryptProtectData(plaintext)
        }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, resolvePosixMasterKey(), GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(plaintext)
        return iv + ct
    }

    private fun unprotectBytes(protectedBytes: ByteArray): ByteArray {
        if (isWindowsOs) {
            return Crypt32Util.cryptUnprotectData(protectedBytes)
        }
        require(protectedBytes.size > 12) { "Corrupted encrypted blob" }
        val iv = protectedBytes.copyOfRange(0, 12)
        val ct = protectedBytes.copyOfRange(12, protectedBytes.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, resolvePosixMasterKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ct)
    }

    private fun resolvePosixMasterKey(): SecretKeySpec {
        cachedMasterKey?.let { return SecretKeySpec(it, "AES") }

        // 1. On Linux desktop sessions, prefer Freedesktop Secret Service keyring (GNOME Keyring / KWallet)
        if (isLinuxOs && enableLinuxSecretService) {
            val fromKeyring = lookupLinuxKeyringMasterKey()
            if (fromKeyring != null && fromKeyring.size == 32) {
                cachedMasterKey = fromKeyring
                return SecretKeySpec(fromKeyring, "AES")
            }
        }

        // 2. Check existing local owner-only key file (preserves migration/fallback compatibility)
        val localKeyFile = File(paths.secretsDir, ".local.key")
        val legacyKeyFile = File(paths.secretsDir, ".fallback.key")
        val existingFile = when {
            localKeyFile.exists() && localKeyFile.length() == 32L -> localKeyFile
            legacyKeyFile.exists() && legacyKeyFile.length() == 32L -> legacyKeyFile
            else -> null
        }
        if (existingFile != null) {
            WindowsAppDataPaths.enforceOwnerOnlyFilePermissions(existingFile)
            val bytes = existingFile.readBytes()
            cachedMasterKey = bytes
            return SecretKeySpec(bytes, "AES")
        }

        // 3. Generate a fresh 256-bit key: try storing in Linux Secret Service first, else 0600 local file
        val generated = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val storedInKeyring = if (isLinuxOs && enableLinuxSecretService) {
            storeLinuxKeyringMasterKey(generated)
        } else {
            false
        }
        if (!storedInKeyring) {
            paths.ensureDirectories()
            localKeyFile.writeBytes(generated)
            WindowsAppDataPaths.enforceOwnerOnlyFilePermissions(localKeyFile)
        }
        cachedMasterKey = generated
        return SecretKeySpec(generated, "AES")
    }

    private fun lookupLinuxKeyringMasterKey(): ByteArray? = runCatching {
        val proc = ProcessBuilder(
            "secret-tool", "lookup",
            "service", SECRET_SERVICE_NAME,
            "key", SECRET_SERVICE_KEY_ATTR
        ).redirectErrorStream(false).start()
        val finished = proc.waitFor(3, TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            return@runCatching null
        }
        if (proc.exitValue() != 0) return@runCatching null
        val encoded = proc.inputStream.bufferedReader(Charsets.UTF_8).readText().trim()
        if (encoded.isEmpty()) return@runCatching null
        Base64.getDecoder().decode(encoded).takeIf { it.size == 32 }
    }.getOrNull()

    private fun storeLinuxKeyringMasterKey(keyBytes: ByteArray): Boolean = runCatching {
        val proc = ProcessBuilder(
            "secret-tool", "store",
            "--label=SkyPulse Weather Local Encryption Key",
            "service", SECRET_SERVICE_NAME,
            "key", SECRET_SERVICE_KEY_ATTR
        ).redirectErrorStream(true).start()
        val b64 = Base64.getEncoder().encodeToString(keyBytes)
        proc.outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(b64)
            writer.flush()
        }
        val finished = proc.waitFor(3, TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            return@runCatching false
        }
        proc.exitValue() == 0
    }.getOrDefault(false)

    private fun clearLinuxKeyringMasterKey() {
        runCatching {
            val proc = ProcessBuilder(
                "secret-tool", "clear",
                "service", SECRET_SERVICE_NAME,
                "key", SECRET_SERVICE_KEY_ATTR
            ).redirectErrorStream(true).start()
            if (!proc.waitFor(3, TimeUnit.SECONDS)) {
                proc.destroyForcibly()
            }
        }
    }

    companion object {
        private const val SECRET_SERVICE_NAME = "skypulse-weather"
        private const val SECRET_SERVICE_KEY_ATTR = "master-aes-key"
    }
}
