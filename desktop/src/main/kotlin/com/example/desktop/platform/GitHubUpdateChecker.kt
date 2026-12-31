package com.example.desktop.platform

import com.example.data.debug.AppDebugLogger
import com.example.data.debug.DebugCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.awt.Desktop
import java.io.File
import java.io.IOException
import java.net.URI
import java.nio.file.Files
import java.util.Locale
import java.util.concurrent.TimeUnit

const val SKYPULSE_DESKTOP_VERSION = "1.1.0"
const val SKYPULSE_GITHUB_OWNER = "ninjadraogn"
const val SKYPULSE_GITHUB_REPO = "SkyPulse"

enum class DesktopPlatform {
    WINDOWS,
    LINUX,
    OTHER;

    companion object {
        fun current(): DesktopPlatform {
            val os = System.getProperty("os.name").orEmpty().lowercase(Locale.US)
            return when {
                os.contains("win") -> WINDOWS
                os.contains("nux") || os.contains("nix") -> LINUX
                else -> OTHER
            }
        }
    }
}

data class AppUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val publishedAt: String,
    val releasePageUrl: String,
    val windowsAssetUrl: String?,
    val windowsAssetName: String?,
    val linuxAssetUrl: String? = null,
    val linuxAssetName: String? = null,
    val isUpdateAvailable: Boolean
) {
    fun assetFor(platform: DesktopPlatform = DesktopPlatform.current()): Pair<String, String>? = when (platform) {
        DesktopPlatform.WINDOWS -> if (windowsAssetUrl != null && windowsAssetName != null) windowsAssetUrl to windowsAssetName else null
        DesktopPlatform.LINUX -> if (linuxAssetUrl != null && linuxAssetName != null) linuxAssetUrl to linuxAssetName else null
        DesktopPlatform.OTHER -> null
    }

    val preferredOpenUrl: String
        get() = assetFor()?.first ?: releasePageUrl
}

sealed class UpdateCheckResult {
    data class Available(val info: AppUpdateInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String, val latestVersion: String) : UpdateCheckResult()
    data class NoReleasesYet(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

/**
 * Privacy-first GitHub Releases update checker & in-place installer for Windows and Linux.
 *
 * Security guarantees:
 * - Strictly HTTPS-only against `api.github.com` and allowlisted GitHub release asset hosts.
 * - Redirects are disabled at the HTTP client layer; download redirects (up to 3 hops) are
 *   manually validated so every hop stays HTTPS on allowlisted GitHub domains.
 * - Zero PII, zero API tokens, zero telemetry identifiers sent.
 * - Windows MSI uses a fixed `upgradeUuid` so installing a newer MSI automatically removes
 *   the older version after closing the running app window.
 */
object GitHubUpdateChecker {
    private const val ALLOWED_API_HOST = "api.github.com"
    private const val MAX_DOWNLOAD_BYTES = 250L * 1024L * 1024L // 250 MB safety cap
    private const val MAX_REDIRECT_HOPS = 3

    private val ALLOWED_RELEASE_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )
    private const val LATEST_RELEASE_API_URL =
        "https://api.github.com/repos/$SKYPULSE_GITHUB_OWNER/$SKYPULSE_GITHUB_REPO/releases/latest"
    const val RELEASES_PAGE_URL =
        "https://github.com/$SKYPULSE_GITHUB_OWNER/$SKYPULSE_GITHUB_REPO/releases"

    private val apiClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor { chain ->
            val req = chain.request()
            if (!req.url.isHttps || !req.url.host.equals(ALLOWED_API_HOST, ignoreCase = true)) {
                throw IOException("Blocked disallowed update check request")
            }
            chain.proceed(req)
        }
        .build()

    private val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor { chain ->
            val req = chain.request()
            if (!req.url.isHttps || req.url.host.lowercase(Locale.US) !in ALLOWED_RELEASE_HOSTS) {
                throw IOException("Blocked disallowed installer download host")
            }
            chain.proceed(req)
        }
        .build()

    suspend fun checkForUpdates(
        currentVersion: String = SKYPULSE_DESKTOP_VERSION
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(LATEST_RELEASE_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "SkyPulseWeatherDesktop/$currentVersion")
                .build()

            apiClient.newCall(request).execute().use { response ->
                when (response.code) {
                    404 -> {
                        AppDebugLogger.info(DebugCategory.WEATHER, "Update check: no published GitHub releases yet")
                        return@withContext UpdateCheckResult.NoReleasesYet(currentVersion)
                    }
                    403, 429 -> {
                        AppDebugLogger.warn(DebugCategory.WEATHER, "Update check rate-limited (HTTP ${response.code})")
                        return@withContext UpdateCheckResult.Error(
                            "GitHub rate limit reached. Try again later or visit the releases page."
                        )
                    }
                    !in 200..299 -> {
                        AppDebugLogger.warn(DebugCategory.WEATHER, "Update check returned HTTP ${response.code}")
                        return@withContext UpdateCheckResult.Error("GitHub returned HTTP ${response.code}.")
                    }
                }

                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext UpdateCheckResult.Error("Empty response from GitHub.")
                }
                parseLatestReleaseJson(body, currentVersion)
            }
        } catch (e: Exception) {
            AppDebugLogger.warn(DebugCategory.WEATHER, "Update check failed: ${e.javaClass.simpleName}")
            UpdateCheckResult.Error("Could not reach GitHub to check for updates.")
        }
    }

    /**
     * Downloads the platform installer (`.msi`/`.exe` on Windows, `.deb`/`.AppImage` on Linux)
     * from validated GitHub release URLs, schedules a detached installer launch that waits briefly
     * for this process to exit, and signals the caller to close the app window.
     */
    suspend fun downloadAndScheduleInstall(
        info: AppUpdateInfo,
        platform: DesktopPlatform = DesktopPlatform.current(),
        onProgress: (String) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        val (rawUrl, rawName) = info.assetFor(platform)
            ?: return@withContext Result.failure(
                IllegalStateException("No installer asset found for $platform in v${info.latestVersion}.")
            )
        val safeUrl = sanitizeGitHubUrl(rawUrl)
            ?: return@withContext Result.failure(SecurityException("Blocked non-GitHub installer URL."))
        val safeName = rawName.replace(Regex("[^A-Za-z0-9._\\- ]"), "_").trim().ifBlank {
            if (platform == DesktopPlatform.WINDOWS) "SkyPulse-Update.msi" else "SkyPulse-Update.deb"
        }

        try {
            onProgress("Downloading $safeName...")
            val tempDir = Files.createTempDirectory("skypulse-update-").toFile()
            val targetFile = File(tempDir, safeName)

            val downloaded = downloadWithValidatedRedirects(safeUrl, targetFile, onProgress)
            if (!downloaded) {
                targetFile.delete()
                return@withContext Result.failure(IOException("Failed to download installer."))
            }

            onProgress("Launching installer and closing SkyPulse...")
            val launched = launchDetachedInstaller(targetFile, platform)
            if (!launched) {
                return@withContext Result.failure(IOException("Downloaded update to ${targetFile.absolutePath}, but could not launch installer."))
            }

            AppDebugLogger.info(DebugCategory.WEATHER, "Scheduled in-place update install for v${info.latestVersion}")
            Result.success(targetFile)
        } catch (e: Exception) {
            AppDebugLogger.warn(DebugCategory.WEATHER, "Update download/install failed: ${e.javaClass.simpleName}")
            Result.failure(e)
        }
    }

    private fun downloadWithValidatedRedirects(
        startUrl: String,
        targetFile: File,
        onProgress: (String) -> Unit
    ): Boolean {
        var currentUrl = startUrl
        for (hop in 0..MAX_REDIRECT_HOPS) {
            val safe = sanitizeGitHubUrl(currentUrl) ?: throw SecurityException("Blocked redirect to untrusted host.")
            val req = Request.Builder()
                .url(safe)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "SkyPulseWeatherDesktop/$SKYPULSE_DESKTOP_VERSION")
                .build()

            downloadClient.newCall(req).execute().use { resp ->
                if (resp.code in 301..308) {
                    val location = resp.header("Location")?.trim().orEmpty()
                    if (location.isEmpty()) throw IOException("Redirect missing Location header.")
                    currentUrl = location
                    return@use
                }
                if (!resp.isSuccessful) {
                    throw IOException("Installer download returned HTTP ${resp.code}.")
                }
                val body = resp.body ?: throw IOException("Empty installer response.")
                val totalBytes = body.contentLength()
                if (totalBytes > MAX_DOWNLOAD_BYTES) {
                    throw IOException("Installer exceeds safety size limit.")
                }

                targetFile.outputStream().use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(16 * 1024)
                        var bytesReadTotal = 0L
                        var lastPct = -1
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            bytesReadTotal += read
                            if (bytesReadTotal > MAX_DOWNLOAD_BYTES) {
                                throw IOException("Installer download exceeded size limit.")
                            }
                            out.write(buffer, 0, read)
                            if (totalBytes > 0) {
                                val pct = ((bytesReadTotal * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastPct && pct % 5 == 0) {
                                    lastPct = pct
                                    onProgress("Downloading update... $pct%")
                                }
                            }
                        }
                    }
                }
                return targetFile.exists() && targetFile.length() > 0L
            }
        }
        throw IOException("Too many redirects while downloading installer.")
    }

    private fun launchDetachedInstaller(installerFile: File, platform: DesktopPlatform): Boolean {
        val absPath = installerFile.absolutePath
        val lowerName = installerFile.name.lowercase(Locale.US)
        return runCatching {
            when (platform) {
                DesktopPlatform.WINDOWS -> {
                    val escapedPath = absPath.replace("'", "''")
                    val cmd = if (lowerName.endsWith(".msi")) {
                        // Wait 2s for SkyPulse window to close, then run MSI in passive upgrade mode
                        "Start-Sleep -Seconds 2; Start-Process -FilePath 'msiexec.exe' -ArgumentList '/i \"$escapedPath\" /passive /norestart'"
                    } else {
                        "Start-Sleep -Seconds 2; Start-Process -FilePath '$escapedPath'"
                    }
                    ProcessBuilder("powershell.exe", "-NoProfile", "-WindowStyle", "Hidden", "-Command", cmd)
                        .start()
                    true
                }
                DesktopPlatform.LINUX -> {
                    val escapedPath = absPath.replace("'", "'\\''")
                    val script = when {
                        lowerName.endsWith(".deb") ->
                            "sleep 2; if command -v pkexec >/dev/null 2>&1; then pkexec dpkg -i '$escapedPath'; else xdg-open '$(dirname '$escapedPath')'; fi"
                        lowerName.endsWith(".appimage") -> {
                            val currentAppImage = System.getenv("APPIMAGE")?.takeIf { it.isNotBlank() }
                            if (currentAppImage != null) {
                                val escapedTarget = currentAppImage.replace("'", "'\\''")
                                "sleep 2; chmod +x '$escapedPath'; mv -f '$escapedPath' '$escapedTarget'; nohup '$escapedTarget' >/dev/null 2>&1 &"
                            } else {
                                "sleep 2; chmod +x '$escapedPath'; nohup '$escapedPath' >/dev/null 2>&1 &"
                            }
                        }
                        else -> "sleep 2; xdg-open '$escapedPath'"
                    }
                    ProcessBuilder("sh", "-c", script).start()
                    true
                }
                DesktopPlatform.OTHER -> false
            }
        }.getOrDefault(false)
    }

    internal fun parseLatestReleaseJson(
        rawJson: String,
        currentVersion: String = SKYPULSE_DESKTOP_VERSION
    ): UpdateCheckResult {
        return runCatching {
            val json = JSONObject(rawJson)
            val tagName = json.optString("tag_name", "").trim()
            if (tagName.isEmpty()) {
                return@runCatching UpdateCheckResult.Error("Release tag missing in GitHub response.")
            }

            val latestClean = normalizeVersion(tagName)
            val releaseTitle = json.optString("name", tagName).ifBlank { tagName }.take(80)
            val releaseNotes = json.optString("body", "").trim().take(600)
            val publishedAt = json.optString("published_at", "").take(10)

            val rawHtmlUrl = json.optString("html_url", "").trim()
            val safeHtmlUrl = sanitizeGitHubUrl(rawHtmlUrl) ?: RELEASES_PAGE_URL

            val assets = json.optJSONArray("assets")
            val (winUrl, winName) = findPreferredAsset(assets, listOf(".msi", ".exe"))
            val (linuxUrl, linuxName) = findPreferredAsset(assets, listOf(".deb", ".appimage"))

            val isNewer = compareVersions(latestClean, currentVersion) > 0
            if (!isNewer) {
                return@runCatching UpdateCheckResult.UpToDate(
                    currentVersion = normalizeVersion(currentVersion),
                    latestVersion = latestClean
                )
            }

            UpdateCheckResult.Available(
                AppUpdateInfo(
                    currentVersion = normalizeVersion(currentVersion),
                    latestVersion = latestClean,
                    releaseTitle = releaseTitle,
                    releaseNotes = releaseNotes,
                    publishedAt = publishedAt,
                    releasePageUrl = safeHtmlUrl,
                    windowsAssetUrl = winUrl,
                    windowsAssetName = winName,
                    linuxAssetUrl = linuxUrl,
                    linuxAssetName = linuxName,
                    isUpdateAvailable = true
                )
            )
        }.getOrElse {
            UpdateCheckResult.Error("Could not parse GitHub release metadata.")
        }
    }

    private fun findPreferredAsset(
        assets: JSONArray?,
        extensions: List<String>
    ): Pair<String?, String?> {
        if (assets == null) return null to null
        for (ext in extensions) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "").trim()
                val dl = sanitizeGitHubUrl(asset.optString("browser_download_url", ""))
                if (name.lowercase(Locale.US).endsWith(ext) && dl != null) {
                    return dl to name.take(96)
                }
            }
        }
        return null to null
    }

    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore("-").substringBefore("+")

    fun compareVersions(a: String, b: String): Int {
        val partsA = normalizeVersion(a).split(".").map { it.toIntOrNull() ?: 0 }
        val partsB = normalizeVersion(b).split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(partsA.size, partsB.size, 3)
        for (i in 0 until maxLen) {
            val va = partsA.getOrElse(i) { 0 }
            val vb = partsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    fun sanitizeGitHubUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.US)
            val host = uri.host?.lowercase(Locale.US).orEmpty()
            if (scheme != "https" || host !in ALLOWED_RELEASE_HOSTS || uri.userInfo != null) {
                null
            } else {
                uri.toASCIIString()
            }
        }.getOrNull()
    }

    fun openInBrowser(url: String): Boolean {
        val safeUrl = sanitizeGitHubUrl(url) ?: return false
        return runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI(safeUrl))
                true
            } else if (DesktopPlatform.current() == DesktopPlatform.LINUX) {
                ProcessBuilder("xdg-open", safeUrl).start()
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }
}
