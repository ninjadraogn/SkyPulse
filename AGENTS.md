# SkyPulse — Shared AI Agent Guidelines

> **IMPORTANT FOR EVERY AI WORKING ON SKYPULSE:**
> SkyPulse is a **public GitHub repository** (see `README.md`, `SECURITY.md`, and `ANTIGRAVITY_SECURITY_AND_PRACTICES.md`). Every agent, model, or contributor editing this codebase MUST follow all four rules below without exception.

---

## 1. Public Repository & Zero Personal Information (STRICT)
Because this repository and its `README.md` are **public**, NEVER hardcode, commit, log, or export **any** personal information belonging to the repository owner or any user:
- **No Personal Identifiers**: Zero real names, personal email addresses, phone numbers, street/home addresses, personal cities/towns, or exact GPS coordinates in source code, comments, tests, commit messages, docs, or assets.
- **No Local Machine Paths or Usernames**: Never commit local workstation paths or OS usernames (e.g., `C:\Users\<name>\...`, `/Users/<name>/...`, `/home/<name>/...`).
- **No Secrets or Private Configs**: Never commit API keys, OAuth client secrets, tokens, `google-services.json`, `.env`, `local.properties`, signing keystores (`*.jks`, `*.keystore`, `*.p12`, `*.pem`), personal weather station tokens/IDs, or mesh passphrases.
- **No Personal Media / Captures**: Never commit ad-hoc screenshots, screen recordings, or debug captures (such as `public/assets/aistudio/`) that may show browser bookmarks, notifications, accounts, or home locations.
- **Use Synthetic Placeholders Only**: For defaults, tests, and documentation examples, use generic placeholders only (e.g., `user@example.com`, `example.com`, `Seattle`).

---

## 2. Security Hardening Standards (NON-NEGOTIABLE)
SkyPulse is a privacy-first, security-hardened application. Never weaken or bypass existing protections:
- **HTTPS-Only Transport**: All outbound network calls MUST use `https://` (`usesCleartextTraffic="false"` on Android), enforce request timeouts, and disable automatic redirects (`followRedirects(false)`, `followSslRedirects(false)`, `instanceFollowRedirects = false`). The only exception is manually validated, allowlisted HTTPS redirect hops (e.g., GitHub release downloads in `GitHubUpdateChecker`). Validate all user-supplied endpoints against SSRF, private IPs, and loopback hosts (`CustomEndpointValidator`).
- **OS-Backed Encrypted Credential Storage**: Never store API keys, PWS tokens, community network credentials, or mesh passphrases in plaintext JSON, SharedPreferences, logs, or registry keys:
  - **Android (`:app`)**: Android Keystore (`AES-256-GCM`)
  - **Windows Desktop (`:desktop`)**: Windows DPAPI (`CryptProtectData`, `CurrentUser` scope)
  - **Linux Desktop (`:desktop`)**: Freedesktop Secret Service keyring (`secret-tool`) + `AES-256-GCM` with `0600`/`0700` owner-only POSIX permissions under `$XDG_CONFIG_HOME/skypulse`
- **Backup & Cloud-Sync Exclusion**: Every Android SharedPreferences file MUST be excluded in both `app/src/main/res/xml/backup_rules.xml` and `app/src/main/res/xml/data_extraction_rules.xml`. Desktop local data MUST stay in OS local config paths (`%APPDATA%\SkyPulse` / `~/.config/skypulse`), never OneDrive/Desktop/Documents.
- **Safe OS Process & Command Execution**: When invoking external OS tools (PowerShell, `notify-send`, `xdg-open`, `secret-tool`, `msiexec`, `pkexec`), sanitize/escape all dynamic inputs, use `--` option terminators where supported, and prevent command, XML, or argument injection.
- **Zero-PII Logging, Exports & One-Tap Wipe**: Route diagnostic logs through `AppDebugLogger` (redacting emails, tokens, `SKYPULSE` packets, passphrases, and exact coordinates). Strip forbidden keys from exported profiles/sync payloads. Any new local cache, store, or credential MUST be cleared by **Wipe All Local Data**.
- **Firestore & Encrypted Mesh Safety**: Preserve default-deny `firestore.rules`, coarse geographic grid cells, authenticated encryption (`AES-256-GCM`), expiring packets, and zero plaintext UID exposure.

---

## 3. End-to-End Integration & Code Coherence (ALWAYS VERIFY EVERYTHING WORKS TOGETHER)
SkyPulse is a multi-module project spanning **Android (`:app`)**, **Windows & Linux Desktop (`:desktop`)**, **Firestore rules (`firestore.rules`)**, **CI/Release workflows (`.github/workflows/`)**, and **public docs (`README.md`, `SECURITY.md`)**. Before finishing any change:
1. **Check Cross-Module Wiring & Compatibility**: Verify that UI screens, ViewModels/controllers, platform adapters, `AndroidManifest.xml`, backup rules, encrypted stores, and `wipeAllLocalData()` are all wired together cleanly. When updating shared weather, alert, mesh, security, or sync logic, check both `:app` and `:desktop` so behavior and schemas stay compatible.
2. **Compile & Run Tests**: Run the test suites and verify clean compilation (fixing any broken references, warnings, or failing tests before wrapping up):
   - Desktop: `./gradlew :desktop:test` (or `.\gradlew.bat :desktop:test` on Windows)
   - Android: `./gradlew :app:testDebugUnitTest` (or `.\gradlew.bat :app:testDebugUnitTest` on Windows)
3. **Run a Security & PII Scan**: Inspect `git status` and `git diff`, confirm no untracked personal files/screenshots/secrets are staged or committed, and scan modified files for emails, API keys, local user paths, `http://` URLs, or enabled HTTP redirects.
4. **Keep Docs & CI Aligned**: Update `README.md`, `SECURITY.md`, and `.github/workflows/` whenever security architecture, storage files, or build/test checks change.

---

## 4. Mandatory Versioning Rule (ALWAYS FOLLOW)
**Every time you make an update to the app, ALWAYS bump the version number** before finishing or packaging a build:
- **Small fixes / patches** (bug fixes, UI tweaks, minor improvements): increment the **last digit** (e.g., `1.1.0` → `1.1.1` → `1.1.2`).
- **New features**: increment the **middle digit** (e.g., `1.1.1` → `1.2.0`).
- **Breaking / major overhauls**: increment the **first digit** (e.g., `1.2.0` → `2.0.0`).

Keep the version number **identical** in BOTH of these desktop files:
1. `desktop/build.gradle.kts` → `packageVersion = "X.Y.Z"`
2. `desktop/src/main/kotlin/com/example/desktop/platform/GitHubUpdateChecker.kt` → `const val SKYPULSE_DESKTOP_VERSION = "X.Y.Z"`

For Android (`app/build.gradle.kts`), also bump `versionCode` (+1) and `versionName` whenever updating the Android app.

Why this matters:
- Windows Installer (`.msi`) uses the fixed `upgradeUuid` + `packageVersion` to automatically replace the older version in-place. Never change `upgradeUuid`; if the version number isn't bumped, Windows refuses to install the update.
- The GitHub Releases update checker compares `SKYPULSE_DESKTOP_VERSION` against the latest GitHub release tag.
