# SkyPulse — AI Agent Instructions (Claude / Anthropic)

Read and follow `AGENTS.md`, `ANTIGRAVITY_SECURITY_AND_PRACTICES.md`, `README.md`, and `SECURITY.md` before making any changes to this repository.

## Non-Negotiable Rules
1. **Public Repo — Zero Personal Information (PII)**: This repository is public. Never commit, hardcode, log, or include any personal names, emails, home addresses/towns, exact GPS coordinates, local machine paths/usernames, API keys/tokens, `google-services.json`, `.env`, keystores, or personal screenshots/recordings.
2. **Strict Security Posture**: Keep all networking HTTPS-only with redirects disabled (except validated GitHub release hops in `GitHubUpdateChecker`), encrypt all optional credentials with OS-backed storage (Android Keystore / Windows DPAPI / Linux Secret Service + `0600` AES-256-GCM), exclude all Android SharedPreferences from backups (`backup_rules.xml` & `data_extraction_rules.xml`), sanitize OS commands and debug logs, and keep **Wipe All Local Data** complete.
3. **Verify Everything Works Together**: Check cross-module wiring across `:app` (Android), `:desktop` (Windows/Linux), `firestore.rules`, `.github/workflows/`, and docs. Always run `:desktop:test` and `:app:testDebugUnitTest` plus a PII/secret/cleartext scan before finishing.
4. **Mandatory Versioning**: Always bump app version numbers on app updates and keep `desktop/build.gradle.kts` (`packageVersion`) and `GitHubUpdateChecker.kt` (`SKYPULSE_DESKTOP_VERSION`) identical (and bump `versionCode`/`versionName` in `app/build.gradle.kts` for Android changes). See `AGENTS.md` for full details.
