package com.digitalsafety.app.usage

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.digitalsafety.app.DigitalSafetyApp
import com.digitalsafety.app.core.database.entities.AppInfoEntity
import com.digitalsafety.app.core.database.entities.DailyUsageEntity
import com.digitalsafety.app.core.util.TimeUtils
import com.digitalsafety.app.core.util.UsagePeriod
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Usage mode: either viewing a single date or an aggregated period.
 */
sealed class UsageMode {
    data class Daily(val date: String) : UsageMode()
    data class Period(val period: UsagePeriod) : UsageMode()
}

/**
 * ViewModel for the Usage screen.
 *
 * Supports TWO modes:
 * - Daily: select a specific date (Today, Yesterday, Sep 15, etc.)
 * - Period: aggregate over a range (Weekly, Monthly, 3 Months)
 */
class UsageViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as DigitalSafetyApp).container
    private val usageRepository = container.usageRepository

    /** Current mode — daily date or aggregated period */
    private val _mode = MutableStateFlow<UsageMode>(UsageMode.Daily(TimeUtils.today()))
    val mode: StateFlow<UsageMode> = _mode.asStateFlow()

    /** Loading state */
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /** Available date tabs: Today, Yesterday, and 5 more days back */
    val dateTabs: List<DateTab> = listOf(
        DateTab(TimeUtils.today(), "Today"),
        DateTab(TimeUtils.daysAgo(1), "Yesterday"),
        DateTab(TimeUtils.daysAgo(2), formatShortDate(TimeUtils.daysAgo(2))),
        DateTab(TimeUtils.daysAgo(3), formatShortDate(TimeUtils.daysAgo(3))),
        DateTab(TimeUtils.daysAgo(4), formatShortDate(TimeUtils.daysAgo(4))),
        DateTab(TimeUtils.daysAgo(5), formatShortDate(TimeUtils.daysAgo(5))),
        DateTab(TimeUtils.daysAgo(6), formatShortDate(TimeUtils.daysAgo(6)))
    )

    /** Available period filters (only the multi-day ones) */
    val periodFilters: List<UsagePeriod> = listOf(
        UsagePeriod.WEEK,
        UsagePeriod.MONTH,
        UsagePeriod.THREE_MONTHS
    )

    /**
     * Usage data — reactively switches between daily and period queries
     * based on the current mode.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val usageData: StateFlow<List<DailyUsageEntity>> = _mode
        .flatMapLatest { mode ->
            when (mode) {
                is UsageMode.Daily -> usageRepository.getUsageForDate(mode.date)
                is UsageMode.Period -> usageRepository.getUsageForPeriod(mode.period)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** All tracked app info */
    val allApps: StateFlow<List<AppInfoEntity>> = usageRepository.getAllApps()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refreshCurrent()
    }

    // ── Actions ──────────────────────────────────────────────

    /** Switch to a specific daily date */
    fun selectDate(date: String) {
        _mode.value = UsageMode.Daily(date)
        refreshForDate(date)
    }

    /** Switch to a period aggregation */
    fun selectPeriod(period: UsagePeriod) {
        _mode.value = UsageMode.Period(period)
        refreshCurrent()
    }

    /** Refresh data for the current mode */
    fun refreshCurrent() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                when (val m = _mode.value) {
                    is UsageMode.Daily -> usageRepository.refreshUsageForDate(m.date)
                    is UsageMode.Period -> usageRepository.refreshForPeriod(m.period)
                }
            } catch (_: Exception) {
                // Silently fail — data may simply not exist
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun refreshForDate(date: String) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                usageRepository.refreshUsageForDate(date)
            } catch (_: Exception) { }
            finally { _isLoading.value = false }
        }
    }

    // ── Helpers ──────────────────────────────────────────────

    /** Get the currently selected date (null if in period mode) */
    val selectedDate: String?
        get() = (_mode.value as? UsageMode.Daily)?.date

    /** Get the currently selected period (null if in daily mode) */
    val selectedPeriod: UsagePeriod?
        get() = (_mode.value as? UsageMode.Period)?.period

    /** Human-readable label for the current mode */
    val currentLabel: String
        get() = when (val m = _mode.value) {
            is UsageMode.Daily -> dateTabs.find { it.date == m.date }?.label ?: formatShortDate(m.date)
            is UsageMode.Period -> m.period.label
        }

    private fun formatShortDate(date: String): String {
        return try {
            val parts = date.split("-")
            val month = when (parts[1]) {
                "01" -> "Jan"; "02" -> "Feb"; "03" -> "Mar"; "04" -> "Apr"
                "05" -> "May"; "06" -> "Jun"; "07" -> "Jul"; "08" -> "Aug"
                "09" -> "Sep"; "10" -> "Oct"; "11" -> "Nov"; "12" -> "Dec"
                else -> parts[1]
            }
            "$month ${parts[2].trimStart('0')}"
        } catch (_: Exception) {
            date
        }
    }
}

data class DateTab(val date: String, val label: String)
