package com.digitalsafety.app.footprint

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.digitalsafety.app.DigitalSafetyApp
import com.digitalsafety.app.browser.BrowserUsageSummary
import com.digitalsafety.app.browser.KnownBrowsers
import com.digitalsafety.app.browser.tracking.BrowserHistoryRepository
import com.digitalsafety.app.browser.tracking.BrowserTrackingService
import com.digitalsafety.app.core.database.dao.DomainUsageAggregate
import com.digitalsafety.app.core.database.entities.AppInfoEntity
import com.digitalsafety.app.core.database.entities.BrowserVisitEntity
import com.digitalsafety.app.core.database.entities.DailyUsageEntity
import com.digitalsafety.app.core.util.SafeLogger
import com.digitalsafety.app.core.util.TimeUtils
import com.digitalsafety.app.core.util.UsagePeriod
import com.digitalsafety.app.tracking.AppPermissionInfo
import com.digitalsafety.app.tracking.ExposureLevel
import com.digitalsafety.app.tracking.PermissionAnalyzer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

// --- Manual entry data models ---

data class FootprintEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val category: FootprintCategory,
    val description: String,
    val riskLevel: RiskLevel,
    val dateAdded: Long = System.currentTimeMillis()
)

enum class FootprintCategory(val displayName: String) {
    SOCIAL_MEDIA("Social Media"),
    EMAIL("Email"),
    FINANCIAL("Financial"),
    SHOPPING("Shopping"),
    CLOUD_STORAGE("Cloud Storage"),
    STREAMING("Streaming"),
    GAMING("Gaming"),
    WORK("Work / Professional"),
    HEALTH("Health"),
    OTHER("Other")
}

enum class RiskLevel(val displayName: String, val weight: Int) {
    LOW("Low", 1),
    MODERATE("Moderate", 2),
    HIGH("High", 3)
}

// --- Score models ---

data class FootprintScore(
    val score: Int,
    val level: ScoreLevel,
    val explanation: String,
    val factors: List<ScoreFactor>
)

enum class ScoreLevel(val displayName: String) {
    LOW("Low Exposure"),
    MODERATE("Moderate Exposure"),
    HIGH("High Exposure")
}

enum class HistoryClearStatus {
    CLEARED,
    ERROR
}

data class ScoreFactor(
    val label: String,
    val detail: String,
    val points: Int
)

// --- Permission summary ---

data class PermissionSummary(
    val appsAnalyzed: Int,
    val appsWithSensitivePerms: Int,
    val appsHighExposure: Int,
    val totalSensitivePermsDetected: Int
)

/**
 * ViewModel for Digital Footprint & Privacy Exposure Analyzer.
 *
 * Combines:
 * - Permission analysis from PackageManager (automatic)
 * - Manual footprint entries (user-added)
 * - Tracked app data from Room
 *
 * into a unified educational privacy exposure score.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FootprintViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as DigitalSafetyApp).container
    private val usageRepository = container.usageRepository
    private val permissionAnalyzer = container.permissionAnalyzer
    private val browserHistoryRepository = container.browserHistoryRepository

    // --- State ---

    /** Manual footprint entries (in-memory — migrate to Room later) */
    private val _entries = MutableStateFlow<List<FootprintEntry>>(emptyList())
    val entries: StateFlow<List<FootprintEntry>> = _entries.asStateFlow()

    /** All tracked apps from Room */
    val trackedApps: StateFlow<List<AppInfoEntity>> = usageRepository.getAllApps()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Permission analysis results */
    private val _analyzedApps = MutableStateFlow<List<AppPermissionInfo>>(emptyList())
    val analyzedApps: StateFlow<List<AppPermissionInfo>> = _analyzedApps.asStateFlow()

    /** Permission summary stats */
    private val _permissionSummary = MutableStateFlow(PermissionSummary(0, 0, 0, 0))
    val permissionSummary: StateFlow<PermissionSummary> = _permissionSummary.asStateFlow()

    /** Loading state for permission analysis */
    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

    /** Footprint score */
    private val _score = MutableStateFlow<FootprintScore?>(null)
    val score: StateFlow<FootprintScore?> = _score.asStateFlow()

    /** Dialog state */
    private val _showAddDialog = MutableStateFlow(false)
    val showAddDialog: StateFlow<Boolean> = _showAddDialog.asStateFlow()

    /** Selected app for detail bottom sheet (null = hidden) */
    private val _selectedApp = MutableStateFlow<AppPermissionInfo?>(null)
    val selectedApp: StateFlow<AppPermissionInfo?> = _selectedApp.asStateFlow()

    /** Browser usage summaries (app-level only — no website tracking) */
    private val _browserUsage = MutableStateFlow<List<BrowserUsageSummary>>(emptyList())
    val browserUsage: StateFlow<List<BrowserUsageSummary>> = _browserUsage.asStateFlow()

    /** Today's usage for browser detection */
    val todayUsage: StateFlow<List<DailyUsageEntity>> = usageRepository.getTodayUsage()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ── Browser History State ────────────────────────────────

    /** Currently selected period for browser history */
    private val _browserPeriod = MutableStateFlow(UsagePeriod.TODAY)
    val browserPeriod: StateFlow<UsagePeriod> = _browserPeriod.asStateFlow()

    /** Aggregated domain usage — reactively updates when period changes */
    val browserDomainUsage: StateFlow<List<DomainUsageAggregate>> = _browserPeriod
        .flatMapLatest { period -> browserHistoryRepository.getAggregatedUsage(period) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** All raw visits for the selected period (for total counts) */
    val browserVisits: StateFlow<List<BrowserVisitEntity>> = _browserPeriod
        .flatMapLatest { period -> browserHistoryRepository.getVisitsForPeriod(period) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Selected domain for detail bottom sheet (null = hidden) */
    private val _selectedDomain = MutableStateFlow<DomainUsageAggregate?>(null)
    val selectedDomain: StateFlow<DomainUsageAggregate?> = _selectedDomain.asStateFlow()

    /** Individual visits for the selected domain — drives the detail bottom sheet */
    val selectedDomainVisits: StateFlow<List<BrowserVisitEntity>> = _selectedDomain
        .flatMapLatest { domain ->
            if (domain != null) {
                browserHistoryRepository.getVisitsForDomain(domain.domain, _browserPeriod.value)
            } else {
                kotlinx.coroutines.flow.flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Total browsing duration for the selected period */
    val browserTotalDuration: StateFlow<Long> = browserDomainUsage
        .map { domains -> domains.sumOf { it.totalDuration } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    /** Number of unique domains visited in the selected period */
    val browserUniqueDomains: StateFlow<Int> = browserDomainUsage
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    /** Total visit count for the selected period */
    val browserTotalVisits: StateFlow<Int> = browserDomainUsage
        .map { domains -> domains.sumOf { it.visitCount } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    /** Clearing progress state for browser history deletion */
    private val _isClearingHistory = MutableStateFlow(false)
    val isClearingHistory: StateFlow<Boolean> = _isClearingHistory.asStateFlow()

    /** One-shot sanitised status message after browser history deletion */
    private val _historyClearStatus = MutableStateFlow<HistoryClearStatus?>(null)
    val historyClearStatus: StateFlow<HistoryClearStatus?> = _historyClearStatus.asStateFlow()

    init {
        // Run permission analysis on startup
        runPermissionAnalysis()

        // Detect browser usage
        viewModelScope.launch {
            todayUsage.collect { usage ->
                _browserUsage.value = detectBrowserUsage(usage)
            }
        }

        // Recompute score when any input changes
        viewModelScope.launch {
            combine(trackedApps, _entries, _analyzedApps) { apps, entries, analyzed ->
                Triple(apps, entries, analyzed)
            }.collect { (apps, entries, analyzed) ->
                _score.value = computeScore(apps, entries, analyzed)
            }
        }
    }

    // --- Public actions ---

    fun openAddDialog() { _showAddDialog.value = true }
    fun closeAddDialog() { _showAddDialog.value = false }

    fun addEntry(entry: FootprintEntry) {
        _entries.value = _entries.value + entry
        _showAddDialog.value = false
    }

    fun removeEntry(id: String) {
        _entries.value = _entries.value.filter { it.id != id }
    }

    fun selectApp(app: AppPermissionInfo) { _selectedApp.value = app }
    fun clearSelectedApp() { _selectedApp.value = null }

    /** Get intent to open Android's app settings page */
    fun getAppSettingsIntent(packageName: String): Intent {
        return permissionAnalyzer.getAppSettingsIntent(packageName)
    }

    fun refreshAnalysis() {
        runPermissionAnalysis()
        viewModelScope.launch {
            try {
                usageRepository.refreshTodayUsage()
            } catch (_: Exception) { }
        }
    }

    // ── Browser History Actions ──────────────────────────────

    /** Switch the browser history period filter */
    fun selectBrowserPeriod(period: UsagePeriod) {
        _browserPeriod.value = period
        // Clear domain selection when period changes
        _selectedDomain.value = null
    }

    /** Open domain detail bottom sheet */
    fun selectDomainForDetail(domain: DomainUsageAggregate) {
        _selectedDomain.value = domain
    }

    /** Close domain detail bottom sheet */
    fun clearSelectedDomain() { _selectedDomain.value = null }

    /**
     * Clear ALL browser visit history from Room AND discard any active/pending
     * in-memory browser session state so nothing is written back after deletion.
     *
     * Does NOT affect app usage, wellbeing scores, goals, or manual entries.
     */
    fun clearAllBrowserHistory() {
        if (_isClearingHistory.value) return
        viewModelScope.launch {
            _isClearingHistory.value = true
            try {
                // Immediately drop active/pending session state on the running service.
                BrowserTrackingService.clearActiveSessionState(resetEventCount = false)
                // Invalidate in-flight session writes and clear Room under the same mutex.
                browserHistoryRepository.clearAllBrowserHistory()
                // Clear again after deletion in case an event slipped in right before epoch bump.
                BrowserTrackingService.clearActiveSessionState(resetEventCount = false)
                _selectedDomain.value = null
                _historyClearStatus.value = HistoryClearStatus.CLEARED
                SafeLogger.d("FootprintViewModel", "Browser history cleared")
            } catch (_: Exception) {
                _historyClearStatus.value = HistoryClearStatus.ERROR
                SafeLogger.e("FootprintViewModel", "Browser history clear failed")
            } finally {
                _isClearingHistory.value = false
            }
        }
    }

    fun consumeHistoryClearStatus() {
        _historyClearStatus.value = null
    }

    // --- Permission analysis ---

    private fun runPermissionAnalysis() {
        viewModelScope.launch {
            _isAnalyzing.value = true
            try {
                val apps = permissionAnalyzer.analyzeInstalledApps()
                _analyzedApps.value = apps

                // Compute summary
                val withSensitive = apps.filter { it.sensitivePermissions.isNotEmpty() }
                val highExposure = apps.filter { it.exposureLevel == ExposureLevel.HIGH }
                val totalPerms = apps.sumOf { app ->
                    app.sensitivePermissions.count { it.isGranted }
                }

                _permissionSummary.value = PermissionSummary(
                    appsAnalyzed = apps.size,
                    appsWithSensitivePerms = withSensitive.size,
                    appsHighExposure = highExposure.size,
                    totalSensitivePermsDetected = totalPerms
                )
            } catch (_: Exception) {
                // Silently handle — analysis is best-effort
            } finally {
                _isAnalyzing.value = false
            }
        }
    }

    // --- Score computation ---

    /**
     * Educational Privacy Exposure Score.
     *
     * Combines:
     * 1. Permission exposure from installed apps
     * 2. App category data from usage tracking
     * 3. Manual footprint entries
     *
     * Scored 0-100, higher = more exposure.
     * Explicitly labeled as educational, not a security assessment.
     */
    private fun computeScore(
        trackedApps: List<AppInfoEntity>,
        entries: List<FootprintEntry>,
        analyzedApps: List<AppPermissionInfo>
    ): FootprintScore {
        val factors = mutableListOf<ScoreFactor>()

        // Factor 1: High-exposure apps (from permission analysis)
        val highApps = analyzedApps.count { it.exposureLevel == ExposureLevel.HIGH }
        val highPoints = (highApps * 4).coerceAtMost(20)
        factors.add(ScoreFactor("High-Exposure Apps", "$highApps apps with 3+ sensitive permissions", highPoints))

        // Factor 2: Moderate-exposure apps
        val modApps = analyzedApps.count { it.exposureLevel == ExposureLevel.MODERATE }
        val modPoints = (modApps * 2).coerceAtMost(15)
        factors.add(ScoreFactor("Moderate-Exposure Apps", "$modApps apps with 1-2 sensitive permissions", modPoints))

        // Factor 3: Total granted sensitive permissions
        val totalGranted = analyzedApps.sumOf { app ->
            app.sensitivePermissions.count { it.isGranted }
        }
        val permPoints = (totalGranted).coerceAtMost(20)
        factors.add(ScoreFactor("Granted Permissions", "$totalGranted sensitive permissions granted", permPoints))

        // Factor 4: Social media apps from usage tracking
        val socialCount = trackedApps.count { it.categoryId == "social_media" }
        val socialPoints = (socialCount * 4).coerceAtMost(15)
        factors.add(ScoreFactor("Social Media Usage", "$socialCount social media apps used", socialPoints))

        // Factor 5: Manual footprint entries
        val entryPoints = (entries.size * 2).coerceAtMost(10)
        factors.add(ScoreFactor("Reported Accounts", "${entries.size} manual entries", entryPoints))

        // Factor 6: High-risk manual entries
        val highRiskEntries = entries.count { it.riskLevel == RiskLevel.HIGH }
        val highRiskPoints = (highRiskEntries * 4).coerceAtMost(12)
        if (highRiskEntries > 0) {
            factors.add(ScoreFactor("High-Risk Accounts", "$highRiskEntries high-risk entries", highRiskPoints))
        }

        // Factor 7: Communication apps
        val commCount = trackedApps.count { it.categoryId == "communication" }
        val commPoints = (commCount * 2).coerceAtMost(8)
        factors.add(ScoreFactor("Communication Apps", "$commCount messaging platforms", commPoints))

        val total = (highPoints + modPoints + permPoints + socialPoints + entryPoints + highRiskPoints + commPoints)
            .coerceAtMost(100)

        val level = when {
            total < 30 -> ScoreLevel.LOW
            total < 60 -> ScoreLevel.MODERATE
            else -> ScoreLevel.HIGH
        }

        val explanation = when (level) {
            ScoreLevel.LOW -> "Your digital footprint is relatively small. Fewer apps have access to sensitive device features."
            ScoreLevel.MODERATE -> "You have a moderate digital presence. Consider reviewing permissions on apps you no longer use."
            ScoreLevel.HIGH -> "You have significant privacy exposure across many apps and services. Review which apps truly need their permissions."
        }

        return FootprintScore(
            score = total,
            level = level,
            explanation = explanation,
            factors = factors.filter { it.points > 0 }
        )
    }

    // --- Browser detection ---

    /**
     * Detect browser apps from today's usage data.
     * Only provides app-level totals — website-level tracking is NOT available
     * without AccessibilityService or browser extension.
     */
    private fun detectBrowserUsage(usage: List<DailyUsageEntity>): List<BrowserUsageSummary> {
        return usage
            .filter { KnownBrowsers.isBrowser(it.packageName) }
            .map { daily ->
                BrowserUsageSummary(
                    browserPackageName = daily.packageName,
                    browserName = KnownBrowsers.getBrowserName(daily.packageName),
                    totalDurationMs = daily.totalDurationMs,
                    openCount = daily.openCount,
                    isInstalled = true,
                    websiteTrackingAvailable = false // Honest: not available without AccessibilityService
                )
            }
            .sortedByDescending { it.totalDurationMs }
    }

    companion object {
        private val dateFormat = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        fun formatDate(millis: Long): String = dateFormat.format(Date(millis))
    }
}
