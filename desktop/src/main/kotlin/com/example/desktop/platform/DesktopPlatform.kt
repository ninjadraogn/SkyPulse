package com.example.desktop.platform

import java.util.Locale

enum class DesktopOs {
    WINDOWS,
    LINUX,
    MACOS,
    OTHER
}

/**
 * Runtime desktop OS detection and human-readable platform capability labels
 * so SkyPulse Weather works natively on both Windows and Linux.
 */
object DesktopPlatform {
    val currentOs: DesktopOs by lazy { detectOs() }

    val isWindows: Boolean get() = currentOs == DesktopOs.WINDOWS
    val isLinux: Boolean get() = currentOs == DesktopOs.LINUX
    val isMacOs: Boolean get() = currentOs == DesktopOs.MACOS

    val osDisplayName: String
        get() = when (currentOs) {
            DesktopOs.WINDOWS -> "Windows Desktop"
            DesktopOs.LINUX -> "Linux Desktop"
            DesktopOs.MACOS -> "macOS Desktop"
            DesktopOs.OTHER -> "Desktop"
        }

    val secretBackendLabel: String
        get() = when (currentOs) {
            DesktopOs.WINDOWS -> "Windows DPAPI (CurrentUser)"
            DesktopOs.LINUX -> "Linux Secret Service / AES-256-GCM (0600)"
            DesktopOs.MACOS -> "OS-Protected AES-256-GCM (0600)"
            DesktopOs.OTHER -> "Local AES-256-GCM (0600)"
        }

    val secretBackendShortLabel: String
        get() = when (currentOs) {
            DesktopOs.WINDOWS -> "DPAPI"
            DesktopOs.LINUX -> "Keyring/AES-GCM"
            DesktopOs.MACOS -> "AES-GCM"
            DesktopOs.OTHER -> "AES-GCM"
        }

    val storagePathHint: String
        get() = when (currentOs) {
            DesktopOs.WINDOWS -> "%APPDATA%\\SkyPulse"
            DesktopOs.LINUX -> "~/.config/skypulse"
            DesktopOs.MACOS -> "~/Library/Application Support/SkyPulse"
            DesktopOs.OTHER -> "~/.skypulse"
        }

    val speechBackendLabel: String
        get() = when (currentOs) {
            DesktopOs.WINDOWS -> "Windows Speech"
            DesktopOs.LINUX -> "Linux Speech (spd-say / espeak-ng)"
            DesktopOs.MACOS -> "System Speech"
            DesktopOs.OTHER -> "System Speech"
        }

    val notificationBackendLabel: String
        get() = when (currentOs) {
            DesktopOs.WINDOWS -> "Windows Notification"
            DesktopOs.LINUX -> "Linux Desktop Notification"
            DesktopOs.MACOS -> "Desktop Notification"
            DesktopOs.OTHER -> "Desktop Notification"
        }

    val locationBackendLabel: String
        get() = when (currentOs) {
            DesktopOs.WINDOWS -> "Windows Location"
            DesktopOs.LINUX -> "Linux GeoClue Location"
            DesktopOs.MACOS -> "OS Location"
            DesktopOs.OTHER -> "OS Location"
        }

    fun detectOs(osName: String = System.getProperty("os.name").orEmpty()): DesktopOs {
        val lower = osName.lowercase(Locale.US)
        return when {
            lower.contains("win") -> DesktopOs.WINDOWS
            lower.contains("nux") || lower.contains("nix") || lower.contains("aix") -> DesktopOs.LINUX
            lower.contains("mac") || lower.contains("darwin") -> DesktopOs.MACOS
            else -> DesktopOs.OTHER
        }
    }

    fun preferredReleaseAssetExtensions(os: DesktopOs = currentOs): List<String> = when (os) {
        DesktopOs.WINDOWS -> listOf(".msi", ".exe")
        DesktopOs.LINUX -> listOf(".deb", ".rpm", ".appimage", ".tar.gz")
        DesktopOs.MACOS -> listOf(".dmg", ".pkg")
        DesktopOs.OTHER -> listOf(".deb", ".rpm", ".msi", ".exe")
    }
}
