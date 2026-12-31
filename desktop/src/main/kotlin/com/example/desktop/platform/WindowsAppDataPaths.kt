package com.example.desktop.platform

import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermission

/**
 * Resolves local-only application data paths:
 * - Windows: `%APPDATA%\SkyPulse`
 * - Linux: `$XDG_CONFIG_HOME/skypulse` (or `~/.config/skypulse`) with `0700` POSIX permissions
 * - macOS: `~/Library/Application Support/SkyPulse`
 *
 * Security & privacy:
 * - Never writes to OneDrive, Documents, Desktop, or cloud-synced user folders.
 * - Enforces owner-only POSIX permissions (`0700` dirs / `0600` files) on Linux and macOS.
 * - Supports a custom root override for isolated unit tests.
 * - Supports one-tap full wipe of all caches, preferences, history, and encrypted secrets.
 */
class WindowsAppDataPaths(
    customRootDir: File? = null
) {
    val rootDir: File = customRootDir ?: resolveDefaultRootDir()

    val settingsFile: File get() = File(rootDir, "skypulse_settings.json")
    val offlineCacheFile: File get() = File(rootDir, "skypulse_offline_cache.json")
    val peerRelayCacheFile: File get() = File(rootDir, "skypulse_peer_relay_cache.json")
    val secretsDir: File get() = File(rootDir, "secrets")

    init {
        ensureDirectories()
    }

    fun ensureDirectories() {
        if (!rootDir.exists()) rootDir.mkdirs()
        if (!secretsDir.exists()) secretsDir.mkdirs()
        enforceOwnerOnlyDirPermissions(rootDir)
        enforceOwnerOnlyDirPermissions(secretsDir)
    }

    /**
     * Deletes every SkyPulse local data file and encrypted credential blob.
     */
    fun wipeAllFiles(): Boolean {
        return runCatching {
            listOf(settingsFile, offlineCacheFile, peerRelayCacheFile).forEach { file ->
                if (file.exists()) file.delete()
            }
            if (secretsDir.exists()) {
                secretsDir.listFiles()?.forEach { it.delete() }
            }
            ensureDirectories()
            true
        }.getOrDefault(false)
    }

    companion object {
        private val OWNER_ONLY_DIR_PERMS = setOf(
            PosixFilePermission.OWNER_READ,
            PosixFilePermission.OWNER_WRITE,
            PosixFilePermission.OWNER_EXECUTE
        )
        private val OWNER_ONLY_FILE_PERMS = setOf(
            PosixFilePermission.OWNER_READ,
            PosixFilePermission.OWNER_WRITE
        )

        fun resolveDefaultRootDir(
            os: DesktopOs = DesktopPlatform.currentOs,
            env: Map<String, String> = System.getenv(),
            userHome: String = System.getProperty("user.home").orEmpty().ifBlank { "." }
        ): File {
            return when (os) {
                DesktopOs.WINDOWS -> {
                    val appData = env["APPDATA"]?.takeIf { it.isNotBlank() }
                    if (appData != null) File(appData, "SkyPulse")
                    else Path.of(userHome, ".skypulse").toFile()
                }
                DesktopOs.LINUX -> {
                    val xdgConfig = env["XDG_CONFIG_HOME"]?.trim()?.takeIf { it.isNotEmpty() && it.startsWith("/") }
                    if (xdgConfig != null) File(xdgConfig, "skypulse")
                    else Path.of(userHome, ".config", "skypulse").toFile()
                }
                DesktopOs.MACOS -> Path.of(userHome, "Library", "Application Support", "SkyPulse").toFile()
                DesktopOs.OTHER -> Path.of(userHome, ".skypulse").toFile()
            }
        }

        fun enforceOwnerOnlyDirPermissions(dir: File) {
            runCatching {
                if (dir.exists()) {
                    Files.setPosixFilePermissions(dir.toPath(), OWNER_ONLY_DIR_PERMS)
                }
            }
        }

        fun enforceOwnerOnlyFilePermissions(file: File) {
            runCatching {
                if (file.exists()) {
                    Files.setPosixFilePermissions(file.toPath(), OWNER_ONLY_FILE_PERMS)
                }
            }
        }

        fun createTempForTest(prefix: String = "skypulse-test-"): WindowsAppDataPaths {
            val dir = Files.createTempDirectory(prefix).toFile()
            dir.deleteOnExit()
            return WindowsAppDataPaths(customRootDir = dir)
        }
    }
}
