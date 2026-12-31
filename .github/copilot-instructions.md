# SkyPulse — GitHub Copilot Instructions

Always read and follow `AGENTS.md`, `ANTIGRAVITY_SECURITY_AND_PRACTICES.md`, `README.md`, and `SECURITY.md` when working on SkyPulse.

## Mandatory Rules
- **Public Repository / Zero Personal Info**: Never commit or hardcode personal names, personal emails, home addresses/towns, exact GPS coordinates, local user paths (`C:\Users\<name>\...`, `/Users/<name>/...`, `/home/<name>/...`), API keys, tokens, `google-services.json`, `.env`, keystores, or personal screenshots/recordings.
- **Security Hardening**: Enforce HTTPS-only networking with redirects disabled (except allowlisted GitHub release hops), OS-backed local encryption (Android Keystore, Windows DPAPI, Linux Secret Service / `0600` AES-256-GCM), Android backup exclusions, safe OS command escaping, sanitized logging (`AppDebugLogger`), and full **Wipe All Local Data** coverage.
- **Verify Code Integration**: Check that changes work cleanly across `:app` (Android), `:desktop` (Windows & Linux), `firestore.rules`, CI workflows, and docs. Run `:desktop:test` and `:app:testDebugUnitTest` plus a secret/PII scan before finishing.
- **Mandatory Version Bumps**: Keep `desktop/build.gradle.kts` (`packageVersion`) and `GitHubUpdateChecker.kt` (`SKYPULSE_DESKTOP_VERSION`) identical on every desktop update, and bump `versionCode`/`versionName` in `app/build.gradle.kts` on Android updates.
