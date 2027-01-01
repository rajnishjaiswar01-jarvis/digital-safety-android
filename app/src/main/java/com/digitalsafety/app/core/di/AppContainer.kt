package com.digitalsafety.app.core.di

import android.content.Context
import com.digitalsafety.app.core.database.AppDatabase
import com.digitalsafety.app.browser.tracking.BrowserHistoryRepository
import com.digitalsafety.app.browser.tracking.BrowserTrackingPreferences
import com.digitalsafety.app.tracking.CategoryResolver
import com.digitalsafety.app.tracking.PermissionAnalyzer
import com.digitalsafety.app.tracking.UsageEventProcessor
import com.digitalsafety.app.tracking.UsageTracker
import com.digitalsafety.app.tracking.repository.UsageRepository
import com.digitalsafety.app.wellbeing.WellbeingRepository

/**
 * Simple manual DI container.
 * All dependencies created lazily — no Hilt overhead on 8GB laptop.
 */
class AppContainer(private val context: Context) {

    val database: AppDatabase by lazy { AppDatabase.create(context) }

    val usageTracker: UsageTracker by lazy { UsageTracker(context) }

    val usageEventProcessor: UsageEventProcessor by lazy { UsageEventProcessor() }

    val categoryResolver: CategoryResolver by lazy { CategoryResolver(context) }

    val permissionAnalyzer: PermissionAnalyzer by lazy { PermissionAnalyzer(context) }

    val usageRepository: UsageRepository by lazy {
        UsageRepository(
            context = context,
            usageTracker = usageTracker,
            processor = usageEventProcessor,
            categoryResolver = categoryResolver,
            appInfoDao = database.appInfoDao(),
            sessionDao = database.usageSessionDao(),
            dailyUsageDao = database.dailyUsageDao()
        )
    }

    val wellbeingRepository: WellbeingRepository by lazy {
        WellbeingRepository(
            dailyUsageDao = database.dailyUsageDao(),
            appInfoDao = database.appInfoDao(),
            wellbeingScoreDao = database.wellbeingScoreDao(),
            wellbeingGoalDao = database.wellbeingGoalDao()
        )
    }

    val browserHistoryRepository: BrowserHistoryRepository by lazy {
        BrowserHistoryRepository(
            browserVisitDao = database.browserVisitDao()
        )
    }

    val browserTrackingPreferences: BrowserTrackingPreferences by lazy {
        BrowserTrackingPreferences(context)
    }
}

