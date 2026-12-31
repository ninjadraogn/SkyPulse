# Security Policy

## Supported Versions

SkyPulse security updates apply to the latest build on the default branch.

## Security Architecture

- **No Embedded Secrets**: API keys are never hardcoded in source code or build files. Optional third-party station and AI keys are provided at runtime by the user (or injected via build configuration during development).
- **OS-Backed Local Encryption**: Optional user credentials, personal station tokens, community network API keys, and mesh sharing passphrases are encrypted locally using Android Keystore (`AES-256-GCM`) on Android, Windows DPAPI (`CurrentUser` scope) on Windows Desktop, and Freedesktop Secret Service (`secret-tool`) / `0600` owner-only `AES-256-GCM` on Linux Desktop.
- **Transport Hardening**: All network calls enforce HTTPS (`usesCleartextTraffic="false"` in `AndroidManifest.xml`), disable automatic HTTP/SSL redirects, validate remote hosts, and apply request timeouts.
- **Backup & Transfer Protection**: All app-owned SharedPreferences files are excluded from Android Auto Backup and device-to-device transfer in both `app/src/main/res/xml/backup_rules.xml` and `app/src/main/res/xml/data_extraction_rules.xml`.
- **Zero-PII Local Design**: Weather caches, alert history, exported alert reports, and diagnostic logs omit personal identifiers. A one-tap **Wipe All Local Data** action in Settings clears all local state and encrypted stores.
- **End-to-End Encrypted Sharing**: Optional weather check-in sharing uses authenticated encryption with coarse geographic zone precision and expiring packets.

## Reporting a Vulnerability

If you discover a security issue in this project, please open a private security advisory through the repository's GitHub **Security** tab instead of filing a public issue with sensitive details. Include reproduction steps, affected component, and potential impact so the issue can be reviewed and fixed promptly.

## Verification Checklist

Before pushing changes to a public repository:
1. Confirm `.env`, `local.properties`, `google-services.json`, `public/assets/aistudio/`, and signing keystores (`*.jks`, `*.keystore`, `*.p12`, `*.pem`) remain untracked in `.gitignore`.
2. Scan `app/src/`, `desktop/src/main/`, docs, and tracked assets for hardcoded keys, personal emails, local user paths (`C:\Users\`, `/Users/`), personal screenshots, unsafe redirects, or `http://` URLs.
3. Run `./gradlew :app:testDebugUnitTest` and `./gradlew :desktop:test` including `PrivacyAndStorageHardeningTest`, `WindowsDesktopPlatformAndSecurityTest`, and `MeshSecurityAndCryptoTest` to verify all modules compile and work together cleanly.
4. Confirm version numbers are bumped and synchronized per `AGENTS.md`.
