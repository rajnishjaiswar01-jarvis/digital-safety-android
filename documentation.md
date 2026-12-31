# 📱 Digital Safety — Complete App Documentation

> **App Name:** Digital Safety  
> **Package:** `com.digitalsafety.app`  
> **Version:** `0.1.0-mvp`  
> **Min SDK:** 26 (Android 8.0)  |  **Target SDK:** 35 (Android 15)  
> **Language:** Kotlin  |  **UI:** Jetpack Compose + Material 3

---

## 📌 App Ka Purpose Kya Hai?

Digital Safety ek **screen time tracker + digital wellbeing + privacy analyzer** app hai. Ye user ko batata hai:

1. **Kitna time** phone pe bikta hai (per app, per category, daily)
2. **Digital Wellbeing Score** — 0-100 score based on 4 factors
3. **Digital Footprint** — konse apps ke paas sensitive permissions hain (camera, mic, location etc.)
4. **Daily Insights** — rule-based smart tips (goal exceeded, social media %, yesterday comparison)
5. **Goals & Limits** — daily screen time goal + per-app time limits

---

## 🏗️ Architecture Overview

```mermaid
graph TB
    subgraph "UI Layer (Compose)"
        DS[DashboardScreen]
        US[UsageScreen]
        FS[FootprintScreen]
        SS[SettingsScreen]
    end

    subgraph "ViewModel Layer"
        DVM[DashboardViewModel]
        UVM[UsageViewModel]
        FVM[FootprintViewModel]
        WVM[WellbeingViewModel]
    end

    subgraph "Business Logic"
        UEP[UsageEventProcessor]
        WSE[WellbeingScoreEngine]
        DIE[DailyInsightsEngine]
        CR[CategoryResolver]
        PA[PermissionAnalyzer]
    end

    subgraph "Data Layer"
        UR[UsageRepository]
        WR[WellbeingRepository]
        UT[UsageTracker]
        DB[(Room Database)]
    end

    DS --> DVM
    DS --> WVM
    US --> UVM
    FS --> FVM
    SS --> WVM

    DVM --> UR
    DVM --> WR
    DVM --> DIE
    UVM --> UR
    FVM --> PA
    FVM --> UR
    WVM --> WR
    WVM --> UR

    UR --> UT
    UR --> UEP
    UR --> CR
    UR --> DB
    WR --> WSE
    WR --> DB
    UT -->|"UsageStatsManager"| Android["Android OS APIs"]
    PA -->|"PackageManager"| Android
```

**Pattern:** Single-Activity + Compose Navigation + Manual DI (no Hilt) + MVVM + Repository

---

## 📂 Complete File-by-File Documentation

---

### 🔧 Build & Configuration Files

---

#### [`build.gradle.kts`](build.gradle.kts) (Root)

**Kya hai:** Root-level Gradle build file — plugins declare karta hai jo puri project mein use honge.

**Kya kya declare hua hai:**

| Plugin | Version | Kaam |
|--------|---------|------|
| `com.android.application` | 8.7.3 | Android app build karne ke liye (APK/AAB banana) |
| `org.jetbrains.kotlin.android` | 2.1.0 | Kotlin language support for Android |
| `org.jetbrains.kotlin.plugin.compose` | 2.1.0 | Jetpack Compose compiler plugin — Compose UI ke liye mandatory |
| `com.google.devtools.ksp` | 2.1.0-1.0.29 | Kotlin Symbol Processing — Room DB ka code generate karta hai at compile time |

**Kyun ye versions:** Kotlin 2.1.0 latest stable hai, KSP version Kotlin version se match karna chahiye (2.1.0-x.x.x).

> [!NOTE]
> `apply false` lagaya hai — matlab ye plugins yahan sirf declare hue hain, actual apply [`app/build.gradle.kts`](app/build.gradle.kts) mein hota hai.

---

#### [`app/build.gradle.kts`](app/build.gradle.kts)

**Kya hai:** App module ka build configuration — dependencies, SDK versions, build features.

**Key configurations:**

| Config | Value | Kyun |
|--------|-------|------|
| `compileSdk = 35` | Android 15 APIs compile time pe available | Latest APIs use karne ke liye |
| `minSdk = 26` | Android 8.0+ support | `UsageEvents.Event.ACTIVITY_RESUMED` API 26+ se available hai |
| `targetSdk = 35` | Latest behavior changes opt-in | Google Play requires latest targetSdk |
| `versionName = "0.1.0-mvp"` | MVP release | Abhi initial version hai |
| `jvmTarget = "17"` | Java 17 | Modern Java features + AGP 8.x requires Java 17+ |
| `compose = true` | Compose UI enabled | Pura UI Compose mein hai |
| `room.schemaLocation` | Schema export enabled | Database migration debugging ke liye |

**Dependencies & Kyun Use Kiye:**

| Dependency | Kaha Use | Kyun Ye Hi Use Kiya |
|------------|----------|---------------------|
| **Compose BOM 2024.12.01** | Pura UI | BOM ensures all Compose libs compatible versions mein ho — version conflicts avoid |
| **Material3** | Har screen | Google ka latest design system — dynamic colors, dark mode built-in |
| **compose-ui** | Har jagah | Core rendering engine for Compose |
| **ui-graphics** | DashboardScreen (Canvas charts) | Custom drawing ke liye (bar charts, category breakdown) |
| **ui-tooling-preview** | Development | Android Studio preview support |
| **material-icons-extended** | Navigation, screens | Extended icon set (BarChart, Fingerprint, Security etc.) |
| **navigation-compose 2.8.5** | [AppNavigation.kt](app/src/main/java/com/digitalsafety/app/navigation/AppNavigation.kt) | Screen-to-screen navigation handle karta hai with back stack |
| **lifecycle-runtime-compose 2.8.7** | ViewModels, LaunchedEffect | `collectAsState()`, `repeatOnLifecycle()` — lifecycle-aware data collection |
| **lifecycle-viewmodel-compose 2.8.7** | Har ViewModel | `viewModel()` composable function provide karta hai |
| **Room 2.6.1 (runtime + ktx + compiler)** | Database layer | Local SQLite database — type-safe queries, compile-time verification |
| **KSP (Room compiler)** | Compile time | Room DAOs ka implementation generate karta hai — kapt se faster |
| **DataStore Preferences 1.1.1** | Future use (declared) | Key-value storage for settings — SharedPreferences ka modern replacement |
| **Coroutines Android 1.9.0** | Repository, ViewModel | Async operations (DB queries, API calls) — `Dispatchers.IO`, `withContext()` |
| **core-ktx 1.15.0** | Throughout | Kotlin extension functions for Android APIs |
| **activity-compose 1.9.3** | [MainActivity.kt](app/src/main/java/com/digitalsafety/app/MainActivity.kt) | `setContent {}`, `enableEdgeToEdge()` — Activity + Compose bridge |

> [!IMPORTANT]
> **Kyun Hilt nahi use kiya?** Developer ke laptop mein 8GB RAM hai — Hilt ka annotation processing build time significantly increase karta hai. Manual DI (`AppContainer`) lightweight aur fast hai MVP ke liye.

---

#### [`gradle.properties`](gradle.properties)

**Kya hai:** Gradle build optimizations.

| Property | Kaam | Kyun |
|----------|------|------|
| `org.gradle.jvmargs=-Xmx2048m` | Gradle JVM ko 2GB RAM deta hai | 8GB laptop pe balanced allocation |
| `org.gradle.parallel=true` | Parallel module builds | Multi-module builds fast |
| `org.gradle.caching=true` | Build cache enable | Incremental builds fast |
| `org.gradle.configuration-cache=true` | Configuration phase cache | Repeated builds bahut fast |
| `android.useAndroidX=true` | AndroidX libraries use karo | Support library deprecated hai |
| `android.nonTransitiveRClass=true` | R class sirf apne module ka | Build size reduce, less conflicts |
| `ksp.incremental=true` | KSP incremental processing | Room code generation faster |

---

#### [`settings.gradle.kts`](settings.gradle.kts)

**Kya hai:** Project structure define karta hai — konse modules include karne hain, kaha se dependencies download karni hain.

- `rootProject.name = "DigitalSafety"` — project ka naam
- `include(":app")` — sirf ek module hai (single-module project)
- Repositories: Google (Android libs), Maven Central (Kotlin, coroutines), Gradle Plugin Portal

---

### 📱 App Entry Points

---

#### [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml)

**Kya hai:** Android OS ko batata hai app kya kya kar sakta hai — permissions, activities, app class.

| Element | Kaam | Kyun Zaroori Hai |
|---------|------|-------------------|
| `PACKAGE_USAGE_STATS` | Usage data access permission | Core feature — bina iske app kuch track nahi kar sakta |
| `QUERY_ALL_PACKAGES` | Sab installed apps query karna | Android 11+ pe required — warna PackageManager sirf limited apps dikhata hai |
| `POST_NOTIFICATIONS` | Notifications bhejne ke liye | Future feature — usage alerts ke liye |
| `android:name=".DigitalSafetyApp"` | Custom Application class | DI container initialization |
| `android:exported="true"` on Activity | Launcher se open ho sake | Launcher intent ke liye mandatory |
| `tools:ignore="ProtectedPermissions"` | Lint warning suppress | `PACKAGE_USAGE_STATS` protected hai — but user manually grant karta hai Settings se |

> [!WARNING]
> `QUERY_ALL_PACKAGES` — Play Store pe publish karne ke liye Google ka declaration form bharna padega explaining why this permission is needed.

---

#### [`DigitalSafetyApp.kt`](app/src/main/java/com/digitalsafety/app/DigitalSafetyApp.kt)

**Kya hai:** Custom `Application` class — app start hone pe sabse pehle run hota hai.

**Kaam:**
- `AppContainer` initialize karta hai — ye DI container hai jo saari dependencies lazily create karta hai
- `lateinit var container` — kyunki `onCreate()` mein initialize hota hai, constructor mein nahi

**Kyun Application class use kiya:**
- Singleton lifecycle — app ke saath jeeta marta hai
- `AppContainer` ko kahi se bhi access kar sakte hain via `(application as DigitalSafetyApp).container`
- Lightweight — koi heavy initialization nahi

**Kaha use hota hai:** Har ViewModel mein — `(application as DigitalSafetyApp).container` se dependencies lete hain.

---

#### [`MainActivity.kt`](app/src/main/java/com/digitalsafety/app/MainActivity.kt)

**Kya hai:** App ki single Activity — Compose UI ka host.

**Key features:**

| Feature | Kaam | Kyun |
|---------|------|------|
| `ComponentActivity` | Compose-compatible Activity base class | `setContent {}` ke liye zaroori |
| `enableEdgeToEdge()` | Status bar + navigation bar transparent | Modern Android look — content goes behind system bars |
| `setContent { DigitalSafetyTheme { ... } }` | Compose UI tree start | Theme wrap karta hai puri app ko |
| `Surface(Modifier.fillMaxSize())` | Root surface | Background color apply karta hai |
| `AppNavigation()` | Navigation host | 4 screens ka navigation handle |

**Kyun single Activity:** Modern Android architecture — saare screens Compose destinations hain, multiple activities ki zaroorat nahi.

---

### 🧭 Navigation

---

#### [`Screen.kt`](app/src/main/java/com/digitalsafety/app/navigation/Screen.kt)

**Kya hai:** Navigation routes aur bottom nav items define karta hai.

**Structure:**
```
sealed class Screen(route, label, selectedIcon, unselectedIcon)
├── Home      → "home"      → 🏠 DashboardScreen
├── Usage     → "usage"     → 📊 UsageScreen  
├── Footprint → "footprint" → 🔏 FootprintScreen
└── Settings  → "settings"  → ⚙️ SettingsScreen
```

**Kyun sealed class:** 
- Compile-time safety — koi nayi Screen add kare toh `when` mein error aayegi
- Har screen ke saath selected/unselected icons bundled hain

**Kyun filled/outlined icons:** Selected tab filled icon dikhata hai, unselected outlined — Material 3 standard pattern.

**`bottomNavItems`** — Bottom bar mein konse items dikhne chahiye (ordered list).

---

#### [`AppNavigation.kt`](app/src/main/java/com/digitalsafety/app/navigation/AppNavigation.kt)

**Kya hai:** Main navigation scaffold — bottom bar + screen routing.

**Key concepts:**

| Concept | Kya Karta Hai | Kyun |
|---------|---------------|------|
| `rememberNavController()` | Navigation state manage | Compose mein navigation controller create karta hai |
| `Scaffold(bottomBar = ...)` | Layout with bottom bar | Material 3 standard scaffold — bottomBar fix rehta hai |
| `NavigationBar` + `NavigationBarItem` | Bottom navigation | Material 3 bottom nav implementation |
| `NavHost(startDestination = "home")` | Screen container | Routes ko composable screens se map karta hai |
| `popUpTo(findStartDestination) + saveState` | Back stack management | Tabs switch karne pe purana state save hota hai |
| `launchSingleTop = true` | Same tab pe fir se click karne se duplicate na bane | |
| `restoreState = true` | Tab pe wapas aane pe purana state restore ho | |

**`onViewAllUsage` callback:** DashboardScreen se "View all" click karne pe Usage tab pe navigate karta hai — programmatic navigation.

---

### 🎨 Theme System

---

#### [`Color.kt`](app/src/main/java/com/digitalsafety/app/core/theme/Color.kt)

**Kya hai:** Puri app ka color palette — ek jagah define, har jagah use.

**Color Groups & Kyun:**

| Group | Colors | Purpose | Kyun Ye Colors |
|-------|--------|---------|----------------|
| **Primary (Teal)** | `#0D9488`, `#14B8A6`, `#0F766E` | Main brand color | Teal = digital health, calm, trust — wellbeing app ke liye perfect |
| **Secondary (Indigo)** | `#6366F1`, `#818CF8` | Accent/secondary actions | Indigo = digital/tech vibe — app ka digital context represent karta hai |
| **Tertiary (Amber)** | `#F59E0B` | Warnings, attention | Universal warning color |
| **Risk levels** | Green → Amber → Orange → Red | Permission exposure levels | Traffic light intuition — user instantly samajh jaata hai |
| **Wellbeing score** | Green → Lime → Amber → Red | Score visualization | Gradient from excellent to poor |
| **Surfaces** | Slate 50/900 for light/dark | Background, cards | Neutral slate palette — content pe focus |
| **Category colors** | Pink, Violet, Blue, etc. | Category breakdown charts | Distinct colors for each category — chart mein differentiate |

**Kyun externalized:** Branding change karna ho toh sirf ye file change karo — puri app update.

---

#### [`Theme.kt`](app/src/main/java/com/digitalsafety/app/core/theme/Theme.kt)

**Kya hai:** Material 3 theme configuration — light mode, dark mode, system bars.

**Key features:**

| Feature | Kaam |
|---------|------|
| `LightColorScheme` | Light mode ke colors map |
| `DarkColorScheme` | Dark mode ke colors map |
| `dynamicColor = false` (default) | Dynamic color disabled — brand colors consistent rahen |
| `isSystemInDarkTheme()` | System setting follow karta hai |
| `SideEffect { window.statusBarColor = Transparent }` | Transparent system bars — edge-to-edge ke liye |
| `isAppearanceLightStatusBars` | Status bar icons ka color dark/light mode ke according |

**Kaha use hota hai:** [MainActivity.kt](app/src/main/java/com/digitalsafety/app/MainActivity.kt) — `DigitalSafetyTheme { }` se puri app wrap hoti hai.

**Kyun Dynamic Color disabled:** App ki apni brand identity hai (Teal + Indigo) — agar Dynamic Color enable karein toh phone ke wallpaper ke according colors change ho jayenge, brand consistency khatam.

---

#### [`Type.kt`](app/src/main/java/com/digitalsafety/app/core/theme/Type.kt)

**Kya hai:** Typography scale — font sizes, weights, spacing for different text roles.

| Role | Size | Use Case |
|------|------|----------|
| `displayLarge` (40sp Bold) | "4h 23m" total usage number | Big hero numbers |
| `displayMedium` (32sp Bold) | Dashboard total time | Secondary hero |
| `headlineLarge` (24sp SemiBold) | Section titles | Page headers |
| `titleMedium` (16sp Medium) | Card titles | Card headers |
| `bodyMedium` (14sp Normal) | General text | Descriptions |
| `labelSmall` (10sp Medium) | Badges, small UI | Chips, disclaimers |

**Kyun custom Google Fonts nahi:** Extra download avoid karna tha — system font (Roboto on most Android) adequate hai for data-heavy UI. Statistics readability prioritize kiya.

**Kyun negative letterSpacing on display:** Large numbers mein letters thoda close aate hain — looks more professional for numeric data.

---

### 💾 Database Layer

---

#### [`AppDatabase.kt`](app/src/main/java/com/digitalsafety/app/core/database/AppDatabase.kt)

**Kya hai:** Room database ka main class — tables, DAOs, database creation.

| Feature | Kaam | Kyun |
|---------|------|------|
| 7 entities registered | Database schema | Har entity ek SQLite table ban jaati hai (including `BrowserVisitEntity`) |
| `version = 3` | Schema version | v1: core tracking, v2: wellbeing score & goals, v3: browser visits |
| `exportSchema = true` | JSON schema files generate | Migration debugging + testing (`app/schemas/.../1.json`, `2.json`, `3.json`) |
| `SeedDatabaseCallback` | First run pe default categories insert | App ko pata hona chahiye ki categories kya hain |
| `fallbackToDestructiveMigration()` | Schema change pe DB delete + recreate | MVP ke liye OK — production mein proper migrations lagani hongi |

**9 Default Categories seeded:**
Social Media, Entertainment, Education, Productivity, Communication, Gaming, Browsing, Utilities, Other

**Kyun Room use kiya:**
- SQLite ka Kotlin-friendly wrapper — type-safe queries
- Compile-time SQL verification — galat query compile nahi hogi
- Flow support — data change hone pe UI auto-update
- KSP se code generate hota hai — fast build

---

#### Entities (Database Tables)

---

##### [`AppInfoEntity.kt`](app/src/main/java/com/digitalsafety/app/core/database/entities/AppInfoEntity.kt)

**Table:** `app_info`  
**Kaam:** Tracked apps ki info store karta hai.

| Column | Type | Kaam |
|--------|------|------|
| `packageName` (PK) | String | Unique app identifier (e.g., `com.instagram.android`) |
| `appName` | String | User-visible name ("Instagram") |
| `categoryId` | String | Category reference ("social_media") |
| `firstSeen` | Long | Pehli baar kab dikha usage mein |
| `lastSeen` | Long | Last kab use hua |
| `isInstalled` | Boolean | Abhi installed hai ya nahi |

**Kyun icon store nahi kiya:** Icons large hote hain — DB heavy ho jaata. Icons `PackageManager` se on-demand load hote hain aur memory mein cache hote hain.

**Kaha use hota hai:** [UsageRepository](app/src/main/java/com/digitalsafety/app/tracking/repository/UsageRepository.kt), [DashboardViewModel](app/src/main/java/com/digitalsafety/app/dashboard/DashboardViewModel.kt), [FootprintViewModel](app/src/main/java/com/digitalsafety/app/footprint/FootprintViewModel.kt)

---

##### [`UsageSessionEntity.kt`](app/src/main/java/com/digitalsafety/app/core/database/entities/UsageSessionEntity.kt)

**Table:** `usage_session`  
**Kaam:** Individual foreground sessions store karta hai — "user ne Instagram 3:15 se 3:28 tak use kiya."

| Column | Kaam |
|--------|------|
| `id` (PK, auto) | Unique session ID |
| `packageName` (FK → app_info) | Konsa app |
| `startTime` | Session start epoch ms |
| `endTime` | Session end epoch ms |
| `durationMs` | Duration (endTime - startTime) |
| `date` | "yyyy-MM-dd" for easy daily queries |

**Indices:** `packageName`, `date`, composite `(packageName, date)` — fast lookups.  
**ForeignKey CASCADE:** AppInfo delete hone pe sessions bhi delete.

**Kaha use hota hai:** [UsageEventProcessor](app/src/main/java/com/digitalsafety/app/tracking/UsageEventProcessor.kt) create karta hai, [UsageSessionDao](app/src/main/java/com/digitalsafety/app/core/database/dao/UsageSessionDao.kt) se query.

---

##### [`DailyUsageEntity.kt`](app/src/main/java/com/digitalsafety/app/core/database/entities/DailyUsageEntity.kt)

**Table:** `daily_usage`  
**Kaam:** Pre-computed daily aggregate — session data ko daily summary mein reduce karta hai.

| Column | Kaam |
|--------|------|
| `packageName + date` (composite PK) | Unique per app per day |
| `totalDurationMs` | Puri din ki total usage ek app ki |
| `openCount` | Kitni baar khola |
| `firstUsed` | Subah sabse pehle kab use kiya |
| `lastUsed` | Raat ko last kab use kiya |

**Kyun daily aggregate alag table:** Dashboard pe har baar hazaron sessions process karna expensive hai. Daily aggregate pre-computed hota hai — fast reads.

**Kaha use hota hai:** Dashboard, Usage screen, Wellbeing score computation, Insights engine — practically everywhere.

---

##### [`CategoryEntity.kt`](app/src/main/java/com/digitalsafety/app/core/database/entities/CategoryEntity.kt)

**Table:** `category`  
**Kaam:** App categories store karta hai.

| Column | Kaam |
|--------|------|
| `id` (PK) | "social_media", "gaming" etc. |
| `name` | Display name ("Social Media") |
| `iconName` | Material icon reference |
| `sortOrder` | List mein display order |
| `isCustom` | User-created category or default |

**Kaha use hota hai:** [CategoryResolver](app/src/main/java/com/digitalsafety/app/tracking/CategoryResolver.kt), Dashboard category breakdown.

---

##### [`WellbeingGoalEntity.kt`](app/src/main/java/com/digitalsafety/app/core/database/entities/WellbeingGoalEntity.kt)

**Table:** `wellbeing_goal`  
**Kaam:** User ke goals aur per-app limits store karta hai.

**Two types of rows in same table:**

| Type | packageName | Meaning |
|------|-------------|---------|
| `daily_goal` | `__global__` | User ka daily screen time goal (default 4 hours) |
| `app_limit` | actual pkg name | Per-app time limit |

**Kyun ek table mein do types:** Extra table + joins avoid — composite key (`type + packageName`) unique hai.

**Helper functions:**
- `WellbeingGoalEntity.dailyGoal(limitMs)` — daily goal create karta hai
- `WellbeingGoalEntity.appLimit(pkg, limitMs)` — app limit create karta hai

**Kaha use hota hai:** [WellbeingRepository](app/src/main/java/com/digitalsafety/app/wellbeing/WellbeingRepository.kt), [SettingsScreen](app/src/main/java/com/digitalsafety/app/settings/ui/SettingsScreen.kt), [DashboardViewModel](app/src/main/java/com/digitalsafety/app/dashboard/DashboardViewModel.kt) (insights)

---

##### [`WellbeingScoreEntity.kt`](app/src/main/java/com/digitalsafety/app/core/database/entities/WellbeingScoreEntity.kt)

**Table:** `wellbeing_score`  
**Kaam:** Daily computed wellbeing score persist karta hai.

| Column | Kaam |
|--------|------|
| `date` (PK) | "yyyy-MM-dd" |
| `score` | 0-100 integer |
| `factorsBreakdown` | "factorName:value\|factorName:value" — delimited string |
| `computedAt` | Kab compute hua |

**Kyun factors delimited string mein:** Complex join tables avoid — factors simple data hai, JSON/delimited string sufficient.

---

##### [`BrowserVisitEntity.kt`](app/src/main/java/com/digitalsafety/app/core/database/entities/BrowserVisitEntity.kt)

**Table:** `browser_visit` *(added in Room schema version 3)*  
**Kaam:** Opt-in `BrowserTrackingService` (`AccessibilityService`) dwara detect kiye gaye completed browser domain visits store karta hai. Sirf domain name, browser package, aur timestamps save hote hain — koi page content, passwords, ya form data nahi.

| Column | Type | Kaam |
|--------|------|------|
| `id` (PK, auto) | Long | Unique visit ID |
| `domain` | String | Normalized domain (e.g., `"youtube.com"`) |
| `originalDomain` | String | Normalization se pehle domain (e.g., `"m.youtube.com"`) |
| `browserPackage` | String | Browser package name (e.g., `"com.android.chrome"`) |
| `startTime` | Long | Visit start epoch ms |
| `endTime` | Long | Visit end epoch ms |
| `durationMs` | Long | Visit duration in ms |
| `dateKey` | String | Per-day queries ke liye `"yyyy-MM-dd"` |

**Indices:** `dateKey`, `domain`, `startTime`.

**Kaha use hota hai:** `BrowserHistoryRepository`, `BrowserVisitDao`, `FootprintViewModel`.

---

#### DAOs (Data Access Objects)

---

##### [`AppInfoDao.kt`](app/src/main/java/com/digitalsafety/app/core/database/dao/AppInfoDao.kt)

| Method | Return | Kaam |
|--------|--------|------|
| `insert()` | - | Naya app add (IGNORE if exists) |
| `insertAll()` | - | Batch insert |
| `update()` | - | Full update |
| `getByPackageName()` | `AppInfoEntity?` | Single app lookup |
| `getAllInstalled()` | `Flow<List>` | Sab installed apps (reactive) |
| `getAll()` | `Flow<List>` | Sab apps (reactive) |
| `updateLastSeen()` | - | Last usage timestamp update |
| `updateCategory()` | - | Category change |
| `updateInstallStatus()` | - | Install/uninstall track |

**Kyun `OnConflictStrategy.IGNORE`:** Same app dobara insert ho toh error nahi aata — silently skip.

---

##### [`DailyUsageDao.kt`](app/src/main/java/com/digitalsafety/app/core/database/dao/DailyUsageDao.kt)

| Method | Kaam |
|--------|------|
| `insertAll()` | Daily aggregates bulk insert (REPLACE) |
| `getUsageForDate(date)` | Ek din ka usage |
| `getUsageForDateRange(start, end)` | Date range ka raw data |
| `getTotalUsageForDate(date)` | Total ms for a day |
| `getAggregatedUsageForRange(start, end)` | Multi-day aggregated data (GROUP BY packageName) |
| `getUsageHistoryForApp(pkg, limit)` | Ek app ka history (30 days) |
| `deleteUsageForDate(date)` | Old data delete before re-insert |

**Kyun `REPLACE` strategy:** Same day ka data refresh karne pe purana overwrite hona chahiye.

---

##### [`UsageSessionDao.kt`](app/src/main/java/com/digitalsafety/app/core/database/dao/UsageSessionDao.kt), [`CategoryDao.kt`](app/src/main/java/com/digitalsafety/app/core/database/dao/CategoryDao.kt), [`WellbeingGoalDao.kt`](app/src/main/java/com/digitalsafety/app/core/database/dao/WellbeingGoalDao.kt), [`WellbeingScoreDao.kt`](app/src/main/java/com/digitalsafety/app/core/database/dao/WellbeingScoreDao.kt)

Standard CRUD operations for their respective entities. All follow the same patterns — `suspend` for one-shot operations, `Flow<>` for reactive observation.

---

##### [`BrowserVisitDao.kt`](app/src/main/java/com/digitalsafety/app/core/database/dao/BrowserVisitDao.kt)

*(Added in Room schema version 3)* `browser_visit` table ke queries aur cleanup operations:

| Method | Return | Kaam |
|--------|--------|------|
| `insertVisit(visit)` | `Long` | Visit insert (`OnConflictStrategy.REPLACE`) |
| `getVisitsForDate(dateKey)` | `Flow<List<BrowserVisitEntity>>` | Ek din ke visits (newest first) |
| `getVisitsBetween(startTime, endTime)` | `Flow<List<BrowserVisitEntity>>` | Time range ke visits |
| `getVisitsForDateRange(startDate, endDate)` | `Flow<List<BrowserVisitEntity>>` | Date range ke visits |
| `getAggregatedDomainUsage(startDate, endDate)` | `Flow<List<DomainUsageAggregate>>` | Per-domain aggregated duration, visit count, first/last visit |
| `getVisitsForDomain(domain, startDate, endDate)` | `Flow<List<BrowserVisitEntity>>` | Single domain ke visits |
| `deleteVisitsForDate(dateKey)` | - | Ek din ke visits delete |
| `deleteVisit(id)` | - | Single visit delete |
| `clearAllBrowserHistory()` | - | Saari browser visit history delete |
| `deleteOldVisits(beforeDate)` | - | Old visits cleanup |
| `getTotalVisitCount()` | `Int` | Total stored visits count |

---

### 🔌 Dependency Injection

---

#### [`AppContainer.kt`](app/src/main/java/com/digitalsafety/app/core/di/AppContainer.kt)

**Kya hai:** Manual DI container — sab dependencies lazily create karta hai.

**Dependencies graph:**

```
AppContainer
├── database (AppDatabase) ── lazy
├── usageTracker (UsageTracker) ── lazy
├── usageEventProcessor (UsageEventProcessor) ── lazy
├── categoryResolver (CategoryResolver) ── lazy
├── permissionAnalyzer (PermissionAnalyzer) ── lazy
├── usageRepository (UsageRepository) ── lazy
│   └── depends on: usageTracker, processor, categoryResolver, 3 DAOs
├── wellbeingRepository (WellbeingRepository) ── lazy
│   └── depends on: 4 DAOs
└── browserHistoryRepository (BrowserHistoryRepository) ── lazy
    └── depends on: browserVisitDao
```

**Kyun Hilt/Dagger nahi:**
1. **8GB laptop** — Hilt ka annotation processing bahut RAM khata hai
2. **Single module project** — manual DI simple aur readable hai
3. **~10 dependencies** — manageable without DI framework
4. **Build speed** — KSP (Room) + Hilt = double annotation processing overhead

**Kyun `by lazy`:** Dependencies tab banti hain jab pehli baar access hoti hain — app start fast rehta hai.

---

### 📡 Tracking Layer

---

#### [`UsageTracker.kt`](app/src/main/java/com/digitalsafety/app/tracking/UsageTracker.kt)

**Kya hai:** Android `UsageStatsManager` ka wrapper — raw usage events query karta hai.

**3 main functions:**

| Function | Kaam | Return |
|----------|------|--------|
| `hasUsagePermission()` | Permission check via `AppOpsManager` | Boolean |
| `getUsageSettingsIntent()` | Settings page ka intent | Intent |
| `queryEvents(start, end)` | Raw events fetch | `List<UsageEventData>` |

**Kyun `UsageEvents` use kiya `queryUsageStats()` ki jagah:**
- `queryUsageStats()` approximate data deta hai — session durations galat aati hain
- `UsageEvents` precise RESUMED/PAUSED events deta hai — accurate session calculation

**Events filter:**
- Sirf `ACTIVITY_RESUMED` aur `ACTIVITY_PAUSED` — ye foreground transitions hain
- Baaki events (notification, configuration change) ignore

**Kyun `UsageEventData` alag data class:**
- Android ke `UsageEvents.Event` object reuse hota hai internally — copy karna zaroori
- Decoupled from Android — testable without Android framework

**Permission check approach:**
- `AppOpsManager.unsafeCheckOpNoThrow()` (API 29+) / `checkOpNoThrow()` (older)
- Ye "special" permission hai — runtime dialog se nahi milta, Settings se manually toggle karna padta hai

---

#### [`UsageEventProcessor.kt`](app/src/main/java/com/digitalsafety/app/tracking/UsageEventProcessor.kt)

**Kya hai:** Core state machine — raw events ko meaningful sessions mein convert karta hai.

**Algorithm:**

```
For each event (chronological):
  ACTIVITY_RESUMED → record start time for this package
  ACTIVITY_PAUSED  → close session = end - start = duration
  
Validations:
  - Duration >= 1 second (filter sub-second flickers)
  - Duration <= 12 hours (prevent orphaned event issues)
  - Skip excluded packages (launchers, system UI, our own app)
```

**Excluded packages:**
- `com.digitalsafety.app` (own app)
- `android`, `com.android.systemui` (system)
- Various launchers: Pixel, Samsung, Xiaomi, Huawei, AOSP

**Kyun launcher exclude:** User launcher pe kuch nahi karta — sirf swipe/tap karta hai. Launcher usage misleading hoti hai.

**Two outputs:**
1. `processEventsToSessions()` → `List<UsageSessionEntity>` — individual sessions
2. `aggregateDailyUsage()` → `List<DailyUsageEntity>` — per-app daily totals

**Edge cases handled:**
- Orphaned RESUMED (no matching PAUSED) — skip, don't create fake data
- Orphaned PAUSED (no matching RESUMED) — skip
- Currently foreground app — don't close session prematurely

---

#### [`CategoryResolver.kt`](app/src/main/java/com/digitalsafety/app/tracking/CategoryResolver.kt)

**Kya hai:** Package name se human-readable category resolve karta hai.

**3-tier resolution strategy:**

```
1. CURATED_CATEGORIES map check (100+ popular apps mapped)
   ↓ not found
2. Android's ApplicationInfo.category (API 26+)
   ↓ returns UNDEFINED
3. Default → "other"
```

**Kyun curated map sabse pehle:**
- `ApplicationInfo.category` ~60% apps pe `UNDEFINED` return karta hai
- Play Store categories alag hoti hain system categories se
- Curated map reliable hai popular apps ke liye

**Curated map coverage:**
- **Social Media:** Instagram, Facebook, TikTok, Snapchat, Reddit, LinkedIn, Discord, Telegram (13 apps)
- **Entertainment:** YouTube, Netflix, Spotify, Hotstar, JioSaavn, MX Player (14 apps)
- **Communication:** WhatsApp, Gmail, Zoom, Slack, Google Meet (13 apps)
- **Education:** Classroom, Duolingo, Khan Academy, Byju's, Unacademy (8 apps)
- **Productivity:** Google Docs/Sheets/Slides, MS Office, Notion, Todoist (12 apps)
- **Browsing:** Chrome, Firefox, Brave, Opera, Edge, Samsung Internet (10 apps)
- **Gaming:** CoC, PUBG, Free Fire, Minecraft, Among Us (10 apps)

**Helper functions:**
- `getAppName(pkg)` — PackageManager se app ka display name
- `isUserApp(pkg)` — System app hai ya user app? System apps exclude karte hain (except selected ones)

**`ALWAYS_TRACK_PACKAGES`** — System apps jo user important maanta hai (Chrome, YouTube, Gmail, Camera etc.)

---

#### [`PermissionAnalyzer.kt`](app/src/main/java/com/digitalsafety/app/tracking/PermissionAnalyzer.kt)

**Kya hai:** Installed apps ki sensitive permissions analyze karta hai — read-only, kuch modify nahi karta.

**10 Sensitive Permission Categories:**

| Permission | Kya Access Deta Hai |
|------------|---------------------|
| Location | Device location |
| Background Location | Location jab app use nahi ho raha |
| Camera | Photos/video capture |
| Microphone | Audio recording |
| Contacts | Contact list read/write |
| Phone | Call logs, phone state |
| SMS | Text messages read/send |
| Calendar | Calendar events |
| Storage (Photos & Media) | Files, photos, videos |
| Body Sensors | Heart rate etc. |

**Exposure Level calculation:**
- **HIGH:** 3+ sensitive permissions granted
- **MODERATE:** 1-2 granted
- **LOW:** 0 granted

**Filtering approach:**
- `getLaunchablePackages()` — sirf apps jinke paas launcher intent hai (user-visible)
- Framework packages exclude (no launcher entry)
- Own app exclude

**Kaha use hota hai:** [FootprintViewModel](app/src/main/java/com/digitalsafety/app/footprint/FootprintViewModel.kt) — Footprint screen pe dikhata hai.

---

#### [`UsageRepository.kt`](app/src/main/java/com/digitalsafety/app/tracking/repository/UsageRepository.kt)

**Kya hai:** Single source of truth for all usage data — fetching, processing, storing orchestrate karta hai.

**`refreshTodayUsage()` — Main refresh pipeline:**

```
1. Query raw events from Android (UsageTracker)
2. Process into sessions (UsageEventProcessor)  
3. Ensure AppInfo exists for each package (AppInfoDao)
4. Delete old sessions + insert fresh (UsageSessionDao)
5. Compute daily aggregates + persist (DailyUsageDao)
```

**Kyun delete + insert (not update):**
- Usage data change hota rehta hai jab tak din khatam nahi hota
- Replace strategy ensures latest data always correct

**Period support:**
- `UsagePeriod.TODAY` → refresh today
- `UsagePeriod.YESTERDAY` → refresh yesterday
- `WEEK/MONTH/THREE_MONTHS` → only refresh today (past data already persisted)

**Kyun past days re-fetch nahi:** UsageStatsManager ka data past days ke liye stable hota hai — sirf today ka data change hota rehta hai.

---

### 🧠 Business Logic Engines

---

#### [`WellbeingScoreEngine.kt`](app/src/main/java/com/digitalsafety/app/wellbeing/WellbeingScoreEngine.kt)

**Kya hai:** Pure computation engine — Wellbeing Score calculate karta hai (0-100).

**No Android dependency — fully testable with plain JUnit.**

**4 Factors (25 points each = 100 total):**

| Factor | Full Marks (25) | Zero (0) | Formula |
|--------|----------------|----------|---------|
| **Screen Time vs Goal** | Usage ≤ 50% of goal | ≥ 150% of goal | Linear interpolation |
| **Social Media Ratio** | ≤ 10% of total | ≥ 50% of total | Linear interpolation |
| **App Opens Frequency** | ≤ 50 opens | ≥ 200 opens | Linear interpolation |
| **Usage Diversity** | Entropy ≥ 0.7 (diverse) | ≤ 0.2 (one app dominates) | Shannon entropy |

**Shannon Entropy — Kya hai:**
- Information theory se concept — measures "randomness" of distribution
- Agar user sirf 1 app use karta hai → entropy = 0 (concentrated)
- Agar user 10 apps equally use karta hai → entropy = 1 (diverse)
- Diverse usage = healthier digital habits

**Score Labels:**
- 80-100: "Good"
- 60-79: "Moderate"  
- 40-59: "Needs Attention"
- 0-39: "High Usage"

**Kyun 4 factors equally weighted:** Simplicity — MVP mein configurable weights add karne se complexity badhti. Equal weights fair starting point.

---

#### [`DailyInsightsEngine.kt`](app/src/main/java/com/digitalsafety/app/insights/DailyInsightsEngine.kt)

**Kya hai:** Rule-based insights generator — smart tips aur observations generate karta hai usage data se.

**No Android dependency — pure Kotlin.**

**8 Insight Rules (priority ordered):**

| Priority | Insight | Condition | Example |
|----------|---------|-----------|---------|
| 10 | Goal exceeded/remaining | Daily goal set hai | "🎯 1h 15m above your daily goal" |
| 9 | Most used app | Any app used | "📱 Instagram was your most-used app — 2h 30m" |
| 8 | Yesterday comparison | Yesterday data available | "📈 Usage 45m higher than yesterday" |
| 7 | Social media % | Social media apps used | "📊 Social Media 35% of screen time" |
| 6 | Top category | Category data available | "🏷️ Entertainment 40% of screen time" |
| 5 | App limit status | Per-app limits set | "⚠️ Instagram exceeded limit by 20m" |
| 4 | App opens count | Any opens | "👆 You opened apps 87 times today" |
| 3 | Wellbeing score | Score computed | "💚 Wellbeing score 72/100" |

**Max 5 insights displayed** (top by priority).

**Kaha use hota hai:** [DashboardViewModel](app/src/main/java/com/digitalsafety/app/dashboard/DashboardViewModel.kt) → [DashboardScreen](app/src/main/java/com/digitalsafety/app/dashboard/ui/DashboardScreen.kt) (Daily Insights Card)

---

#### [`WellbeingRepository.kt`](app/src/main/java/com/digitalsafety/app/wellbeing/WellbeingRepository.kt)

**Kya hai:** Wellbeing score computation, goal management, limit status orchestrate karta hai.

**Key operations:**

| Function | Kaam |
|----------|------|
| `computeAndSaveTodayScore()` | Today ka data fetch → WellbeingScoreEngine se compute → Room mein save |
| `setDailyGoal(limitMs)` | Daily goal set/update |
| `setAppLimit(pkg, limitMs)` | Per-app limit set |
| `removeAppLimit(pkg)` | Limit remove |
| `getAppLimitStatus(pkg)` | WITHIN / NEAR (80%+) / EXCEEDED |

**`LimitStatus` enum:**
- `WITHIN` — limit ke andar
- `NEAR` — 80%+ of limit
- `EXCEEDED` — limit cross
- `NO_LIMIT` — koi limit set nahi

---

### 📊 ViewModels

---

#### [`DashboardViewModel.kt`](app/src/main/java/com/digitalsafety/app/dashboard/DashboardViewModel.kt)

**Kya hai:** Dashboard screen ka brain — data loading, permission handling, insights generation.

**State flows:**

| StateFlow | Type | Kaam |
|-----------|------|------|
| `hasPermission` | Boolean | Permission granted hai ya nahi |
| `isLoading` | Boolean | Data load ho raha hai |
| `error` | String? | Error message |
| `todayUsage` | List<DailyUsageEntity> | Aaj ka per-app usage |
| `yesterdayUsage` | List<DailyUsageEntity> | Kal ka usage (comparison ke liye) |
| `allApps` | List<AppInfoEntity> | Sab tracked apps |
| `insights` | List<Insight> | Generated daily insights |

**`observeAndGenerateInsights()`:**
- `combine()` se 5 flows ko merge karta hai (today, yesterday, apps, dailyGoal, appLimits)
- Koi bhi flow change ho → insights re-generate
- **Reactive** — user kuch bhi kare, insights auto-update

**`recheckPermission()`:** Jab user Settings se wapas aata hai → permission recheck → agar granted toh data refresh.

---

#### [`UsageViewModel.kt`](app/src/main/java/com/digitalsafety/app/usage/UsageViewModel.kt)

**Kya hai:** Usage screen ka ViewModel — supports daily + period view modes.

**Two modes:**
```
UsageMode
├── Daily(date: String)     → "2026-09-17"
└── Period(period: UsagePeriod) → WEEK / MONTH / THREE_MONTHS
```

**`flatMapLatest`:** Mode change hone pe automatically new query trigger — purani cancel.

**Date tabs:** Today + Yesterday + 5 previous days (scrollable).

---

#### [`FootprintViewModel.kt`](app/src/main/java/com/digitalsafety/app/footprint/FootprintViewModel.kt)

**Kya hai:** Digital Footprint & Privacy Exposure screen ka ViewModel.

**Combines 3 data sources:**
1. **Permission analysis** (automatic) — PackageManager se installed apps scan
2. **Manual entries** (user-added) — online accounts manually add
3. **Tracked app data** (from Room) — usage-based app info

**Privacy Exposure Score (0-100, higher = more exposure):**

| Factor | Max Points | Calculation |
|--------|-----------|-------------|
| High-exposure apps | 20 | apps with 3+ perms × 4 |
| Moderate-exposure apps | 15 | apps with 1-2 perms × 2 |
| Granted permissions | 20 | total granted sensitive perms |
| Social media apps | 15 | social media count × 4 |
| Manual entries | 10 | entries × 2 |
| High-risk entries | 12 | high-risk entries × 4 |
| Communication apps | 8 | messaging platforms × 2 |

**Browser detection:** Usage data se browser apps identify karta hai (Chrome, Firefox, etc.) using [KnownBrowsers](app/src/main/java/com/digitalsafety/app/browser/BrowserModels.kt).

> [!NOTE]
> `BrowserModels.kt` sirf app-level browser usage summary represent karta hai (e.g., via `UsageStatsManager`). Opt-in domain-level tracking alag module (`browser/tracking/`, using `BrowserTrackingService` `AccessibilityService` + Room v3 `browser_visit` table) mein implemented hai.

---

#### [`WellbeingViewModel.kt`](app/src/main/java/com/digitalsafety/app/wellbeing/WellbeingViewModel.kt)

**Kya hai:** Wellbeing score + goals/limits management.

**Used by:** [DashboardScreen](app/src/main/java/com/digitalsafety/app/dashboard/ui/DashboardScreen.kt) (score display) + [SettingsScreen](app/src/main/java/com/digitalsafety/app/settings/ui/SettingsScreen.kt) (goal/limit management).

**`appLimitStatuses`** — 3 flows combine karke limit status compute:
- `appLimits` + `todayUsage` + `allApps` → each app ka `WITHIN/NEAR/EXCEEDED` status

---

### 🖥️ UI Screens

---

#### [`DashboardScreen.kt`](app/src/main/java/com/digitalsafety/app/dashboard/ui/DashboardScreen.kt) (861 lines)

**Kya hai:** Home screen — main dashboard with all key information.

**Screen sections (top to bottom):**

1. **TopAppBar** — "Digital Safety" title + refresh button
2. **Permission Request** — agar permission nahi hai toh grant button
3. **Total Usage Card** — "Today's Screen Time: 4h 23m" (big hero number)
4. **Wellbeing Score Card** — circular gauge + stats (score, goal, remaining)
5. **Daily Insights Card** — top 5 smart insights
6. **Quick Stats Row** — most used app + top category
7. **Category Breakdown** — stacked horizontal bar chart + legend
8. **Top Apps Bar Chart** — horizontal bars for top 5 apps
9. **Top Apps List** — detailed cards with icons, duration, open count
10. **"View all" link** — navigate to Usage tab

**Custom Canvas components:**
- **Stacked horizontal bar** — category breakdown mein — pure `Canvas` drawing, no charting library
- **Horizontal bar chart** — top apps mein — simple `Box` with `fillMaxWidth(fraction)`
- **Circular gauge** — wellbeing score mein — `drawArc()` with stroke

**Kyun charting library nahi use kiya:** 
- Dependencies minimize karna tha
- Simple charts hain — Canvas se easily achievable
- APK size small rehta hai

**`repeatOnLifecycle(RESUMED)`:** Jab user screen pe wapas aaye → permission recheck + data refresh. Lifecycle-aware — background mein nahi chalta.

---

#### [`UsageScreen.kt`](app/src/main/java/com/digitalsafety/app/usage/ui/UsageScreen.kt) (13,585 bytes)

**Kya hai:** Detailed usage screen — date/period selection + per-app usage list.

**Features:**
- Date tabs (Today, Yesterday, Sep 15, Sep 14...)
- Period filters (Weekly, Monthly, 3 Months)
- Per-app usage list with icons, durations, progress bars
- Total usage summary header

---

#### [`FootprintScreen.kt`](app/src/main/java/com/digitalsafety/app/footprint/ui/FootprintScreen.kt) (41,971 bytes — largest file)

**Kya hai:** Digital footprint & privacy exposure screen.

**Features:**
- Privacy Exposure Score card
- Permission summary stats (apps analyzed, high-exposure count)
- Per-app permission details with bottom sheet
- Manual footprint entry dialog (add online accounts)
- Browser usage summary
- "Open in Settings" button for each app

---

#### [`SettingsScreen.kt`](app/src/main/java/com/digitalsafety/app/settings/ui/SettingsScreen.kt) (29,969 bytes)

**Kya hai:** Settings & goals management screen.

**Features:**
- Daily screen time goal picker (hours + minutes)
- Per-app time limits management
- Limit status indicators (within/near/exceeded)
- App selection for adding new limits
- About section

---

### 🧰 Utility Files

---

#### [`TimeUtils.kt`](app/src/main/java/com/digitalsafety/app/core/util/TimeUtils.kt)

**Kya hai:** Time formatting aur date computation utilities.

| Function | Kaam | Example |
|----------|------|---------|
| `formatDate(millis)` | Epoch → "yyyy-MM-dd" | `1694956800000` → `"2026-09-17"` |
| `today()` | Aaj ki date | `"2026-09-17"` |
| `startOfDay(date)` | Day start epoch | 00:00:00.000 |
| `endOfDay(date)` | Day end epoch | 23:59:59.999 |
| `daysAgo(n)` | N din pehle ki date | `daysAgo(1)` → yesterday |
| `startOfMonth()` | Month ka pehla din | |
| `formatDuration(ms)` | Human-readable | `"3h 42m"`, `"45m"`, `"<1m"` |
| `formatDurationShort(ms)` | Short label | `"3.7h"`, `"45m"` |
| `isLateNight(ms)` | 11 PM - 6 AM check | Future: late night alerts |

**Kyun `SimpleDateFormat` with `Locale.US`:** Date format consistent rahna chahiye regardless of device locale — "yyyy-MM-dd" database keys ke liye use hota hai.

---

#### [`UsagePeriod.kt`](app/src/main/java/com/digitalsafety/app/core/util/UsagePeriod.kt)

**Kya hai:** Reusable date-range period definitions.

| Period | Label | Range |
|--------|-------|-------|
| `TODAY` | "Today" | today → today |
| `YESTERDAY` | "Yesterday" | yesterday → yesterday |
| `WEEK` | "Last 7 Days" | 6 days ago → today |
| `MONTH` | "This Month" | 1st of month → today |
| `THREE_MONTHS` | "3 Months" | 2 months ago 1st → today |

`isSingleDay` — TODAY/YESTERDAY single-day query use karein, baaki aggregated range query.

---

#### [`SharedComponents.kt`](app/src/main/java/com/digitalsafety/app/core/ui/SharedComponents.kt)

**Kya hai:** Reusable UI components shared across screens.

**`loadAppIcon(context, packageName)`:**
- `PackageManager.getApplicationIcon()` se icon load
- `Drawable` → `Bitmap` → `ImageBitmap` convert (Compose ke liye)
- Error handling: app not installed → null return

**`AppUsageItem` Composable:**
- App icon + name + category + duration + open count + progress bar
- Used in: [DashboardScreen](app/src/main/java/com/digitalsafety/app/dashboard/ui/DashboardScreen.kt), [UsageScreen](app/src/main/java/com/digitalsafety/app/usage/ui/UsageScreen.kt)

**Kyun icon `remember(packageName)` mein:** Recomposition pe har baar icon load nahi hona chahiye — cache hota hai jab tak packageName same hai.

---

#### [`BrowserModels.kt`](app/src/main/java/com/digitalsafety/app/browser/BrowserModels.kt)

**Kya hai:** Browser-related data models — future browser tracking module ke liye prepared.

**`KnownBrowsers`:** 11 browsers mapped — Chrome, Firefox, Brave, Opera, Edge, Samsung Internet, etc.

> [!IMPORTANT]
> `BrowserModels.kt` sirf app-level browser usage summaries (`UsageStatsManager`, e.g., "Chrome: 1h 30m") ke liye hai. Domain-level website tracking ke liye opt-in `BrowserTrackingService` (`AccessibilityService`) aur Room v3 `browser_visit` table `browser/tracking/` mein added hain (Chrome, Edge, Samsung Internet, aur Opera view IDs configured).

---

## 📐 Architecture Decisions Summary

| Decision | Choice | Kyun |
|----------|--------|------|
| **UI Framework** | Jetpack Compose | Modern, declarative, less boilerplate than XML |
| **Design System** | Material 3 | Latest Google design, dark mode + dynamic color support |
| **Architecture** | MVVM + Repository | Clean separation, testable, industry standard |
| **Navigation** | Navigation Compose | Official Compose navigation solution |
| **Database** | Room | Type-safe SQL, compile-time checks, Flow support |
| **DI** | Manual (AppContainer) | Lightweight, fast builds on 8GB laptop |
| **Annotation Processing** | KSP (not KAPT) | 2x faster than KAPT for Room code generation |
| **Async** | Kotlin Coroutines + Flow | Modern async, lifecycle-aware, cancellation support |
| **Charts** | Custom Canvas | No third-party dependency, small APK |
| **Single Activity** | Yes | Compose handles all navigation |
| **Usage Data Source** | UsageEvents (not UsageStats) | More accurate session durations |
| **Category Resolution** | Curated map + system fallback | System category unreliable for 60% of apps |

---

## 📊 Data Flow Diagram

```mermaid
sequenceDiagram
    participant User
    participant Screen
    participant ViewModel
    participant Repository
    participant Android as Android OS
    participant Room as Room DB

    User->>Screen: Opens app
    Screen->>ViewModel: Collects StateFlows
    ViewModel->>Repository: refreshTodayUsage()
    Repository->>Android: queryEvents(startOfDay, now)
    Android-->>Repository: Raw UsageEvents
    Repository->>Repository: processEventsToSessions()
    Repository->>Room: Delete old + Insert sessions
    Repository->>Room: Insert daily aggregates
    Room-->>ViewModel: Flow emits new data
    ViewModel-->>Screen: UI updates automatically
    Screen-->>User: Shows usage data
```

---

## 📁 Complete File Tree

```
Digital Safety/
├── build.gradle.kts                    # Root plugins
├── settings.gradle.kts                 # Project settings
├── gradle.properties                   # Build optimizations
└── app/
    ├── build.gradle.kts                # Dependencies & config
    ├── schemas/                         # Room schema exports
    └── src/main/
        ├── AndroidManifest.xml          # Permissions & components
        ├── res/values/                  # Strings, themes, colors
        └── java/com/digitalsafety/app/
            ├── DigitalSafetyApp.kt      # Application class (DI init)
            ├── MainActivity.kt          # Single activity host
            ├── navigation/
            │   ├── Screen.kt            # Route definitions
            │   └── AppNavigation.kt     # NavHost + BottomBar
            ├── core/
            │   ├── database/
            │   │   ├── AppDatabase.kt   # Room DB v3 + seeding
            │   │   ├── entities/        # 7 entity classes
            │   │   └── dao/             # 7 DAO interfaces
            │   ├── di/
            │   │   └── AppContainer.kt  # Manual DI container
            │   ├── theme/
            │   │   ├── Color.kt         # Color palette
            │   │   ├── Theme.kt         # Material3 theme
            │   │   └── Type.kt          # Typography scale
            │   ├── ui/
            │   │   └── SharedComponents.kt # Reusable composables
            │   └── util/
            │       ├── TimeUtils.kt     # Date/time utilities
            │       └── UsagePeriod.kt   # Period definitions
            ├── tracking/
            │   ├── UsageTracker.kt      # UsageStatsManager wrapper
            │   ├── UsageEventProcessor.kt # Event → Session state machine
            │   ├── CategoryResolver.kt  # Package → Category mapping
            │   ├── PermissionAnalyzer.kt # Privacy permission scanner
            │   └── repository/
            │       └── UsageRepository.kt # Data orchestrator
            ├── dashboard/
            │   ├── DashboardViewModel.kt # Dashboard logic
            │   └── ui/
            │       └── DashboardScreen.kt # Home screen (861 lines)
            ├── usage/
            │   ├── UsageViewModel.kt    # Usage screen logic
            │   └── ui/
            │       └── UsageScreen.kt   # Detailed usage view
            ├── wellbeing/
            │   ├── WellbeingScoreEngine.kt # Score computation (pure Kotlin)
            │   ├── WellbeingRepository.kt  # Score + goals orchestrator
            │   └── WellbeingViewModel.kt   # Wellbeing UI logic
            ├── insights/
            │   └── DailyInsightsEngine.kt  # Rule-based insights (pure Kotlin)
            ├── footprint/
            │   ├── FootprintViewModel.kt   # Privacy analysis logic
            │   └── ui/
            │       └── FootprintScreen.kt  # Footprint screen (largest file)
            ├── browser/
            │   ├── BrowserModels.kt        # Browser detection models
            │   └── tracking/               # Opt-in AccessibilityService, URL extractor,
            │                               # session tracker, repo & diagnostic screen
            └── settings/
                └── ui/
                    └── SettingsScreen.kt   # Goals & limits management
```

**Total: 48 Kotlin files | 7,903 lines of code**

---

> [!TIP]
> **Testing ke liye best candidates:**
> - `WellbeingScoreEngine` — pure Kotlin, no Android dependency
> - `DailyInsightsEngine` — pure Kotlin, no Android dependency  
> - `UsageEventProcessor` — takes simple data classes as input
> - All three testable with plain JUnit (no instrumented tests needed)
