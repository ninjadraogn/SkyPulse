# SkyPulse Weather

SkyPulse is a privacy-first weather application for **Android, Linux, and Windows** built with Kotlin, Jetpack Compose / Compose Multiplatform, and Material Design 3. It combines official weather models, airport surface observations, optional personal weather stations, and neighborhood community networks into a customizable multi-station consensus forecast.

## Key Features

- **Customizable Forecast Cards**: Long-press and drag modular weather tiles anywhere on the forecast screen, customize compact/detail styles, and keep Moon & Astronomy right inside Sunrise & Sunset.
- **Smart Contextual Cards**: Dynamically hides calm/dry cards when not needed (rain, wind, UV, air quality, visibility, pollen) with per-card threshold overrides in Settings.
- **Outdoor & Commute Planner + 24-Hour Trends**: Finds the best 2-hour outdoor window, rates AM/PM commute comfort, and provides an interactive Temp / Rain / Wind / UV trend chart.
- **Multi-Station Consensus & Quality Guard**: Blends ECMWF, NOAA GFS, ICON, METAR, keyless public networks (`Sensor.Community`, `NOAA AviationWeather`), optional personal stations, and optional API-key neighborhood networks (`CWOP/Synoptic`, `Netatmo`, `Xweather/PWSweather`, `PurpleAir`) with automatic outlier downweighting.
- **Interactive Doppler Radar & Station Inspector**: Color-coded radar pins for personal stations, neighborhood networks, and airport METARs. Tap any pin for live readings, quality badges, consensus delta, and an inline source weight slider.
- **Severe Alerts, History & Quiet Hours**: Real-time hazard alerts with acknowledgement (stay hidden until updated), local alert history with one-tap report export, daily morning weather briefing notifications, and configurable quiet hours with extreme-warning bypass.
- **Optional Encrypted Mesh Sharing**: End-to-end encrypted local weather check-ins with coarse location zones, offline QR exchange, and store-and-forward auto-relay.
- **Home Screen Widgets**: Five native Android home screen widgets displaying current conditions, hourly outlook, detailed telemetry, severe alerts, and station consensus badges.

## Privacy & Security

SkyPulse is developed in a **public repository** with a strict zero-personal-information policy:

- Zero personal information (names, emails, home addresses/towns, exact GPS coordinates, local paths, or personal captures) hardcoded, committed, or logged.
- HTTPS-only networking with redirects disabled (except validated GitHub release download hops) and `usesCleartextTraffic="false"`.
- Optional user API keys and mesh passphrases are encrypted locally:
  - **Android**: Android Keystore (`AES-256-GCM`)
  - **Windows Desktop**: Windows DPAPI (`CryptProtectData`, CurrentUser scope)
  - **Linux Desktop**: Freedesktop Secret Service keyring (`secret-tool`) + `AES-256-GCM` with `0600`/`0700` owner-only POSIX permissions under `$XDG_CONFIG_HOME/skypulse` (`~/.config/skypulse`)
- All app SharedPreferences files are excluded from Android cloud backup and device transfer (`backup_rules.xml` and `data_extraction_rules.xml`).
- One-tap **Wipe All Local Data** in Settings deletes cached forecasts, alert history, preferences, debug logs, and stored credentials.
- Contributors and AI agents working on this repository must follow [`AGENTS.md`](AGENTS.md), [`SECURITY.md`](SECURITY.md), and [`ANTIGRAVITY_SECURITY_AND_PRACTICES.md`](ANTIGRAVITY_SECURITY_AND_PRACTICES.md) — zero PII, strict security hardening, full cross-module integration testing, and synchronized version bumps.

## Building & Testing

### Android (`:app`)
1. Open the project in Android Studio (or build via Gradle).
2. Run local unit and Robolectric tests:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
3. Build the debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```

### Linux Desktop (`:desktop`)
Requires JDK 21 (optional desktop utilities: `libsecret-tools` for GNOME Keyring/KWallet, `libnotify-bin` for `notify-send`, `speech-dispatcher` or `espeak-ng` for spoken alerts, `geoclue-2.0` for OS location):
1. Run the desktop unit & security tests:
   ```bash
   ./gradlew :desktop:test
   ```
2. Launch SkyPulse Desktop directly:
   ```bash
   ./gradlew :desktop:run
   ```
3. Package native Linux installers (`.deb`, `.rpm`, or `.AppImage`):
   ```bash
   ./gradlew :desktop:packageDeb
   ./gradlew :desktop:packageRpm
   ./gradlew :desktop:packageAppImage
   ```

### Windows Desktop (`:desktop`)
1. Run the desktop unit & security tests:
   ```powershell
   .\gradlew.bat :desktop:test
   ```
2. Launch SkyPulse Desktop directly:
   ```powershell
   .\gradlew.bat :desktop:run
   ```
3. Package Windows installers (`.msi` / `.exe`):
   ```powershell
   .\gradlew.bat :desktop:packageMsi
   ```

See `SECURITY.md` for public security policy and reporting guidance, and `ANTIGRAVITY_SECURITY_AND_PRACTICES.md` for cross-platform (Android & Desktop) security code architecture, engineering practices, and pre-push verification rules.
