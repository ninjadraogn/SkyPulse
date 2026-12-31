# SkyPulse — Shared AI Agent Guidelines

## Mandatory Versioning Rule (ALWAYS FOLLOW)
**Every time you make an update to the app, ALWAYS bump the version number** before finishing or packaging a build:
- **Small fixes / patches** (bug fixes, UI tweaks, minor improvements): increment the **last digit** (e.g., `1.1.0` → `1.1.1` → `1.1.2`).
- **New features**: increment the **middle digit** (e.g., `1.1.1` → `1.2.0`).
- **Breaking / major overhauls**: increment the **first digit** (e.g., `1.2.0` → `2.0.0`).

Keep the version number **identical** in BOTH of these desktop files:
1. `desktop/build.gradle.kts` → `packageVersion = "X.Y.Z"`
2. `desktop/src/main/kotlin/com/example/desktop/platform/GitHubUpdateChecker.kt` → `const val SKYPULSE_DESKTOP_VERSION = "X.Y.Z"`

For Android (`app/build.gradle.kts`), also bump `versionCode` (+1) and `versionName` whenever updating the Android app.

Why this matters:
- Windows Installer (`.msi`) uses the fixed `upgradeUuid` + `packageVersion` to automatically replace the older version in-place. If the version number isn't bumped, Windows refuses to install the update.
- The GitHub Releases update checker compares `SKYPULSE_DESKTOP_VERSION` against the latest GitHub release tag.

## Security & Privacy Rules
- Zero PII, zero hardcoded secrets/API keys/tokens in source or Git.
- HTTPS-only networking with redirects disabled (except validated GitHub release redirect hops).
- Local secrets encrypted via Windows DPAPI on Windows / AES-256-GCM (0600) on Linux / Android Keystore on Android.
- Run a secret scan and unit tests before committing or packaging.
