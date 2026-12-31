package com.digitalsafety.app.wellbeing

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Pure computation engine for the Digital Wellbeing Score.
 *
 * No Android dependencies — fully testable with plain JUnit.
 *
 * Score: 0–100, composed of 4 equally-weighted factors (25 pts each):
 *   1. Screen Time vs Goal  — how close usage is to the daily goal
 *   2. Social Media Ratio   — % of total time on social media apps
 *   3. App Opens Frequency  — total number of app opens today
 *   4. Usage Concentration  — Shannon entropy of app time distribution
 *
 * All factors are linearly interpolated between defined thresholds
 * and clamped to [0, 25]. The total score is clamped to [0, 100].
 */
object WellbeingScoreEngine {

    private const val MAX_FACTOR_SCORE = 25f
    private const val DEFAULT_GOAL_MS = 4L * 60 * 60 * 1000 // 4 hours

    /**
     * Compute the wellbeing score from raw usage data.
     *
     * @param totalUsageMs       Total screen time today in millis.
     * @param dailyGoalMs        User-configured daily goal in millis (0 → use default).
     * @param socialMediaMs      Time on social-media-category apps in millis.
     * @param totalAppOpens      Total app opens (sum of all apps' open counts).
     * @param appUsageShares     List of per-app usage durations in millis (for entropy).
     */
    fun computeScore(
        totalUsageMs: Long,
        dailyGoalMs: Long,
        socialMediaMs: Long,
        totalAppOpens: Int,
        appUsageShares: List<Long>
    ): WellbeingScoreResult {
        val effectiveGoal = if (dailyGoalMs > 0) dailyGoalMs else DEFAULT_GOAL_MS

        val f1 = computeScreenTimeFactor(totalUsageMs, effectiveGoal)
        val f2 = computeSocialMediaFactor(socialMediaMs, totalUsageMs)
        val f3 = computeAppOpensFactor(totalAppOpens)
        val f4 = computeConcentrationFactor(appUsageShares)

        val factors = listOf(f1, f2, f3, f4)
        val totalScore = factors.sumOf { it.contribution.toDouble() }.toFloat()
            .coerceIn(0f, 100f).toInt()

        return WellbeingScoreResult(
            score = totalScore,
            label = scoreLabel(totalScore),
            factors = factors
        )
    }

    // ──────────────────────────────────────────────────────────
    // Factor 1: Screen Time vs Goal
    // 25 pts when usage ≤ 50% of goal; 0 pts when ≥ 150% of goal
    // ──────────────────────────────────────────────────────────
    private fun computeScreenTimeFactor(usageMs: Long, goalMs: Long): ScoreFactor {
        val ratio = if (goalMs > 0) usageMs.toFloat() / goalMs else 1f
        // score = 25 × (1 − (ratio − 0.5))  clamped to [0, 25]
        //       = 25 at ratio=0.5, 0 at ratio=1.5
        val score = (MAX_FACTOR_SCORE * (1f - (ratio - 0.5f))).coerceIn(0f, MAX_FACTOR_SCORE)

        val pct = (ratio * 100).toInt()
        val explanation = when {
            ratio <= 0.5f -> "Great! You've used only $pct% of your daily goal."
            ratio <= 1.0f -> "You've used $pct% of your daily goal."
            ratio <= 1.5f -> "You've exceeded your goal — at $pct%."
            else -> "Significantly over your daily goal ($pct%)."
        }

        return ScoreFactor(
            name = "Screen Time vs Goal",
            rawValue = ratio,
            contribution = score.toInt(),
            maxContribution = 25,
            explanation = explanation
        )
    }

    // ──────────────────────────────────────────────────────────
    // Factor 2: Social Media Ratio
    // 25 pts when ≤ 10% of total; 0 pts when ≥ 50%
    // ──────────────────────────────────────────────────────────
    private fun computeSocialMediaFactor(socialMs: Long, totalMs: Long): ScoreFactor {
        val ratio = if (totalMs > 0) socialMs.toFloat() / totalMs else 0f
        // Linear: 25 at 0.10, 0 at 0.50
        val score = (MAX_FACTOR_SCORE * (1f - (ratio - 0.1f) / 0.4f)).coerceIn(0f, MAX_FACTOR_SCORE)

        val pct = (ratio * 100).toInt()
        val explanation = when {
            ratio <= 0.1f -> "Low social media usage — only $pct% of screen time."
            ratio <= 0.3f -> "Moderate social media — $pct% of screen time."
            ratio <= 0.5f -> "High social media usage at $pct%."
            else -> "Very high social media usage ($pct% of screen time)."
        }

        return ScoreFactor(
            name = "Social Media Usage",
            rawValue = ratio,
            contribution = score.toInt(),
            maxContribution = 25,
            explanation = explanation
        )
    }

    // ──────────────────────────────────────────────────────────
    // Factor 3: App Opens Frequency
    // 25 pts when ≤ 50 opens; 0 pts when ≥ 200 opens
    // ──────────────────────────────────────────────────────────
    private fun computeAppOpensFactor(totalOpens: Int): ScoreFactor {
        // Linear: 25 at 50, 0 at 200
        val score = (MAX_FACTOR_SCORE * (1f - (totalOpens - 50f) / 150f))
            .coerceIn(0f, MAX_FACTOR_SCORE)

        val explanation = when {
            totalOpens <= 50 -> "Low — only $totalOpens app opens today."
            totalOpens <= 100 -> "Moderate — $totalOpens app opens today."
            totalOpens <= 200 -> "Frequent — $totalOpens app opens today."
            else -> "Very frequent phone checks ($totalOpens opens)."
        }

        return ScoreFactor(
            name = "App Opens Frequency",
            rawValue = totalOpens.toFloat(),
            contribution = score.toInt(),
            maxContribution = 25,
            explanation = explanation
        )
    }

    // ──────────────────────────────────────────────────────────
    // Factor 4: Usage Concentration (Shannon Entropy)
    // 25 pts when normalized entropy ≥ 0.7 (diverse);
    //  0 pts when ≤ 0.2 (all in one app)
    // ──────────────────────────────────────────────────────────
    private fun computeConcentrationFactor(appUsageMs: List<Long>): ScoreFactor {
        val entropy = normalizedEntropy(appUsageMs)
        // Linear: 25 at 0.7, 0 at 0.2
        val score = (MAX_FACTOR_SCORE * ((entropy - 0.2f) / 0.5f))
            .coerceIn(0f, MAX_FACTOR_SCORE)

        val explanation = when {
            entropy >= 0.7f -> "Diverse usage across many apps."
            entropy >= 0.4f -> "Moderately concentrated usage."
            entropy >= 0.2f -> "Usage is concentrated in a few apps."
            else -> "Almost all time spent in one app."
        }

        return ScoreFactor(
            name = "Usage Diversity",
            rawValue = entropy,
            contribution = score.toInt(),
            maxContribution = 25,
            explanation = explanation
        )
    }

    /**
     * Normalized Shannon entropy over the distribution of app usage times.
     * Returns 0.0 for a single app or empty list, 1.0 for perfectly uniform usage.
     */
    private fun normalizedEntropy(values: List<Long>): Float {
        val nonZero = values.filter { it > 0 }
        if (nonZero.size <= 1) return 0f

        val total = nonZero.sum().toDouble()
        if (total <= 0) return 0f

        val maxEntropy = ln(nonZero.size.toDouble())
        if (maxEntropy <= 0) return 0f

        var entropy = 0.0
        for (v in nonZero) {
            val p = v.toDouble() / total
            if (p > 0) {
                entropy -= p * ln(p)
            }
        }

        return (entropy / maxEntropy).toFloat().coerceIn(0f, 1f)
    }

    private fun scoreLabel(score: Int): String = when {
        score >= 80 -> "Good"
        score >= 60 -> "Moderate"
        score >= 40 -> "Needs Attention"
        else -> "High Usage"
    }
}

/**
 * Result of the wellbeing score computation.
 */
data class WellbeingScoreResult(
    val score: Int,
    val label: String,
    val factors: List<ScoreFactor>
)

/**
 * Individual score factor with its contribution and explanation.
 */
data class ScoreFactor(
    val name: String,
    val rawValue: Float,
    val contribution: Int,
    val maxContribution: Int,
    val explanation: String
)
