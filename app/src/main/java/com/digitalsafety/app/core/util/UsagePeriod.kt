package com.digitalsafety.app.core.util

/**
 * Reusable date-range period definitions.
 *
 * Each period provides a human-readable label and computes
 * start/end dates as "yyyy-MM-dd" strings for Room queries.
 * Designed to be reused by Usage, Dashboard, and Wellbeing.
 */
enum class UsagePeriod(val label: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    WEEK("Last 7 Days"),
    MONTH("This Month"),
    THREE_MONTHS("3 Months");

    /**
     * Returns (startDate, endDate) as "yyyy-MM-dd" strings.
     */
    fun dateRange(): Pair<String, String> = when (this) {
        TODAY -> TimeUtils.today() to TimeUtils.today()
        YESTERDAY -> TimeUtils.daysAgo(1) to TimeUtils.daysAgo(1)
        WEEK -> TimeUtils.daysAgo(6) to TimeUtils.today()
        MONTH -> TimeUtils.startOfMonth() to TimeUtils.today()
        THREE_MONTHS -> TimeUtils.startOfMonthsAgo(2) to TimeUtils.today()
    }

    /**
     * Whether this period represents a single day (use single-date query)
     * or a range (use aggregated range query).
     */
    val isSingleDay: Boolean
        get() = this == TODAY || this == YESTERDAY
}
