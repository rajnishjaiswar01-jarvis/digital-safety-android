package com.digitalsafety.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.digitalsafety.app.core.database.entities.BrowserVisitEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BrowserVisitDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVisit(visit: BrowserVisitEntity): Long

    /** All visits for a single date, newest first */
    @Query("SELECT * FROM browser_visit WHERE dateKey = :dateKey ORDER BY startTime DESC")
    fun getVisitsForDate(dateKey: String): Flow<List<BrowserVisitEntity>>

    /** All visits within a time range, newest first */
    @Query("SELECT * FROM browser_visit WHERE startTime >= :startTime AND startTime <= :endTime ORDER BY startTime DESC")
    fun getVisitsBetween(startTime: Long, endTime: Long): Flow<List<BrowserVisitEntity>>

    /** All visits for a date range (by dateKey), newest first */
    @Query("SELECT * FROM browser_visit WHERE dateKey >= :startDate AND dateKey <= :endDate ORDER BY startTime DESC")
    fun getVisitsForDateRange(startDate: String, endDate: String): Flow<List<BrowserVisitEntity>>

    /**
     * Aggregated domain usage for a date range.
     * Returns one row per domain with total duration and visit count.
     */
    @Query("""
        SELECT domain, browserPackage, 
               SUM(durationMs) as totalDuration, 
               COUNT(*) as visitCount,
               MIN(startTime) as firstVisit,
               MAX(endTime) as lastVisit
        FROM browser_visit 
        WHERE dateKey >= :startDate AND dateKey <= :endDate 
        GROUP BY domain 
        ORDER BY totalDuration DESC
    """)
    fun getAggregatedDomainUsage(startDate: String, endDate: String): Flow<List<DomainUsageAggregate>>

    /** Individual visits for a specific domain in a date range */
    @Query("""
        SELECT * FROM browser_visit 
        WHERE domain = :domain AND dateKey >= :startDate AND dateKey <= :endDate
        ORDER BY startTime DESC
    """)
    fun getVisitsForDomain(domain: String, startDate: String, endDate: String): Flow<List<BrowserVisitEntity>>

    /** Delete all visits for a specific date */
    @Query("DELETE FROM browser_visit WHERE dateKey = :dateKey")
    suspend fun deleteVisitsForDate(dateKey: String)

    /** Delete a single visit */
    @Query("DELETE FROM browser_visit WHERE id = :id")
    suspend fun deleteVisit(id: Long)

    /** Delete all browser history */
    @Query("DELETE FROM browser_visit")
    suspend fun clearAllBrowserHistory()

    /** Delete visits older than a specific date */
    @Query("DELETE FROM browser_visit WHERE dateKey < :beforeDate")
    suspend fun deleteOldVisits(beforeDate: String)

    /** Total visit count for existence check */
    @Query("SELECT COUNT(*) FROM browser_visit")
    suspend fun getTotalVisitCount(): Int
}

/**
 * Projection for aggregated domain usage queries.
 * Room maps query results to this data class automatically.
 */
data class DomainUsageAggregate(
    val domain: String,
    val browserPackage: String,
    val totalDuration: Long,
    val visitCount: Int,
    val firstVisit: Long,
    val lastVisit: Long
)
