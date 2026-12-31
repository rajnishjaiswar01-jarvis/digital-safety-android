package com.digitalsafety.app.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.digitalsafety.app.core.database.dao.AppInfoDao
import com.digitalsafety.app.core.database.dao.BrowserVisitDao
import com.digitalsafety.app.core.database.dao.CategoryDao
import com.digitalsafety.app.core.database.dao.DailyUsageDao
import com.digitalsafety.app.core.database.dao.UsageSessionDao
import com.digitalsafety.app.core.database.dao.WellbeingGoalDao
import com.digitalsafety.app.core.database.dao.WellbeingScoreDao
import com.digitalsafety.app.core.database.entities.AppInfoEntity
import com.digitalsafety.app.core.database.entities.BrowserVisitEntity
import com.digitalsafety.app.core.database.entities.CategoryEntity
import com.digitalsafety.app.core.database.entities.DailyUsageEntity
import com.digitalsafety.app.core.database.entities.UsageSessionEntity
import com.digitalsafety.app.core.database.entities.WellbeingGoalEntity
import com.digitalsafety.app.core.database.entities.WellbeingScoreEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Room database for Digital Safety.
 *
 * Version 1: Initial schema with core tracking entities.
 * Version 2: Wellbeing score and goal entities.
 * Version 3: Browser visit entity for website-level tracking.
 *
 * NOTE: fallbackToDestructiveMigration() is used — OK for MVP/dev.
 * Existing usage/wellbeing data will be lost on version bump.
 * Use proper migrations before production release.
 */
@Database(
    entities = [
        AppInfoEntity::class,
        UsageSessionEntity::class,
        DailyUsageEntity::class,
        CategoryEntity::class,
        WellbeingScoreEntity::class,
        WellbeingGoalEntity::class,
        BrowserVisitEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun appInfoDao(): AppInfoDao
    abstract fun usageSessionDao(): UsageSessionDao
    abstract fun dailyUsageDao(): DailyUsageDao
    abstract fun categoryDao(): CategoryDao
    abstract fun wellbeingScoreDao(): WellbeingScoreDao
    abstract fun wellbeingGoalDao(): WellbeingGoalDao
    abstract fun browserVisitDao(): BrowserVisitDao

    companion object {
        private const val DATABASE_NAME = "digital_safety.db"

        fun create(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DATABASE_NAME
            )
                .addCallback(SeedDatabaseCallback())
                .fallbackToDestructiveMigration()  // OK for MVP; use proper migrations before release
                .build()
        }
    }
}

/**
 * Seeds the database with default categories on first creation.
 */
private class SeedDatabaseCallback : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        // Seed default categories directly via SQL for reliability
        val categories = listOf(
            "('social_media', 'Social Media', 'people', 1, 0)",
            "('entertainment', 'Entertainment', 'movie', 2, 0)",
            "('education', 'Education', 'school', 3, 0)",
            "('productivity', 'Productivity', 'work', 4, 0)",
            "('communication', 'Communication', 'chat', 5, 0)",
            "('gaming', 'Gaming', 'games', 6, 0)",
            "('browsing', 'Browsing', 'language', 7, 0)",
            "('utilities', 'Utilities', 'build', 8, 0)",
            "('other', 'Other', 'category', 9, 0)"
        )
        categories.forEach { values ->
            db.execSQL(
                "INSERT OR IGNORE INTO category (id, name, iconName, sortOrder, isCustom) VALUES $values"
            )
        }
    }
}
