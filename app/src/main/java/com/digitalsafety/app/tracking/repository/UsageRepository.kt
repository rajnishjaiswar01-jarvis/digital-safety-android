package com.digitalsafety.app.tracking.repository

import android.content.Context
import com.digitalsafety.app.core.database.dao.AppInfoDao
import com.digitalsafety.app.core.database.dao.DailyUsageDao
import com.digitalsafety.app.core.database.dao.UsageSessionDao
import com.digitalsafety.app.core.database.entities.AppInfoEntity
import com.digitalsafety.app.core.database.entities.DailyUsageEntity
import com.digitalsafety.app.core.database.entities.UsageSessionEntity
import com.digitalsafety.app.core.util.TimeUtils
import com.digitalsafety.app.tracking.CategoryResolver
import com.digitalsafety.app.tracking.UsageEventProcessor
import com.digitalsafety.app.tracking.UsageTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Orchestrates usage data fetching, processing, and storage.
 * Single source of truth for all usage data in the app.
 */
class UsageRepository(
    private val context: Context,
    private val usageTracker: UsageTracker,
    private val processor: UsageEventProcessor,
    private val categoryResolver: CategoryResolver,
    private val appInfoDao: AppInfoDao,
    private val sessionDao: UsageSessionDao,
    private val dailyUsageDao: DailyUsageDao
) {
    /**
     * Fetch today's usage from UsageStatsManager, process into sessions,
     * and persist to Room. This is the main "refresh" operation.
     */
    suspend fun refreshTodayUsage() = withContext(Dispatchers.IO) {
        val today = TimeUtils.today()
        val startOfDay = TimeUtils.startOfDay(today)
        val now = System.currentTimeMillis()

        // 1. Query raw events from Android
        val rawEvents = usageTracker.queryEvents(startOfDay, now)
        if (rawEvents.isEmpty()) return@withContext

        // 2. Process into sessions
        val sessions = processor.processEventsToSessions(rawEvents, today)
        if (sessions.isEmpty()) return@withContext

        // 3. Ensure AppInfo exists for each package
        val uniquePackages = sessions.map { it.packageName }.distinct()
        for (pkg in uniquePackages) {
            val existing = appInfoDao.getByPackageName(pkg)
            if (existing == null) {
                appInfoDao.insert(
                    AppInfoEntity(
                        packageName = pkg,
                        appName = categoryResolver.getAppName(pkg),
                        categoryId = categoryResolver.resolveCategory(pkg),
                        firstSeen = sessions.filter { it.packageName == pkg }.minOf { it.startTime },
                        lastSeen = sessions.filter { it.packageName == pkg }.maxOf { it.endTime }
                    )
                )
            } else {
                appInfoDao.updateLastSeen(pkg, sessions.filter { it.packageName == pkg }.maxOf { it.endTime })
            }
        }

        // 4. Replace today's sessions (delete old + insert fresh)
        sessionDao.deleteSessionsForDate(today)
        sessionDao.insertAll(sessions)

        // 5. Compute and store daily aggregates
        val dailyUsages = processor.aggregateDailyUsage(sessions, today)
        dailyUsageDao.deleteUsageForDate(today)
        dailyUsageDao.insertAll(dailyUsages)
    }

    /**
     * Refresh usage for a specific date (for viewing history).
     * Queries UsageStatsManager for that day and persists results.
     */
    suspend fun refreshUsageForDate(date: String) = withContext(Dispatchers.IO) {
        val startOfDay = TimeUtils.startOfDay(date)
        val endOfDay = if (date == TimeUtils.today()) {
            System.currentTimeMillis()
        } else {
            TimeUtils.endOfDay(date)
        }

        val rawEvents = usageTracker.queryEvents(startOfDay, endOfDay)
        if (rawEvents.isEmpty()) return@withContext

        val sessions = processor.processEventsToSessions(rawEvents, date)
        if (sessions.isEmpty()) return@withContext

        // Ensure AppInfo exists
        val uniquePackages = sessions.map { it.packageName }.distinct()
        for (pkg in uniquePackages) {
            val existing = appInfoDao.getByPackageName(pkg)
            if (existing == null) {
                appInfoDao.insert(
                    AppInfoEntity(
                        packageName = pkg,
                        appName = categoryResolver.getAppName(pkg),
                        categoryId = categoryResolver.resolveCategory(pkg),
                        firstSeen = sessions.filter { it.packageName == pkg }.minOf { it.startTime },
                        lastSeen = sessions.filter { it.packageName == pkg }.maxOf { it.endTime }
                    )
                )
            }
        }

        sessionDao.deleteSessionsForDate(date)
        sessionDao.insertAll(sessions)

        val dailyUsages = processor.aggregateDailyUsage(sessions, date)
        dailyUsageDao.deleteUsageForDate(date)
        dailyUsageDao.insertAll(dailyUsages)
    }

    /** Observe today's per-app usage, sorted by duration descending */
    fun getTodayUsage(): Flow<List<DailyUsageEntity>> {
        return dailyUsageDao.getUsageForDate(TimeUtils.today())
    }

    /** Observe usage for a specific date */
    fun getUsageForDate(date: String): Flow<List<DailyUsageEntity>> {
        return dailyUsageDao.getUsageForDate(date)
    }

    /** Observe all tracked apps */
    fun getAllApps(): Flow<List<AppInfoEntity>> {
        return appInfoDao.getAll()
    }

    /** Get app info by package name */
    suspend fun getAppInfo(packageName: String): AppInfoEntity? {
        return appInfoDao.getByPackageName(packageName)
    }

    /** Check if usage permission is granted */
    fun hasPermission(): Boolean = usageTracker.hasUsagePermission()

    /** Get the intent to open usage settings */
    fun getUsageSettingsIntent() = usageTracker.getUsageSettingsIntent()

    // ── Date range queries ──────────────────────────────────

    /**
     * Observe aggregated usage for a given period.
     * Single-day periods use per-date query; multi-day use aggregated range.
     */
    fun getUsageForPeriod(period: com.digitalsafety.app.core.util.UsagePeriod): Flow<List<DailyUsageEntity>> {
        val (start, end) = period.dateRange()
        return if (period.isSingleDay) {
            dailyUsageDao.getUsageForDate(start)
        } else {
            dailyUsageDao.getAggregatedUsageForRange(start, end)
        }
    }

    /**
     * Refresh usage data for a date range by fetching each day from UsageStatsManager.
     * Only refreshes today (data changes) — past days are assumed already persisted.
     */
    suspend fun refreshForPeriod(period: com.digitalsafety.app.core.util.UsagePeriod) = withContext(Dispatchers.IO) {
        when (period) {
            com.digitalsafety.app.core.util.UsagePeriod.TODAY -> refreshTodayUsage()
            com.digitalsafety.app.core.util.UsagePeriod.YESTERDAY -> refreshUsageForDate(TimeUtils.daysAgo(1))
            else -> {
                // For multi-day ranges, only refresh today; past data already persisted
                refreshTodayUsage()
            }
        }
    }
}
