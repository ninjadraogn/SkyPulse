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
import com.example.desktop.platform.DesktopDeviceSync
import com.example.desktop.platform.DesktopLocalTuningStore
import com.example.desktop.platform.DesktopOfflineWeatherCache
import com.example.desktop.platform.DesktopOs
import com.example.desktop.platform.DesktopPlatform
import com.example.desktop.platform.DeviceSyncBundle
import com.example.desktop.platform.GitHubUpdateChecker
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
    fun deviceSync_encryptsRoundTripsRejectsWrongPassphraseAndMergesCities() {
        val bundle = DeviceSyncBundle(
            savedLocations = listOf(
                com.example.data.weather.GeoLocation("Seattle", "Washington", "United States", 47.61, -122.33),
                com.example.data.weather.GeoLocation("Denver", "Colorado", "United States", 39.74, -104.99)
            ),
            useFahrenheit = false,
            useMph = false,
            darkTheme = true,
            autoCheckUpdates = true
        )

        val codeRes = DesktopDeviceSync.encryptToSyncCode(bundle, "my-sync-pass")
        assertTrue(codeRes.isSuccess)
        val syncCode = codeRes.getOrThrow()
        assertTrue(syncCode.startsWith(DesktopDeviceSync.SYNC_PREFIX))
        assertFalse(syncCode.contains("Seattle"))
        assertFalse(syncCode.contains("Denver"))

        val decodedRes = DesktopDeviceSync.decryptFromSyncCode(syncCode, "my-sync-pass")
        assertTrue(decodedRes.isSuccess)
        val decoded = decodedRes.getOrThrow()
        assertEquals(2, decoded.savedLocations.size)
        assertEquals("Seattle", decoded.savedLocations[0].name)
        assertEquals(false, decoded.useFahrenheit)
        assertEquals(false, decoded.useMph)

        assertTrue(DesktopDeviceSync.decryptFromSyncCode(syncCode, "wrong-pass").isFailure)

        val tampered = syncCode.dropLast(2) + (if (syncCode.endsWith("AA")) "BB" else "AA")
        assertTrue(DesktopDeviceSync.decryptFromSyncCode(tampered, "my-sync-pass").isFailure)

        val existing = listOf(
            com.example.data.weather.GeoLocation("Seattle", "Washington", "United States", 47.61, -122.33)
        )
        val merged = DesktopDeviceSync.mergeLocations(existing, decoded.savedLocations)
        assertEquals(2, merged.size)

        val tempFile = java.io.File.createTempFile("skypulse-sync-test-", ".skypulse")
        tempFile.deleteOnExit()
        assertTrue(DesktopDeviceSync.exportToFile(tempFile, bundle, "file-pass").isSuccess)
        val fromFile = DesktopDeviceSync.importFromFile(tempFile, "file-pass")
        assertTrue(fromFile.isSuccess)
        assertEquals(2, fromFile.getOrThrow().savedLocations.size)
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

    @Test
    fun visualThemePreference_persistsAllThreeThemesAndMapsTokensCleanly() {
        val paths = WindowsAppDataPaths.createTempForTest("skypulse-theme-")
        val tuning = DesktopLocalTuningStore(WindowsJsonStore(paths.settingsFile))

        assertNull(tuning.loadVisualThemeName())
        com.example.desktop.ui.theme.DesktopVisualTheme.entries.forEach { theme ->
            tuning.saveVisualThemeName(theme.name)
            assertEquals(theme.name, tuning.loadVisualThemeName())
            val tokens = com.example.desktop.ui.theme.tokensForTheme(theme)
            assertEquals(theme, tokens.theme)
        }
        assertTrue(com.example.desktop.ui.theme.DesktopVisualTheme.ATMOSPHERIC_GLASS.isDark)
        assertTrue(com.example.desktop.ui.theme.DesktopVisualTheme.AERO_TELEMETRY.isDark)
        assertFalse(com.example.desktop.ui.theme.DesktopVisualTheme.DAYLIGHT_NORDIC.isDark)

        paths.wipeAllFiles()
    }

    @Test
    fun modularWorkspace_supportsDragReorderHideAddResizeAndJsonRoundTrip() {
        val paths = WindowsAppDataPaths.createTempForTest("skypulse-modular-")
        val tuning = DesktopLocalTuningStore(WindowsJsonStore(paths.settingsFile))

        var cfg = com.example.desktop.state.ModularWorkspaceConfig()
        assertEquals(com.example.desktop.state.DashboardWorkspacePreset.COMMUTER, cfg.activePreset)
        assertTrue(cfg.activeSlots.any { it.id == com.example.desktop.state.DashboardModuleId.HERO })

        // Drag-reorder WIND_COMPASS to HERO's position
        cfg = cfg.moveSlot(
            com.example.desktop.state.DashboardModuleId.WIND_COMPASS,
            com.example.desktop.state.DashboardModuleId.HERO
        )
        assertEquals(com.example.desktop.state.DashboardModuleId.WIND_COMPASS, cfg.activeSlots.first().id)

        // Hide COMMUTE and verify it moves to Widget Library
        cfg = cfg.removeModule(com.example.desktop.state.DashboardModuleId.COMMUTE)
        assertFalse(cfg.activeSlots.any { it.id == com.example.desktop.state.DashboardModuleId.COMMUTE })
        assertTrue(com.example.desktop.state.DashboardModuleId.COMMUTE in cfg.availableModulesToAdd)

        // Resize WIND_COMPASS (1 -> 2) and add STATIONS back
        cfg = cfg.cycleSpan(com.example.desktop.state.DashboardModuleId.WIND_COMPASS)
        assertEquals(2, cfg.activeSlots.first { it.id == com.example.desktop.state.DashboardModuleId.WIND_COMPASS }.span)
        cfg = cfg.addModule(com.example.desktop.state.DashboardModuleId.STATIONS)
        assertTrue(cfg.activeSlots.any { it.id == com.example.desktop.state.DashboardModuleId.STATIONS })

        // Persist & reload cleanly via DesktopLocalTuningStore
        tuning.saveModularWorkspaceJson(cfg.toJsonString())
        val reloaded = com.example.desktop.state.ModularWorkspaceConfig.fromJsonString(tuning.loadModularWorkspaceJson())
        assertEquals(cfg.activePreset, reloaded.activePreset)
        assertEquals(cfg.activeSlots, reloaded.activeSlots)

        paths.wipeAllFiles()
    }
}
