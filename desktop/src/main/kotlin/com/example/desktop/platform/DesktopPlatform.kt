package com.example.desktop.platform

import java.util.Locale

enum class DesktopOs {
    WINDOWS,
    LINUX,
    MACOS,
    OTHER
}

enum class AppIconStyle(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    MATCH_THEME("Match Theme");

    fun resolveEffective(darkTheme: Boolean): AppIconStyle = when (this) {
        LIGHT -> LIGHT
        DARK -> DARK
        MATCH_THEME -> if (darkTheme) DARK else LIGHT
    }

    fun resourcePath(darkTheme: Boolean): String = when (resolveEffective(darkTheme)) {
        DARK -> "icons/skypulse_dark.png"
        LIGHT, MATCH_THEME -> "icons/skypulse.png"
    }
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

    /**
     * Reliably opens an HTTPS URL in the user's default browser (Firefox, Chrome, Edge, etc.)
     * across Windows and Linux. Uses OS-native handlers first because Java's `Desktop.browse()`
     * can silently fail with Firefox or URLs containing `&` query parameters.
     */
    fun openUrlInBrowser(url: String): Boolean {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) return false

        if (isWindows) {
            // 1. rundll32 passes the raw URL directly to the default Windows browser handler (handles Firefox & '&')
            val rundllOk = runCatching {
                ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", cleanUrl).start()
                true
            }.getOrDefault(false)
            if (rundllOk) return true

            // 2. PowerShell Start-Process fallback
            val psOk = runCatching {
                val escaped = cleanUrl.replace("'", "''")
                ProcessBuilder("powershell.exe", "-NoProfile", "-WindowStyle", "Hidden", "-Command", "Start-Process '$escaped'").start()
                true
            }.getOrDefault(false)
            if (psOk) return true
        } else if (isLinux) {
            val xdgOk = runCatching {
                ProcessBuilder("xdg-open", cleanUrl).start()
                true
            }.getOrDefault(false)
            if (xdgOk) return true
        }

        // 3. Java Desktop fallback
        return runCatching {
            if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)) {
                java.awt.Desktop.getDesktop().browse(java.net.URI(cleanUrl))
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    /**
     * Best-effort update of the user-level Linux hicolor launcher icon so docks/menus
     * reflect the chosen Light/Dark SkyPulse icon without touching system directories.
     */
    fun syncLinuxUserLauncherIcon(style: AppIconStyle, darkTheme: Boolean) {
        if (!isLinux) return
        runCatching {
            val home = System.getProperty("user.home")?.takeIf { it.isNotBlank() } ?: return
            val resPath = style.resourcePath(darkTheme)
            val stream = Thread.currentThread().contextClassLoader?.getResourceAsStream(resPath) ?: return
            val targetDir = java.io.File(home, ".local/share/icons/hicolor/256x256/apps")
            if (!targetDir.exists()) targetDir.mkdirs()
            val targetFile = java.io.File(targetDir, "skypulse-weather.png")
            stream.use { input ->
                targetFile.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }
}
