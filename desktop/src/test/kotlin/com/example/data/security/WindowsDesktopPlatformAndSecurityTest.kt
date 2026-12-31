package com.example.data.security

import com.example.data.debug.AppDebugLogger
import com.example.data.mesh.DesktopPeerRelayCache
import com.example.data.mesh.EncryptedWeatherMeshCrypto
import com.example.data.mesh.MeshQrCodeEncoder
import com.example.data.weather.CommunityNetworkCredentials
import com.example.data.weather.CommunityNetworkId
import com.example.data.weather.SecureAiKeyStore
import com.example.data.weather.SecureCommunityCredentialStore
import com.example.data.weather.SecureMeshPassphraseStore
import com.example.data.weather.SecurePwsCredentialStore
import com.example.desktop.platform.CloudSyncedPreferences
import com.example.desktop.platform.DesktopAuthSession
import com.example.desktop.platform.DesktopCloudSyncConfig
import com.example.desktop.platform.DesktopFirestoreSyncClient
import com.example.desktop.platform.DesktopGoogleAuthClient
import com.example.desktop.platform.DesktopLocalTuningStore
import com.example.desktop.platform.DesktopOfflineWeatherCache
import com.example.desktop.platform.DesktopOs
import com.example.desktop.platform.DesktopPlatform
import com.example.desktop.platform.GitHubUpdateChecker
import com.example.desktop.platform.SecureDesktopAuthStore
import com.example.desktop.platform.UpdateCheckResult
import com.example.desktop.platform.WindowsAppDataPaths
import com.example.desktop.platform.WindowsDpapiSecretStore
import com.example.desktop.platform.WindowsJsonStore
import com.example.desktop.platform.WindowsLocationProvider
import com.example.desktop.platform.WindowsToastNotifier
import java.awt.TrayIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WindowsDesktopPlatformAndSecurityTest {

    @Test
    fun dpapiSecretStore_encryptsAtRestWithoutPlaintextLeakAndWipesCleanly() {
        val paths = WindowsAppDataPaths.createTempForTest("skypulse-dpapi-")
        val secretStore = WindowsDpapiSecretStore(paths)

        val secretToken = "sk-test-secret-token-987654321"
        assertTrue(secretStore.putSecret("test_api_key", secretToken))
        assertTrue(secretStore.hasSecret("test_api_key"))

        // Verify raw file on disk does NOT contain plaintext secret
        val diskFile = secretStore.secretFileFor("test_api_key")
        assertTrue(diskFile.exists())
        val rawDiskText = diskFile.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse("DPAPI blob must never contain plaintext secret", rawDiskText.contains(secretToken))

        // Verify round-trip decryption
        assertEquals(secretToken, secretStore.getSecret("test_api_key"))

        // Verify clearAll wipes secret
        secretStore.clearAll()
        assertFalse(secretStore.hasSecret("test_api_key"))
        assertNull(secretStore.getSecret("test_api_key"))
    }

    @Test
    fun allCredentialStores_roundTripThroughWindowsDpapiAndWipeCleanly() {
        val paths = WindowsAppDataPaths.createTempForTest("skypulse-creds-")
        val secrets = WindowsDpapiSecretStore(paths)

        val communityStore = SecureCommunityCredentialStore(secrets)
        val pwsStore = SecurePwsCredentialStore(secrets)
        val aiStore = SecureAiKeyStore(secrets)
        val meshStore = SecureMeshPassphraseStore(secrets)

        assertTrue(
            communityStore.saveCredentials(
                CommunityNetworkId.SYNOPTIC_CWOP,
                CommunityNetworkCredentials(primaryKey = "synoptic-token-123456")
            )
        )
        assertEquals(
            "synoptic-token-123456",
            communityStore.loadCredentials(CommunityNetworkId.SYNOPTIC_CWOP)?.primaryKey
        )

        assertTrue(pwsStore.saveCredentials("pws-key-abcdef", "pws-app-999999"))
        assertEquals("pws-key-abcdef", pwsStore.loadCredentials().apiKey)
        assertEquals("pws-app-999999", pwsStore.loadCredentials().applicationKey)

        assertTrue(aiStore.saveApiKey("sk-custom-ai-key-555555"))
        assertEquals("sk-custom-ai-key-555555", aiStore.loadApiKey())

        assertTrue(meshStore.savePassphrase("circle-secret-passphrase"))
        assertEquals("circle-secret-passphrase", meshStore.loadPassphrase())

        // One-tap full wipe
        assertTrue(paths.wipeAllFiles())
        assertNull(communityStore.loadCredentials(CommunityNetworkId.SYNOPTIC_CWOP))
        assertFalse(pwsStore.hasCredentials())
        assertFalse(aiStore.hasApiKey())
        assertFalse(meshStore.hasPassphrase())
    }

    @Test
    fun debugLogger_redactsEmailsTokensPacketsPassphrasesAndExactCoordinates() {
        val raw = "user@example.com token=secret123 Bearer abcdef1234567890 SKYPULSE2.abcDEF123_-= 47.60621,-122.33207"
        val sanitized = AppDebugLogger.sanitize(raw)
        assertFalse(sanitized.contains("user@example.com"))
        assertFalse(sanitized.contains("secret123"))
        assertFalse(sanitized.contains("abcdef1234567890"))
        assertFalse(sanitized.contains("SKYPULSE2.abcDEF123_-="))
        assertFalse(sanitized.contains("47.60621"))
        assertTrue(sanitized.contains("[redacted-email]"))
        assertTrue(sanitized.contains("[redacted-coords]"))
    }

    @Test
    fun meshQrCodeEncoder_generatesValidBufferedImageForCompactPacket() {
        val packet = EncryptedWeatherMeshCrypto.exportPortablePacket(
            latitude = 47.6062,
            longitude = -122.3321,
            conditionLabel = "Rain",
            tempFeelDelta = "Spot On",
            circlePassphrase = "desktop-qr-test"
        )
        val img = MeshQrCodeEncoder.encodeToBufferedImage(packet, sizePx = 256)
        assertNotNull(img)
        assertEquals(256, img!!.width)
        assertEquals(256, img.height)
    }

    @Test
    fun desktopPeerRelayCache_andLocalTuningStore_wipeCleanly() {
        val paths = WindowsAppDataPaths.createTempForTest("skypulse-wipe-")
        val tuning = DesktopLocalTuningStore(WindowsJsonStore(paths.settingsFile))
        val cache = DesktopOfflineWeatherCache(WindowsJsonStore(paths.offlineCacheFile))
        val relay = DesktopPeerRelayCache(WindowsJsonStore(paths.peerRelayCacheFile))

        tuning.saveUseFahrenheit(false)
        relay.savePacket("SKYPULSE2.dummyPacketPayload")
        assertEquals(false, tuning.loadUseFahrenheit())
        assertEquals(1, relay.loadRecentPackets().size)

        tuning.clearAll()
        cache.clearAll()
        relay.clearAll()
        paths.wipeAllFiles()

        assertEquals(true, tuning.loadUseFahrenheit())
        assertEquals(0, relay.loadRecentPackets().size)
    }

    @Test
    fun desktopMainSources_containZeroCleartextHttpUrlsAndZeroHardcodedSecrets() {
        val mainDir = File("src/main/kotlin")
        assertTrue("Expected desktop src/main/kotlin directory", mainDir.exists())
        val violations = mutableListOf<String>()
        val httpPattern = Regex("""http://(?!localhost|127\.0\.0\.1)[A-Za-z0-9]""")
        val secretPattern = Regex("""(AIza[0-9A-Za-z_\-]{20,}|sk-[A-Za-z0-9]{20,})""")

        mainDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            val text = file.readText()
            if (file.name != "PublicRepoPrivacyChecker.kt" && file.name != "AppDebugLogger.kt") {
                if (httpPattern.containsMatchIn(text)) {
                    violations.add("Cleartext http:// in ${file.path}")
                }
                if (secretPattern.containsMatchIn(text)) {
                    violations.add("Hardcoded secret pattern in ${file.path}")
                }
            }
        }
        assertEquals("Security scan violations found: $violations", emptyList<String>(), violations)
    }

    @Test
    fun githubUpdateChecker_comparesSemverAndParsesReleasesSafely() {
        assertTrue(GitHubUpdateChecker.compareVersions("v1.1.0", "1.0.0") > 0)
        assertTrue(GitHubUpdateChecker.compareVersions("1.10.0", "1.2.9") > 0)
        assertEquals(0, GitHubUpdateChecker.compareVersions("v1.0.0", "1.0.0"))
        assertTrue(GitHubUpdateChecker.compareVersions("0.9.5", "1.0.0") < 0)

        val releaseJson = """
            {
              "tag_name": "v1.2.0",
              "name": "SkyPulse v1.2.0",
              "body": "Improved radar tiles and consensus weighting.",
              "published_at": "2027-01-15T12:00:00Z",
              "html_url": "https://github.com/ninjadraogn/SkyPulse/releases/tag/v1.2.0",
              "assets": [
                {
                  "name": "SkyPulse-Weather-1.2.0.msi",
                  "browser_download_url": "https://github.com/ninjadraogn/SkyPulse/releases/download/v1.2.0/SkyPulse-Weather-1.2.0.msi"
                },
                {
                  "name": "skypulse-weather_1.2.0_amd64.deb",
                  "browser_download_url": "https://github.com/ninjadraogn/SkyPulse/releases/download/v1.2.0/skypulse-weather_1.2.0_amd64.deb"
                }
              ]
            }
        """.trimIndent()

        val result = GitHubUpdateChecker.parseLatestReleaseJson(releaseJson, currentVersion = "1.1.0")
        assertTrue(result is UpdateCheckResult.Available)
        val info = (result as UpdateCheckResult.Available).info
        assertEquals("1.2.0", info.latestVersion)
        assertEquals("SkyPulse-Weather-1.2.0.msi", info.windowsAssetName)
        assertEquals("skypulse-weather_1.2.0_amd64.deb", info.linuxAssetName)
        assertEquals(
            "SkyPulse-Weather-1.2.0.msi",
            info.assetFor(com.example.desktop.platform.DesktopOs.WINDOWS)?.second
        )
        assertEquals(
            "skypulse-weather_1.2.0_amd64.deb",
            info.assetFor(com.example.desktop.platform.DesktopOs.LINUX)?.second
        )
        assertTrue(info.preferredOpenUrl.endsWith(".msi") || info.preferredOpenUrl.endsWith(".deb"))

        val sameVersion = GitHubUpdateChecker.parseLatestReleaseJson(releaseJson, currentVersion = "1.2.0")
        assertTrue(sameVersion is UpdateCheckResult.UpToDate)

        // Reject unsafe or non-GitHub URLs
        assertNull(GitHubUpdateChecker.sanitizeGitHubUrl("http://github.com/ninjadraogn/SkyPulse/releases"))
        assertNull(GitHubUpdateChecker.sanitizeGitHubUrl("https://evil.example.com/SkyPulse.msi"))
        assertNull(GitHubUpdateChecker.sanitizeGitHubUrl("https://user:pass@github.com/ninjadraogn/SkyPulse"))
        assertNotNull(GitHubUpdateChecker.sanitizeGitHubUrl("https://github.com/ninjadraogn/SkyPulse/releases"))
    }

    @Test
    fun googleAuthAndFirestoreSync_handlePkceEncodingAndEncryptedSessionWipe() {
        val verifier = DesktopGoogleAuthClient.generateCodeVerifier()
        val challenge = DesktopGoogleAuthClient.computeCodeChallengeS256(verifier)
        assertTrue(verifier.length >= 43)
        assertTrue(challenge.isNotBlank())
        assertFalse(challenge.contains("="))

        val authUrl = DesktopGoogleAuthClient.buildAuthorizationUrl(
            clientId = "123456.apps.googleusercontent.com",
            redirectUri = "http://127.0.0.1:54321/callback",
            codeChallenge = challenge,
            state = "csrfState123"
        )
        assertTrue(authUrl.startsWith("https://accounts.google.com/o/oauth2/v2/auth"))
        assertTrue(authUrl.contains("code_challenge_method=S256"))
        assertTrue(authUrl.contains("state=csrfState123"))

        val parsed = DesktopGoogleAuthClient.parseCallbackQuery("GET /callback?code=abc123&state=csrfState123 HTTP/1.1")
        assertEquals("abc123", parsed["code"])
        assertEquals("csrfState123", parsed["state"])

        val prefDoc = DesktopFirestoreSyncClient.encodePreferencesDocument(
            uid = "uid-test-1",
            prefs = CloudSyncedPreferences(useFahrenheit = false, useMph = false, voiceAutoRead = true, alertLevel = "SEVERE")
        )
        val parsedPrefs = DesktopFirestoreSyncClient.parsePreferencesFields(prefDoc.getJSONObject("fields"))
        assertEquals(false, parsedPrefs.useFahrenheit)
        assertEquals(false, parsedPrefs.useMph)
        assertEquals(true, parsedPrefs.voiceAutoRead)
        assertEquals("SEVERE", parsedPrefs.alertLevel)

        val loc = com.example.data.weather.GeoLocation("Seattle", "Washington", "United States", 47.61, -122.33)
        val locDoc = DesktopFirestoreSyncClient.encodeLocationDocument("uid-test-1", loc)
        val parsedLoc = DesktopFirestoreSyncClient.parseLocationFields(locDoc.getJSONObject("fields"))
        assertNotNull(parsedLoc)
        assertEquals("Seattle", parsedLoc!!.name)
        assertEquals(47.61, parsedLoc.latitude, 0.001)

        // Verify encrypted auth store round-trip & wipe
        val paths = WindowsAppDataPaths.createTempForTest("skypulse-auth-")
        val authStore = SecureDesktopAuthStore(WindowsDpapiSecretStore(paths))
        assertTrue(authStore.saveConfig(DesktopCloudSyncConfig("cid", "key", "proj", "(default)")))
        assertTrue(authStore.saveSession(DesktopAuthSession("uid-1", "id-tok", "ref-tok", Long.MAX_VALUE, "Google Account")))
        assertEquals("uid-1", authStore.loadSession()?.uid)
        assertEquals("proj", authStore.loadConfig().firebaseProjectId)
        authStore.clearAll()
        assertNull(authStore.loadSession())
        assertFalse(authStore.loadConfig().isConfigured)
    }

    @Test
    fun linuxPlatformAdapters_xdgPathsSecretStoreNotifyGeoClueAndReleaseAssetsWorkCleanly() {
        // OS detection
        assertEquals(DesktopOs.LINUX, DesktopPlatform.detectOs("Linux"))
        assertEquals(DesktopOs.WINDOWS, DesktopPlatform.detectOs("Windows 11"))
        assertEquals(DesktopOs.MACOS, DesktopPlatform.detectOs("Mac OS X"))

        // XDG config path resolution on Linux
        val xdgRoot = WindowsAppDataPaths.resolveDefaultRootDir(
            os = DesktopOs.LINUX,
            env = mapOf("XDG_CONFIG_HOME" to "/tmp/custom-xdg"),
            userHome = "/home/tester"
        )
        assertTrue(xdgRoot.path.replace('\\', '/').endsWith("/tmp/custom-xdg/skypulse"))

        val defaultLinuxRoot = WindowsAppDataPaths.resolveDefaultRootDir(
            os = DesktopOs.LINUX,
            env = emptyMap(),
            userHome = "/home/tester"
        )
        assertTrue(defaultLinuxRoot.path.replace('\\', '/').endsWith("/home/tester/.config/skypulse"))

        // Linux AES-256-GCM secret store round-trip & no plaintext on disk
        val paths = WindowsAppDataPaths.createTempForTest("skypulse-linux-sec-")
        val linuxSecrets = WindowsDpapiSecretStore(
            paths = paths,
            isWindowsOs = false,
            isLinuxOs = true,
            enableLinuxSecretService = false
        )
        val token = "linux-pws-secret-token-424242"
        assertTrue(linuxSecrets.putSecret("linux_pws_key", token))
        assertEquals(token, linuxSecrets.getSecret("linux_pws_key"))
        val rawBlob = linuxSecrets.secretFileFor("linux_pws_key").readBytes().toString(Charsets.ISO_8859_1)
        assertFalse("Encrypted Linux secret blob must never contain plaintext", rawBlob.contains(token))
        linuxSecrets.clearAll()
        assertNull(linuxSecrets.getSecret("linux_pws_key"))

        // Linux notify-send command formatting & option-injection safety ("--")
        val cmd = WindowsToastNotifier.buildLinuxNotifySendCommand(
            title = "-v Severe\nStorm",
            body = "Take shelter\r\nnow",
            messageType = TrayIcon.MessageType.ERROR
        )
        assertEquals("notify-send", cmd[0])
        assertTrue(cmd.contains("--urgency=critical"))
        assertEquals("--", cmd[3])
        assertEquals("-v Severe Storm", cmd[4])
        assertEquals("Take shelter now", cmd[5])

        // GeoClue2 where-am-i output parser
        val geoSample = """
            Client object: /org/freedesktop/GeoClue2/Client/1
            New location:
            Latitude:    47.606200°
            Longitude:   -122.332100°
            Accuracy:    120.0 meters
        """.trimIndent()
        val coords = WindowsLocationProvider.parseGeoClueOutput(geoSample)
        assertNotNull(coords)
        assertEquals(47.6062, coords!!.first, 0.0001)
        assertEquals(-122.3321, coords.second, 0.0001)

        // GitHub release parser selects Linux .deb / .AppImage asset when targetOs == LINUX
        val linuxReleaseJson = """
            {
              "tag_name": "v1.3.0",
              "name": "SkyPulse v1.3.0",
              "body": "Linux & Windows desktop release.",
              "published_at": "2027-02-01T12:00:00Z",
              "html_url": "https://github.com/ninjadraogn/SkyPulse/releases/tag/v1.3.0",
              "assets": [
                {
                  "name": "SkyPulse-Weather-1.3.0.msi",
                  "browser_download_url": "https://github.com/ninjadraogn/SkyPulse/releases/download/v1.3.0/SkyPulse-Weather-1.3.0.msi"
                },
                {
                  "name": "skypulse-weather_1.3.0-1_amd64.deb",
                  "browser_download_url": "https://github.com/ninjadraogn/SkyPulse/releases/download/v1.3.0/skypulse-weather_1.3.0-1_amd64.deb"
                }
              ]
            }
        """.trimIndent()
        val linuxRes = GitHubUpdateChecker.parseLatestReleaseJson(
            rawJson = linuxReleaseJson,
            currentVersion = "1.0.0"
        )
        assertTrue(linuxRes is UpdateCheckResult.Available)
        val linuxInfo = (linuxRes as UpdateCheckResult.Available).info
        assertEquals("skypulse-weather_1.3.0-1_amd64.deb", linuxInfo.linuxAssetName)
        assertEquals("skypulse-weather_1.3.0-1_amd64.deb", linuxInfo.assetFor(DesktopOs.LINUX)?.second)
        assertTrue(linuxInfo.assetFor(DesktopOs.LINUX)!!.first.endsWith(".deb"))
    }
}
