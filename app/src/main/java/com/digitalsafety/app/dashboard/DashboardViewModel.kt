package com.digitalsafety.app.dashboard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.digitalsafety.app.DigitalSafetyApp
import com.digitalsafety.app.core.database.entities.AppInfoEntity
import com.digitalsafety.app.core.database.entities.DailyUsageEntity
import com.digitalsafety.app.core.util.TimeUtils
import com.digitalsafety.app.insights.AppUsageData
import com.digitalsafety.app.insights.DailyInsightsEngine
import com.digitalsafety.app.insights.Insight
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel for the Dashboard screen.
 * Manages usage data loading, permission state, refresh logic, and daily insights.
 */
class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as DigitalSafetyApp).container
    private val usageRepository = container.usageRepository
    private val wellbeingRepository = container.wellbeingRepository

    /** Whether usage access permissio
     * n is granted */
    private val _hasPermission = MutableStateFlow(usageRepository.hasPermission())
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    /** Loading state */
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /** Error messages */
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** Today's per-app usage data */
    val todayUsage: StateFlow<List<DailyUsageEntity>> = usageRepository.getTodayUsage()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Yesterday's per-app usage data (for insights comparison) */
    val yesterdayUsage: StateFlow<List<DailyUsageEntity>> = usageRepository.getUsageForDate(TimeUtils.daysAgo(1))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** All tracked app info (for resolving names) */
    val allApps: StateFlow<List<AppInfoEntity>> = usageRepository.getAllApps()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Daily insights — generated reactively */
    private val _insights = MutableStateFlow<List<Insight>>(emptyList())
    val insights: StateFlow<List<Insight>> = _insights.asStateFlow()

    init {
        refreshIfPermitted()
        observeAndGenerateInsights()
    }

    /** Re-check permission (call after returning from Settings) */
    fun recheckPermission() {
        _hasPermission.value = usageRepository.hasPermission()
        if (_hasPermission.value) {
            refreshData()
        }
    }

    /** Refresh usage data from UsageStatsManager */
    fun refreshData() {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                usageRepository.refreshTodayUsage()
                // Also refresh yesterday so the comparison insight works
                usageRepository.refreshUsageForDate(TimeUtils.daysAgo(1))
            } catch (e: Exception) {
                _error.value = "Failed to load usage data: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun refreshIfPermitted() {
        if (_hasPermission.value) {
            refreshData()
        }
    }

    /** Get usage settings intent for permission grant */
    fun getUsageSettingsIntent() = usageRepository.getUsageSettingsIntent()

    // ── Insights generation ─────────────────────────────────

    private fun observeAndGenerateInsights() {
        viewModelScope.launch {
            combine(
                todayUsage,
                yesterdayUsage,
                allApps,
                wellbeingRepository.getDailyGoalFlow(),
                wellbeingRepository.getAllAppLimitsFlow()
            ) { today, yesterday, apps, dailyGoal, appLimits ->
                InsightsInput(today, yesterday, apps, dailyGoal?.limitMs ?: 0L, appLimits)
            }.collect { input ->
                _insights.value = generateInsights(input)
            }
        }
    }

    private fun generateInsights(input: InsightsInput): List<Insight> {
        val appInfoMap = input.apps.associateBy { it.packageName }

        val todayData = input.today.map {
            AppUsageData(it.packageName, it.totalDurationMs, it.openCount)
        }
        val yesterdayData = if (input.yesterday.isNotEmpty()) {
            input.yesterday.map {
                AppUsageData(it.packageName, it.totalDurationMs, it.openCount)
            }
        } else null

        val categories = appInfoMap.mapValues { it.value.categoryId }
        val names = appInfoMap.mapValues { it.value.appName }
        val limits = input.appLimits.associate { it.packageName to it.limitMs }

        // Get wellbeing score from the repository's last computed value
        val scoreEntity = wellbeingRepository.getLastComputedScore()
        val weakestFactor = scoreEntity?.let { findWeakestFactor(it) }

        return DailyInsightsEngine.generate(
            todayUsage = todayData,
            yesterdayUsage = yesterdayData,
            appCategories = categories,
            appNames = names,
            dailyGoalMs = input.dailyGoalMs,
            wellbeingScore = scoreEntity?.score,
            weakestFactor = weakestFactor,
            appLimits = limits
        )
    }

    /**
     * Find the weakest factor from the score's stored factor breakdown.
     * Returns the label of the factor with the lowest points (worst performance).
     */
    private fun findWeakestFactor(score: com.digitalsafety.app.core.database.entities.WellbeingScoreEntity): String? {
        // The score factors are stored in WellbeingUiState, but we don't have that here.
        // Return null — the engine handles null gracefully.
        return null
    }

    private data class InsightsInput(
        val today: List<DailyUsageEntity>,
        val yesterday: List<DailyUsageEntity>,
        val apps: List<AppInfoEntity>,
        val dailyGoalMs: Long,
        val appLimits: List<com.digitalsafety.app.core.database.entities.WellbeingGoalEntity>
    )
}
