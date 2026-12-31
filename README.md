# Digital Safety

An independent, local-first Android application for tracking screen time, reviewing app usage patterns, monitoring opt-in browser domain activity, and inspecting installed apps' sensitive permissions.

All data is stored locally on the device using Room. The app does not declare the `INTERNET` permission and does not send usage or browsing data to external servers.

> **Disclaimer:** Both the **Digital Wellbeing Score** and the **Privacy Exposure Score** in this app are custom, rule-based heuristics designed for self-reflection and educational awareness. They are **not** scientifically, clinically, or formally security-validated assessments.

---

## Key Features

- **Screen-Time Tracking & Sessions** — Reads foreground/background transitions (`ACTIVITY_RESUMED` / `ACTIVITY_PAUSED`) via Android's `UsageStatsManager` and processes them into usage sessions and daily totals.
- **App Usage Analytics** — View per-app screen time and category breakdowns across individual recent days (Today, Yesterday, and prior days) as well as multi-day aggregations (Last 7 Days, This Month, 3 Months).
- **Digital Wellbeing Score (Heuristic, 0–100)** — Computed locally from four equally weighted (25-point) factors:
  1. Screen time relative to your daily goal
  2. Social media share of total screen time
  3. Total app opens frequency
  4. Usage diversity (normalized Shannon entropy across apps)
- **Goals & Per-App Limits** — Configure a daily screen-time goal and per-app daily time limits in Settings, stored locally in Room.
- **Rule-Based Daily Insights** — Generates up to 5 prioritized cards on the Dashboard based on real usage data (goal progress, most-used app, comparison to yesterday, social media share, top category, approaching/exceeded app limits, open count, and wellbeing score).
- **Digital Footprint & Permission Analysis** — Uses `PackageManager` (read-only) to inspect user-visible installed apps for requested and granted sensitive permissions (Location, Background Location, Camera, Microphone, Contacts, Phone, SMS, Calendar, Photos & Media, Body Sensors), categorizes apps as Low / Moderate / High exposure based on granted count, links directly to system App Info settings, and supports adding manual account/footprint entries.
- **Browser Activity Tracking** —
  - App-level browser usage totals via `UsageStatsManager` for recognized browser packages (Chrome, Firefox, Brave, Opera, Opera Mini, Edge, Samsung Internet, Vivaldi, Firefox Focus, DuckDuckGo, Kiwi Browser).
  - Opt-in domain-level tracking via `BrowserTrackingService` (`AccessibilityService`), recording only normalized domain names, browser package names, and timestamps locally in Room. URL-bar view IDs are configured for **Chrome**, **Microsoft Edge**, **Samsung Internet**, and **Opera**.
  - Includes a **Browser Diagnostics** screen accessible from Settings to inspect service state and recent sessions.

---

## Technology Stack

| Layer | Technology |
| --- | --- |
| Language | Kotlin `2.1.0` |
| UI | Jetpack Compose (`compose-bom:2024.12.01`) + Material 3 |
| Navigation | Navigation Compose `2.8.5` |
| Architecture | Single-Activity, MVVM, Repository pattern, Manual DI (`AppContainer`) |
| Async & State | Kotlin Coroutines `1.9.0`, `StateFlow` / `Flow` |
| Persistence | Room `2.6.1` (with KSP `2.1.0-1.0.29` & exported schemas in `app/schemas/`) |
| Preferences | DataStore Preferences `1.1.1` *(declared for future use)* |
| Lifecycle | Lifecycle Runtime / ViewModel Compose `2.8.7` |
| Core | AndroidX Core KTX `1.15.0`, Activity Compose `1.9.3` |
| Build Tooling | Android Gradle Plugin `8.7.3`, Gradle `8.9`, JDK `17` |
| SDK Targets | `minSdk = 26` (Android 8.0), `compileSdk = 35`, `targetSdk = 35` (Android 15) |

---

## Architecture Overview

Digital Safety uses a **Single-Activity + Compose Navigation + MVVM + Repository** structure with lightweight manual dependency injection (`AppContainer` initialized in `DigitalSafetyApp`) rather than Hilt.

```text
app/src/main/java/com/digitalsafety/app/
├── DigitalSafetyApp.kt              # Application entry point; initializes AppContainer
├── MainActivity.kt                  # Single Activity hosting Compose UI
├── navigation/                      # Routes (Screen.kt) & NavHost + bottom bar
├── core/
│   ├── database/                    # Room AppDatabase (v3), 7 entities, 7 DAOs
│   ├── di/                          # AppContainer (manual lazy DI)
│   ├── theme/                       # Material 3 colors, theme, typography
│   ├── ui/                          # Shared composables & app icon loader
│   └── util/                        # TimeUtils & UsagePeriod date ranges
├── dashboard/                       # DashboardViewModel & DashboardScreen
├── usage/                           # UsageViewModel & UsageScreen
├── wellbeing/                       # WellbeingScoreEngine, Repository, ViewModel
├── insights/                        # DailyInsightsEngine (rule-based tips)
├── tracking/                        # UsageTracker, EventProcessor, CategoryResolver,
│                                    # PermissionAnalyzer, UsageRepository
├── footprint/                       # FootprintViewModel & FootprintScreen
├── settings/                        # SettingsScreen (goals, limits, diagnostics link)
└── browser/                         # KnownBrowsers models & opt-in AccessibilityService
    └── tracking/                    # URL extraction, session tracker, Room repo, diagnostics
```

Room database (`digital_safety.db`, schema **version 3**, exported to `app/schemas/`) contains 7 tables:
`app_info`, `usage_session`, `daily_usage`, `category`, `wellbeing_score`, `wellbeing_goal`, and `browser_visit`.

---

## Project Setup

### Prerequisites

- **Android Studio** (Ladybug or newer recommended for AGP `8.7.3`)
- **JDK 17**
- **Android SDK Platform 35** (with Build-Tools for API 35)
- An Android device or emulator running **Android 8.0 (API 26)** or higher

### Steps

1. Clone the repository:
   ```bash
   git clone https://github.com/rajnishjaiswar01-jarvis/digital-safety-android.git
   cd digital-safety-android
   ```
2. Open the folder in **Android Studio**. Gradle sync will automatically generate your local `local.properties` file pointing to your Android SDK.
3. Build and run on a device or emulator:
   - From **Android Studio**: click **Run** (`app` configuration).
   - From **Windows command line**:
     ```bat
     gradlew.bat assembleDebug
     ```
   > **Note:** Only `gradlew.bat` is currently included in the repository. On macOS/Linux, open the project in Android Studio or run `gradle wrapper` to generate the Unix `gradlew` script.
4. On the device, grant **Usage Access** when prompted (`Settings → Apps → Special app access → Usage access → Digital Safety`).
5. *(Optional)* To test domain-level browser tracking, manually enable the service in `Settings → Accessibility → Digital Safety`.

---

## Required Android Permissions

| Permission | Requirement | Purpose |
| --- | --- | --- |
| `android.permission.PACKAGE_USAGE_STATS` | Special (user grants in Settings) | Core screen-time tracking and usage session analytics via `UsageStatsManager`. |
| `android.permission.QUERY_ALL_PACKAGES` | Install-time (restricted on Play Store) | Needed on Android 11+ to resolve app names/categories and analyze installed user-facing apps' sensitive permissions. *(Would require a Google Play declaration if published to the Play Store.)* |
| `android.permission.POST_NOTIFICATIONS` | Runtime (Android 13+) | Declared in the manifest for planned usage alert notifications. |
| `android.permission.BIND_ACCESSIBILITY_SERVICE` | Optional (user enables in Accessibility Settings) | Protects `BrowserTrackingService`, which reads URL-bar view nodes of supported browsers to record domain names and timestamps only (no page content, form data, or passwords). |

---

## Current Project Status

- **Version:** `0.1.0-mvp` (`versionCode = 1`)
- **Stage:** Early MVP / active development (sideload/debug builds; no release APK published yet)
- **Known Limitations & Planned Work:**
  - `AppDatabase` currently uses `fallbackToDestructiveMigration()` (fine for MVP development; explicit Room migrations should be added before production release).
  - Manual footprint entries in `FootprintViewModel` are currently stored **in-memory** only and reset when the app process stops.
  - `POST_NOTIFICATIONS` and `DataStore Preferences` are declared but not yet wired to active features.
  - Automated unit and instrumentation tests (`app/src/test`, `app/src/androidTest`) have not been written yet.
  - Release build minification (`isMinifyEnabled`) is currently `false`, and no signing configuration is checked in.
  - `android:allowBackup="true"` is currently enabled in `AndroidManifest.xml`; review backup/data-extraction rules before a production release.
  - Only the Windows wrapper (`gradlew.bat`) is present; the Unix `gradlew` script is not yet included.

---

## Additional Documentation

- Detailed file-by-file notes (written in Hinglish during an earlier MVP milestone) are kept in [`documentation.md`](documentation.md). Note that some sections (such as Room schema version and browser tracking service details) predate the current `version = 3` codebase.
