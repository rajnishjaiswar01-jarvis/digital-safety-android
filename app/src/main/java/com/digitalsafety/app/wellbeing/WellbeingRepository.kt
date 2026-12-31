package com.digitalsafety.app.wellbeing

import com.digitalsafety.app.core.database.dao.AppInfoDao
import com.digitalsafety.app.core.database.dao.DailyUsageDao
import com.digitalsafety.app.core.database.dao.WellbeingGoalDao
import com.digitalsafety.app.core.database.dao.WellbeingScoreDao
import com.digitalsafety.app.core.database.entities.WellbeingGoalEntity
import com.digitalsafety.app.core.database.entities.WellbeingScoreEntity
import com.digitalsafety.app.core.util.TimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Orchestrates wellbeing score computation, goal persistence, and limit status.
 *
 * Reuses existing DAOs (DailyUsageDao, AppInfoDao) for usage data —
 * does NOT duplicate any tracking logic.
 */
class WellbeingRepository(
    private val dailyUsageDao: DailyUsageDao,
    private val appInfoDao: AppInfoDao,
    private val wellbeingScoreDao: WellbeingScoreDao,
    private val wellbeingGoalDao: WellbeingGoalDao
) {

    // ── Score ────────────────────────────────────────────────

    /**
     * Compute today's wellbeing score from current usage data,
     * persist the result, and return it.
     */
    suspend fun computeAndSaveTodayScore(): WellbeingScoreResult = withContext(Dispatchers.IO) {
        val today = TimeUtils.today()
        val todayUsage = dailyUsageDao.getUsageForDate(today).first()
        val allApps = appInfoDao.getAll().first()
        val appInfoMap = allApps.associateBy { it.packageName }

        val totalUsageMs = todayUsage.sumOf { it.totalDurationMs }
        val totalOpens = todayUsage.sumOf { it.openCount }

        // Social media time: match on categoryId
        val socialMediaMs = todayUsage
            .filter { usage -> appInfoMap[usage.packageName]?.categoryId == "social_media" }
            .sumOf { it.totalDurationMs }

        // Per-app durations for entropy calculation
        val appDurations = todayUsage.map { it.totalDurationMs }

        // Get daily goal
        val goalEntity = wellbeingGoalDao.getDailyGoalOnce()
        val goalMs = goalEntity?.limitMs ?: WellbeingGoalEntity.DEFAULT_DAILY_GOAL_MS

        val result = WellbeingScoreEngine.computeScore(
            totalUsageMs = totalUsageMs,
            dailyGoalMs = goalMs,
            socialMediaMs = socialMediaMs,
            totalAppOpens = totalOpens,
            appUsageShares = appDurations
        )

        // Persist score
        val factorsString = result.factors.joinToString("|") { f ->
            "${f.name}:${f.contribution}"
        }
        wellbeingScoreDao.insert(
            WellbeingScoreEntity(
                date = today,
                score = result.score,
                factorsBreakdown = factorsString
            )
        )

        result
    }

    // ── Daily Goal ───────────────────────────────────────────

    fun getDailyGoalFlow(): Flow<WellbeingGoalEntity?> =
        wellbeingGoalDao.getDailyGoal()

    suspend fun setDailyGoal(limitMs: Long) = withContext(Dispatchers.IO) {
        wellbeingGoalDao.upsert(WellbeingGoalEntity.dailyGoal(limitMs))
    }

    // ── Per-App Limits ───────────────────────────────────────

    fun getAllAppLimitsFlow(): Flow<List<WellbeingGoalEntity>> =
        wellbeingGoalDao.getAllAppLimits()

    suspend fun setAppLimit(packageName: String, limitMs: Long) = withContext(Dispatchers.IO) {
        wellbeingGoalDao.upsert(WellbeingGoalEntity.appLimit(packageName, limitMs))
    }

    suspend fun removeAppLimit(packageName: String) = withContext(Dispatchers.IO) {
        wellbeingGoalDao.delete(
            type = WellbeingGoalEntity.TYPE_APP_LIMIT,
            packageName = packageName
        )
    }

    // ── Limit Status ─────────────────────────────────────────

    /**
     * Determine the limit status for a specific app today.
     */
    suspend fun getAppLimitStatus(packageName: String): LimitStatus = withContext(Dispatchers.IO) {
        val limit = wellbeingGoalDao.getAppLimit(packageName) ?: return@withContext LimitStatus.NO_LIMIT
        val today = TimeUtils.today()
        val todayUsage = dailyUsageDao.getUsageForDate(today).first()
        val appUsage = todayUsage.find { it.packageName == packageName }
        val usedMs = appUsage?.totalDurationMs ?: 0L

        when {
            usedMs >= limit.limitMs -> LimitStatus.EXCEEDED
            usedMs >= limit.limitMs * 0.8 -> LimitStatus.NEAR
            else -> LimitStatus.WITHIN
        }
    }

    // ── Score Access ─────────────────────────────────────────

    /**
     * Get today's last computed wellbeing score from Room (blocking).
     * Returns null if no score has been computed today.
     */
    fun getLastComputedScore(): WellbeingScoreEntity? {
        return kotlinx.coroutines.runBlocking {
            wellbeingScoreDao.getScoreForDate(TimeUtils.today())
        }
    }
}

enum class LimitStatus(val label: String) {
    WITHIN("Within Limit"),
    NEAR("Near Limit"),
    EXCEEDED("Exceeded"),
    NO_LIMIT("No Limit")
}
