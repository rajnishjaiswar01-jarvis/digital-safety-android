package com.digitalsafety.app.wellbeing

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.digitalsafety.app.DigitalSafetyApp
import com.digitalsafety.app.core.database.entities.AppInfoEntity
import com.digitalsafety.app.core.database.entities.DailyUsageEntity
import com.digitalsafety.app.core.database.entities.WellbeingGoalEntity
import com.digitalsafety.app.core.util.TimeUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel for Digital Wellbeing Score and Goals/Limits management.
 *
 * Follows the same AndroidViewModel pattern as DashboardViewModel
 * and UsageViewModel — obtains dependencies via AppContainer.
 */
class WellbeingViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as DigitalSafetyApp).container
    private val wellbeingRepository = container.wellbeingRepository
    private val usageRepository = container.usageRepository

    // ── UI State ─────────────────────────────────────────────

    private val _scoreState = MutableStateFlow(WellbeingUiState())
    val scoreState: StateFlow<WellbeingUiState> = _scoreState.asStateFlow()

    /** Daily goal (observed reactively) */
    val dailyGoal: StateFlow<WellbeingGoalEntity?> = wellbeingRepository.getDailyGoalFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Per-app limits */
    val appLimits: StateFlow<List<WellbeingGoalEntity>> = wellbeingRepository.getAllAppLimitsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** All tracked apps (for Settings screen — pick apps to set limits) */
    val allApps: StateFlow<List<AppInfoEntity>> = usageRepository.getAllApps()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Today's usage (for Settings screen — show current usage vs limit) */
    val todayUsage: StateFlow<List<DailyUsageEntity>> = usageRepository.getTodayUsage()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** App limits mapped with current usage for limit status display */
    val appLimitStatuses: StateFlow<List<AppLimitUiState>> = combine(
        appLimits,
        todayUsage,
        allApps
    ) { limits, usage, apps ->
        val appInfoMap = apps.associateBy { it.packageName }
        val usageMap = usage.associateBy { it.packageName }

        limits.map { limit ->
            val usedMs = usageMap[limit.packageName]?.totalDurationMs ?: 0L
            val status = when {
                usedMs >= limit.limitMs -> LimitStatus.EXCEEDED
                usedMs >= limit.limitMs * 0.8 -> LimitStatus.NEAR
                else -> LimitStatus.WITHIN
            }
            AppLimitUiState(
                packageName = limit.packageName,
                appName = appInfoMap[limit.packageName]?.appName ?: limit.packageName,
                limitMs = limit.limitMs,
                usedMs = usedMs,
                status = status
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refresh()
    }

    // ── Actions ──────────────────────────────────────────────

    fun refresh() {
        viewModelScope.launch {
            try {
                // Ensure today's usage data is fresh
                usageRepository.refreshTodayUsage()
            } catch (_: Exception) {
                // Usage data might fail on first run — still compute score
            }

            try {
                val result = wellbeingRepository.computeAndSaveTodayScore()
                val goalMs = dailyGoal.value?.limitMs ?: WellbeingGoalEntity.DEFAULT_DAILY_GOAL_MS
                val todayData = todayUsage.value
                val totalMs = todayData.sumOf { it.totalDurationMs }
                val remainingMs = goalMs - totalMs

                _scoreState.value = WellbeingUiState(
                    score = result.score,
                    label = result.label,
                    factors = result.factors,
                    totalUsageMs = totalMs,
                    dailyGoalMs = goalMs,
                    remainingMs = remainingMs,
                    isLoaded = true
                )
            } catch (_: Exception) {
                _scoreState.value = WellbeingUiState(isLoaded = true, score = -1)
            }
        }
    }

    fun setDailyGoal(hours: Int, minutes: Int) {
        val totalMs = (hours * 60L + minutes) * 60 * 1000
        viewModelScope.launch {
            wellbeingRepository.setDailyGoal(totalMs)
            refresh()
        }
    }

    fun setAppLimit(packageName: String, limitMs: Long) {
        viewModelScope.launch {
            wellbeingRepository.setAppLimit(packageName, limitMs)
        }
    }

    fun removeAppLimit(packageName: String) {
        viewModelScope.launch {
            wellbeingRepository.removeAppLimit(packageName)
        }
    }
}

// ── UI State Data Classes ───────────────────────────────────

data class WellbeingUiState(
    val score: Int = -1,
    val label: String = "",
    val factors: List<ScoreFactor> = emptyList(),
    val totalUsageMs: Long = 0L,
    val dailyGoalMs: Long = WellbeingGoalEntity.DEFAULT_DAILY_GOAL_MS,
    val remainingMs: Long = 0L,
    val isLoaded: Boolean = false
)

data class AppLimitUiState(
    val packageName: String,
    val appName: String,
    val limitMs: Long,
    val usedMs: Long,
    val status: LimitStatus
)
