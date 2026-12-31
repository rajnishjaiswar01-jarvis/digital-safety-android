package com.digitalsafety.app.insights

import com.digitalsafety.app.core.util.TimeUtils
import kotlin.math.abs

/**
 * Pure Kotlin engine for generating rule-based Daily Insights.
 *
 * No Android dependencies — receives all data as parameters.
 * Returns a prioritized list of up to [MAX_INSIGHTS] insights.
 */
object DailyInsightsEngine {

    private const val MAX_INSIGHTS = 5

    /**
     * Generate prioritized daily insights from real usage data.
     *
     * @param todayUsage      Per-app usage for today (packageName → durationMs, openCount)
     * @param yesterdayUsage   Per-app usage for yesterday (nullable — skip comparison if absent)
     * @param appCategories   Map of packageName → categoryId
     * @param appNames        Map of packageName → human-readable app name
     * @param dailyGoalMs     User's daily screen-time goal in millis (0 = not set)
     * @param wellbeingScore  Today's wellbeing score (null = not computed yet)
     * @param weakestFactor   Name of the weakest wellbeing score factor (null = unknown)
     * @param appLimits       Map of packageName → limitMs for per-app limits
     */
    fun generate(
        todayUsage: List<AppUsageData>,
        yesterdayUsage: List<AppUsageData>?,
        appCategories: Map<String, String>,
        appNames: Map<String, String>,
        dailyGoalMs: Long,
        wellbeingScore: Int?,
        weakestFactor: String?,
        appLimits: Map<String, Long>
    ): List<Insight> {
        val totalTodayMs = todayUsage.sumOf { it.durationMs }
        val totalOpens = todayUsage.sumOf { it.openCount }

        // No data at all → no insights
        if (totalTodayMs <= 0 && totalOpens <= 0) return emptyList()

        val candidates = mutableListOf<Insight>()

        // ── 1. Goal comparison (priority 10) ────────────────
        if (dailyGoalMs > 0 && totalTodayMs > 0) {
            val diff = totalTodayMs - dailyGoalMs
            if (diff > 0) {
                candidates.add(
                    Insight(
                        type = InsightType.GOAL_EXCEEDED,
                        emoji = "🎯",
                        title = "Goal exceeded",
                        description = "Your screen time is ${TimeUtils.formatDuration(diff)} above your daily goal.",
                        priority = 10
                    )
                )
            } else {
                candidates.add(
                    Insight(
                        type = InsightType.GOAL_REMAINING,
                        emoji = "🎯",
                        title = "Goal progress",
                        description = "You have ${TimeUtils.formatDuration(abs(diff))} remaining before reaching your daily goal.",
                        priority = 10
                    )
                )
            }
        }

        // ── 2. Most used app (priority 9) ────────────────────
        val topApp = todayUsage.maxByOrNull { it.durationMs }
        if (topApp != null && topApp.durationMs > 0) {
            val name = appNames[topApp.packageName] ?: topApp.packageName
            candidates.add(
                Insight(
                    type = InsightType.MOST_USED_APP,
                    emoji = "📱",
                    title = "Most used app",
                    description = "$name was your most-used app today — ${TimeUtils.formatDuration(topApp.durationMs)}.",
                    priority = 9
                )
            )
        }

        // ── 3. Yesterday comparison (priority 8) ─────────────
        if (yesterdayUsage != null) {
            val totalYesterdayMs = yesterdayUsage.sumOf { it.durationMs }
            if (totalYesterdayMs > 0 && totalTodayMs > 0) {
                val diff = totalTodayMs - totalYesterdayMs
                if (diff > 0) {
                    candidates.add(
                        Insight(
                            type = InsightType.YESTERDAY_COMPARISON,
                            emoji = "📈",
                            title = "Usage increased",
                            description = "Your screen time is ${TimeUtils.formatDuration(diff)} higher than yesterday.",
                            priority = 8
                        )
                    )
                } else if (diff < 0) {
                    candidates.add(
                        Insight(
                            type = InsightType.YESTERDAY_COMPARISON,
                            emoji = "📉",
                            title = "Usage decreased",
                            description = "Your screen time is ${TimeUtils.formatDuration(abs(diff))} lower than yesterday.",
                            priority = 8
                        )
                    )
                }
            }
        }

        // ── 4. Social media usage (priority 7) ───────────────
        if (totalTodayMs > 0) {
            val socialMs = todayUsage
                .filter { appCategories[it.packageName] == "social_media" }
                .sumOf { it.durationMs }
            if (socialMs > 0) {
                val pct = (socialMs * 100 / totalTodayMs).toInt()
                candidates.add(
                    Insight(
                        type = InsightType.SOCIAL_MEDIA,
                        emoji = "📊",
                        title = "Social media",
                        description = "Social Media accounts for $pct% of today's screen time (${TimeUtils.formatDuration(socialMs)}).",
                        priority = 7
                    )
                )
            }
        }

        // ── 5. Most used category (priority 6) ───────────────
        if (totalTodayMs > 0) {
            val categoryTotals = todayUsage.groupBy { appCategories[it.packageName] ?: "other" }
                .mapValues { (_, apps) -> apps.sumOf { it.durationMs } }
            val topCategory = categoryTotals.maxByOrNull { it.value }
            if (topCategory != null && topCategory.value > 0 && topCategory.key != "social_media") {
                // Skip if it's social_media (already covered above)
                val pct = (topCategory.value * 100 / totalTodayMs).toInt()
                val catName = formatCategoryDisplay(topCategory.key)
                candidates.add(
                    Insight(
                        type = InsightType.MOST_USED_CATEGORY,
                        emoji = "🏷️",
                        title = "Top category",
                        description = "$catName accounts for $pct% of your screen time today.",
                        priority = 6
                    )
                )
            }
        }

        // ── 6. App limit status (priority 5) ─────────────────
        if (appLimits.isNotEmpty()) {
            val usageMap = todayUsage.associateBy { it.packageName }
            // Find the app closest to or over its limit
            val limitStatuses = appLimits.mapNotNull { (pkg, limitMs) ->
                val usedMs = usageMap[pkg]?.durationMs ?: return@mapNotNull null
                val ratio = if (limitMs > 0) usedMs.toFloat() / limitMs else 0f
                Triple(pkg, ratio, usedMs to limitMs)
            }.sortedByDescending { it.second }

            val worst = limitStatuses.firstOrNull()
            if (worst != null && worst.second >= 0.5f) {
                val name = appNames[worst.first] ?: worst.first
                val (usedMs, limitMs) = worst.third
                if (usedMs >= limitMs) {
                    val overBy = usedMs - limitMs
                    candidates.add(
                        Insight(
                            type = InsightType.APP_LIMIT_STATUS,
                            emoji = "⚠️",
                            title = "Limit exceeded",
                            description = "$name has exceeded its daily limit by ${TimeUtils.formatDuration(overBy)}.",
                            priority = 5
                        )
                    )
                } else {
                    val pct = (worst.second * 100).toInt()
                    candidates.add(
                        Insight(
                            type = InsightType.APP_LIMIT_STATUS,
                            emoji = "⏱️",
                            title = "Limit approaching",
                            description = "$name is at $pct% of its daily limit.",
                            priority = 5
                        )
                    )
                }
            }
        }

        // ── 7. App opens (priority 4) ────────────────────────
        if (totalOpens > 0) {
            candidates.add(
                Insight(
                    type = InsightType.APP_OPENS,
                    emoji = "👆",
                    title = "App opens",
                    description = "You opened apps $totalOpens times today.",
                    priority = 4
                )
            )
        }

        // ── 8. Wellbeing score (priority 3) ──────────────────
        if (wellbeingScore != null && wellbeingScore >= 0) {
            val desc = buildString {
                append("Your wellbeing score today is $wellbeingScore/100.")
                if (!weakestFactor.isNullOrBlank()) {
                    append(" $weakestFactor is your weakest area.")
                }
            }
            candidates.add(
                Insight(
                    type = InsightType.WELLBEING_SCORE,
                    emoji = "💚",
                    title = "Wellbeing",
                    description = desc,
                    priority = 3
                )
            )
        }

        // Return top N by priority
        return candidates.sortedByDescending { it.priority }.take(MAX_INSIGHTS)
    }

    private fun formatCategoryDisplay(categoryId: String): String = when (categoryId) {
        "social_media" -> "Social Media"
        "entertainment" -> "Entertainment"
        "education" -> "Education"
        "productivity" -> "Productivity"
        "communication" -> "Communication"
        "gaming" -> "Gaming"
        "browsing" -> "Browsing"
        "utilities" -> "Utilities"
        "other" -> "Other"
        else -> categoryId.replaceFirstChar { it.uppercase() }
    }
}

// ── Data models ─────────────────────────────────────────────

/** Minimal per-app usage data for the insights engine. */
data class AppUsageData(
    val packageName: String,
    val durationMs: Long,
    val openCount: Int
)

enum class InsightType {
    GOAL_EXCEEDED,
    GOAL_REMAINING,
    MOST_USED_APP,
    YESTERDAY_COMPARISON,
    SOCIAL_MEDIA,
    MOST_USED_CATEGORY,
    APP_LIMIT_STATUS,
    APP_OPENS,
    WELLBEING_SCORE
}

data class Insight(
    val type: InsightType,
    val emoji: String,
    val title: String,
    val description: String,
    val priority: Int
)
