package com.digitalsafety.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.digitalsafety.app.core.database.entities.DailyUsageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyUsageDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(dailyUsages: List<DailyUsageEntity>)

    @Query("SELECT * FROM daily_usage WHERE date = :date ORDER BY totalDurationMs DESC")
    fun getUsageForDate(date: String): Flow<List<DailyUsageEntity>>

    @Query("""
        SELECT * FROM daily_usage 
        WHERE date BETWEEN :startDate AND :endDate 
        ORDER BY date ASC, totalDurationMs DESC
    """)
    fun getUsageForDateRange(startDate: String, endDate: String): Flow<List<DailyUsageEntity>>

    @Query("""
        SELECT SUM(totalDurationMs) FROM daily_usage WHERE date = :date
    """)
    suspend fun getTotalUsageForDate(date: String): Long?

    @Query("""
        SELECT packageName, SUM(totalDurationMs) as totalDurationMs, 
               SUM(openCount) as openCount, 
               MIN(firstUsed) as firstUsed, MAX(lastUsed) as lastUsed,
               :startDate as date
        FROM daily_usage 
        WHERE date BETWEEN :startDate AND :endDate 
        GROUP BY packageName 
        ORDER BY totalDurationMs DESC
    """)
    fun getAggregatedUsageForRange(
        startDate: String,
        endDate: String
    ): Flow<List<DailyUsageEntity>>

    @Query("SELECT * FROM daily_usage WHERE packageName = :packageName ORDER BY date DESC LIMIT :limit")
    fun getUsageHistoryForApp(packageName: String, limit: Int = 30): Flow<List<DailyUsageEntity>>

    @Query("DELETE FROM daily_usage WHERE date = :date")
    suspend fun deleteUsageForDate(date: String)
}
