package com.digitalsafety.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.digitalsafety.app.core.database.entities.UsageSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UsageSessionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<UsageSessionEntity>)

    @Query("SELECT * FROM usage_session WHERE date = :date ORDER BY startTime DESC")
    fun getSessionsForDate(date: String): Flow<List<UsageSessionEntity>>

    @Query("SELECT * FROM usage_session WHERE packageName = :packageName AND date = :date ORDER BY startTime DESC")
    fun getSessionsForAppOnDate(packageName: String, date: String): Flow<List<UsageSessionEntity>>

    @Query("SELECT * FROM usage_session WHERE packageName = :packageName ORDER BY startTime DESC LIMIT :limit")
    fun getRecentSessionsForApp(packageName: String, limit: Int = 50): Flow<List<UsageSessionEntity>>

    @Query("SELECT COUNT(*) FROM usage_session WHERE date = :date")
    suspend fun getSessionCountForDate(date: String): Int

    @Query("DELETE FROM usage_session WHERE date = :date")
    suspend fun deleteSessionsForDate(date: String)

    @Query("SELECT DISTINCT date FROM usage_session ORDER BY date DESC LIMIT :limit")
    suspend fun getTrackedDates(limit: Int = 30): List<String>
}
