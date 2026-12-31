# SkyPulse Security Code & Engineering Practices (AntiGravity Handoff README)

This document defines the shared security architecture, coding standards, privacy guarantees, and verification practices used across **SkyPulse Weather** (`:app` on Android and `:desktop` on Windows & Linux). Keep both platforms aligned to this contract so changes pulled and pushed through GitHub remain secure, conflict-free, and safe for a public repository.

---

## 1. Repository Boundaries & Multi-Team Workflow

To keep two-way GitHub Pull/Push syncs clean between Android (AI Studio) and Desktop (AntiGravity):

- **Android module (`app/`)**: Managed in the Android workflow. Do not alter Android signing configs (`debug.keystore`, `debug.keystore.base64`, `signingConfigs`) or add product flavors.
- **Desktop module (`desktop/`)**: Managed by AntiGravity (Compose Multiplatform for Windows & Linux). Keep all desktop-only sources, assets, and tests isolated inside `desktop/`.
- **Shared contracts (root directory)**:
  - `ANTIGRAVITY_SECURITY_AND_PRACTICES.md` — This security & engineering standards guide.
  - `SECURITY.md` — Public vulnerability disclosure and high-level security posture.
  - `WINDOWS_PORT_HANDOFF.txt` — Detailed feature parity and Firebase/Firestore sync specification.
  - `firestore.rules`, `firebase-blueprint.json`, `firestore.test.js` — Source of truth for cloud sync schemas and access control.

Whenever either team changes a shared cloud sync field, wire protocol, or security rule, update the matching root contract file in the same commit.

---

## 2. Non-Negotiable Public-Repo & Zero-PII Rules

This repository may be public on GitHub. Every commit MUST satisfy all of the following:

1. **Zero Personal Information (PII)**: Never commit personal email addresses, real names, street addresses, phone numbers, personal station IDs, or exact home coordinates anywhere in code, tests, comments, or documentation.
2. **Zero Embedded Secrets**: Never hardcode API keys, OAuth client secrets, bearer tokens, Firebase private keys, mesh passphrases, or signing credentials.
3. **Ignored Local Artifacts**: Keep `.env`, `local.properties`, `*.jks`, `*.keystore`, `*.p12`, `*.pem`, `*.dpapi`, `.local.key`, `.fallback.key`, `*.apk`, `*.aab`, `*.msi`, `*.exe`, `*.deb`, `*.rpm`, and `*.AppImage` untracked in `.gitignore`.
4. **Sanitized Diagnostics (`AppDebugLogger`)**: Every diagnostic log message and error detail passes through `AppDebugLogger.sanitize()` before entering the in-memory ring buffer. It automatically redacts:
   - Email addresses (`[redacted-email]`)
   - API keys, Bearer tokens, and JWTs (`[redacted-token]`)
   - Encrypted mesh packets (`SKYPULSE1.` / `SKYPULSE2.` -> `[redacted-e2ee-packet]`)
   - Key-value secrets (`passphrase=`, `password=`, `secret=`, `api_key=`, `token=`)
   - Precise coordinates with 4+ decimal places (`[redacted-coords]`)
5. **Sanitized Exports**: Alert reports, privacy posture summaries, and exported settings profiles must never include API keys, passphrases, auth tokens, emails, or saved locations.

---

## 3. Security Code Architecture Map (Android <-> Desktop)

Every security control implemented on Android has an explicit counterpart on Desktop:

| Security Domain | Android (`app/`) | Desktop (`desktop/`) | Required Invariants |
|---|---|---|---|
| **Encrypted Credential Storage** | Android Keystore (`AES-256-GCM`) via `SecureAiKeyStore`, `SecurePwsCredentialStore`, `SecureCommunityCredentialStore`, `SecureMeshPassphraseStore` | `WindowsDpapiSecretStore` (Windows DPAPI `CurrentUser`; Linux Freedesktop Secret Service via `secret-tool` + `0600` `AES-256-GCM`) wrapping `SecureDesktopStores` & `SecureDesktopAuthStore` | Never store secrets in plaintext JSON or unencrypted preferences; zero temporary plaintext byte arrays after encryption/decryption; atomic temp-file writes with owner-only permissions (`0600` files / `0700` dirs on POSIX). |
| **Backup & Cloud-Drive Isolation** | `backup_rules.xml` & `data_extraction_rules.xml` exclude all 8 SharedPreferences files from Auto Backup & device-to-device transfer | `WindowsAppDataPaths` writes strictly to `%APPDATA%\SkyPulse` (Windows) or `$XDG_CONFIG_HOME/skypulse` (Linux) — never OneDrive, Documents, or Desktop | Local caches and credentials never leak silently into OS cloud backups. |
| **One-Tap Wipe** | Settings -> **Wipe All Local Data** clears all preferences, caches, alert history, logs, and Keystore blobs | `WindowsAppDataPaths.wipeAllFiles()` + `WindowsDpapiSecretStore.clearAll()` | Completely resets local state and purges all encrypted secrets (including Linux keyring entry). |
| **Transport Hardening** | `usesCleartextTraffic="false"` in `AndroidManifest.xml`; `OkHttpClient` with `followRedirects(false)` & `followSslRedirects(false)`, host checks, and bounded timeouts | Dedicated `OkHttpClient` instances with `followRedirects(false)`, `followSslRedirects(false)`, strict HTTPS + host allowlist interceptors, bounded timeouts, zero header/body logging | External requests must use `https://` only. (Only local OAuth loopback callback `http://127.0.0.1:<ephemeralPort>/callback` is permitted for desktop PKCE sign-in.) |
| **User-Supplied URL Protection** | `CustomEndpointValidator` (`AiConfigModels.kt`) & `PwsInputValidator` (`PersonalWeatherStationEngine.kt`) | `CustomEndpointValidator` (`AiConfigModels.kt`) & `PwsInputValidator` (`PersonalWeatherStationEngine.kt`) | Require `https://`; reject embedded `user:pass@` userinfo; block `localhost`, `.local`, `127.0.0.0/8`, `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, `169.254.0.0/16`, `100.64.0.0/10`, `::1`, `fe80::`, `fc00::/7`. |
| **Encrypted Weather Mesh** | `EncryptedWeatherMeshCrypto.kt` | `EncryptedWeatherMeshCrypto.kt` | On-device spatial snapping (~1 / ~5 / ~11 / ~25 km); blind HMAC-SHA256 `cellHash`; PBKDF2-HMAC-SHA256 (100,000 iterations) 6-hour epoch master key + per-report HKDF key; AES-256-GCM (96-bit IV, 128-bit tag) with AAD binding `(version, cellHash, timeBucket)`; constant-time comparisons; strict allowlisted enums; fail-closed decryption. |
| **Portable Settings Profile** | `SettingsProfileEngine.kt` (`PortableSettingsProfile`) | Align with `SettingsProfileEngine.kt` schema (`schemaVersion = 1`) | Enforce 64 KB UTF-8 byte cap before trimming; clamp numeric weights to `0.0..3.0`; allowlist card/enum IDs; detect and strip any injected sensitive/PII keys (`key`, `token`, `secret`, `passphrase`, `password`, `auth`, `email`, `location`, `lat`, `lon`, `coord`, `address`, `user`, `uid`). |
| **Live Privacy Audit** | `PublicRepoPrivacyChecker.kt` | `PublicRepoPrivacyChecker.kt` | Read-only live posture check producing a zero-PII shareable summary. |
| **Cloud Auth & Firestore Rules** | Google Sign-In via Credential Manager + `firestore.rules` | Google OAuth 2.0 + PKCE (`127.0.0.1` ephemeral port + CSRF `state`) -> Firebase Auth REST -> Firestore REST | Zero-trust default-deny rules; strict `request.auth.uid == userId` ownership; exact `hasAll`/`hasOnly` field validation; immutable `userId` & `createdAt`; bounded list queries; cryptographic `ephemeralAuthorHash` for mesh report deletion. |

---

## 4. Engineering & Product Practices

Follow these standards whenever adding or modifying features on either platform:

1. **Account-Free & AI-Off by Default**:
   - The app must work fully without signing in. Google Sign-In is strictly opt-in for cross-device sync.
   - AI features default to `AiProviderMode.OFF` with zero background AI network traffic until explicitly enabled by the user.
2. **Real Integrations, No Mock Fallbacks or Dead-End UI**:
   - Never ship placeholder buttons, fake telemetry, or stubbed security checks. If a platform capability is unavailable on an OS, hide the control or handle it gracefully with clear status feedback.
3. **Input Validation & Fail-Closed Parsing**:
   - Treat all external weather feeds, radar tiles, imported JSON profiles, QR packets, OAuth callbacks, and GitHub release metadata as untrusted input. Validate ranges, lengths, schemes, and allowlists before use.
4. **Process Execution Safety (Desktop)**:
   - Avoid building shell command strings (`powershell.exe -Command "..."`, `sh -c "..."`) with interpolated file paths, titles, or environment variables.
   - Prefer direct `ProcessBuilder(listOf(binary, "--", arg1, arg2))` argument arrays, positional parameters (`sh -c 'cmd "$1"' _ "$arg"`), or environment variable passing (`$env:SKYPULSE_...`) / PowerShell `-EncodedCommand` so special characters (`$`, `` ` ``, `"`, `'`, `;`) can never alter command execution.
5. **Code Structure & UI Quality**:
   - Keep source files modular (target under ~500 lines) with clear separation between data/security engines, platform adapters, state holders, and UI screens.
   - Use sealed classes/interfaces for state and validation results; avoid `Any` and unchecked casts.
   - Maintain accessible interactive targets (minimum `48.dp` on Android), descriptive labels/tooltips, and zero compiler warnings.
6. **Dependency & Store Policy Hygiene**:
   - Never introduce ad SDKs, third-party analytics trackers, broad file/media permissions, or dynamic code loading of unsigned binaries.
   - Audit every new Maven/Gradle dependency before adding it to `gradle/libs.versions.toml` or `build.gradle.kts`.

---

## 5. Security & Sync Audit Notes for Current `desktop/` Module

During our whole-app security check after pulling `desktop/` from GitHub, the codebase passed the secret, PII, and cleartext scans cleanly and demonstrated strong DPAPI/Keyring encryption, PKCE OAuth, and E2EE mesh parity. Please address these **5 hardening & cross-device sync items** in the next `desktop/` pass:

1. **Match the Provisioned Named Firestore Database ID (`DesktopGoogleCloudSync.kt`)**:
   - `DesktopCloudSyncConfig.firestoreDatabaseId` currently defaults to `"(default)"`.
   - Android syncs against the provisioned named database ID:
     `ai-studio-android-skypulse-fca132ee-fa98-45d4-a5fe-eeac6e1cff77`
   - Update the default (or prefill/document it in Settings) so Desktop and Android read/write the exact same Firestore database.
2. **Preserve Immutable `createdAt` & Sync `portableProfileJson` on Firestore Updates (`DesktopGoogleCloudSync.kt`)**:
   - `firestore.rules` enforces `incoming().createdAt == existing().createdAt` on `/users/{uid}/preferences/settings` updates and `/users/{uid}/saved_locations/{locationId}` updates.
   - Currently `pushPreferences()` sends a `PATCH` with `createdAt = Instant.now()` every time, which will fail with `403 PERMISSION_DENIED` on the second sync against an existing document. Fix by preserving the pulled `createdAt` (or using `?updateMask.fieldPaths=...` excluding `createdAt` on updates).
   - Add optional `portableProfileJson` (string, max `32,768` chars) to `CloudSyncedPreferences` and `encodePreferencesDocument` / `parsePreferencesFields` so custom card layouts, station weights, outlier auto-downweight, and alert schedules sync seamlessly with Android.
3. **Validate Path Identifiers Before Building Firestore REST URLs (`DesktopGoogleCloudSync.kt`)**:
   - In `baseUrl()`, validate `firebaseProjectId` against `^[a-z0-9-]{4,64}$`, `firestoreDatabaseId` against `^(\(default\)|[a-z0-9-]{4,128})$`, and `uid` against `^[A-Za-z0-9_-]{1,128}$` before interpolating them into the URL path.
4. **Verify Installer Checksums & Eliminate Shell Interpolation (`GitHubUpdateChecker.kt`, `WindowsToastNotifier.kt`, `WindowsAudioAndSpeechEngine.kt`)**:
   - In `GitHubUpdateChecker.downloadAndScheduleInstall()`, verify the downloaded `.msi`/`.exe`/`.deb`/`.AppImage` against a signed or release-published `SHA256SUMS.txt` asset from the same GitHub release before launching the installer.
   - In `launchDetachedInstaller()`, pass `absPath` and `APPIMAGE` via environment variables (`ProcessBuilder.environment()`) or positional parameters (`sh -c '...' _ "$1" "$2"`) rather than interpolating paths into PowerShell/POSIX shell strings (prevents misparsing or expansion when user profile paths contain `$`, `` ` ``, or quotes).
   - Similarly, pass notification/TTS text in `WindowsToastNotifier.kt` and `WindowsAudioAndSpeechEngine.kt` via `ProcessBuilder.environment()` variables (`$env:SKYPULSE_TITLE`, `$env:SKYPULSE_BODY`, `$env:SKYPULSE_SPEECH`) instead of interpolating into PowerShell command strings.
5. **Maintain Automated CI Parity (`.github/workflows/ci.yml` & `.github/workflows/desktop-ci.yml`)**:
   - Both workflows now enforce `permissions: contents: read` and scan both `app/src/` and `desktop/src/` for secrets, personal emails, and unsafe HTTP redirects on every push and pull request.

---

## 6. Mandatory Pre-Push Verification Checklist

Run these checks before every push to GitHub:

1. **Automated Secret, PII & Redirect Scan**:
   ```bash
   grep -rnE "AIza[0-9A-Za-z_-]{20,}|sk-[0-9A-Za-z]{20,}|ghp_[0-9A-Za-z]{20,}|BEGIN (RSA|EC|PRIVATE) KEY|setInstanceFollowRedirects\(true\)|followRedirects\(true\)|@gmail\.com|@yahoo\.com|@outlook\.com" \
     app/src/ desktop/src/ README.md SECURITY.md WINDOWS_PORT_HANDOFF.txt ANTIGRAVITY_SECURITY_AND_PRACTICES.md
   ```
   *(Must return zero matches.)*
2. **Android Unit, Security & Robolectric Tests**:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
   *(Covers `PrivacyAndStorageHardeningTest`, `SettingsProfileAndGuidanceTest`, `MeshSecurityAndCryptoTest`, and `WeatherLogicAuditTest`.)*
3. **Desktop Unit & Security Tests**:
   ```bash
   ./gradlew :desktop:test
   ```
   *(Covers `WindowsDesktopPlatformAndSecurityTest`, `MeshSecurityAndCryptoTest`, and `WeatherLogicAuditTest`.)*
4. **Firestore Rules Validation** (required whenever `firestore.rules` changes):
   ```bash
   node --test firestore.test.js
   ```
   *(Against the local Firestore emulator; redeploy rules only after all tests pass.)*
5. **Verify Clean Git Status**: Confirm no `.env`, `local.properties`, keystores, `.dpapi`, `.local.key`, or local build outputs are staged.
