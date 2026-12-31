package com.digitalsafety.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.digitalsafety.app.core.database.entities.WellbeingScoreEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WellbeingScoreDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(score: WellbeingScoreEntity)

    @Query("SELECT * FROM wellbeing_score WHERE date = :date")
    suspend fun getScoreForDate(date: String): WellbeingScoreEntity?

    @Query("SELECT * FROM wellbeing_score WHERE date = :date")
    fun getScoreForDateFlow(date: String): Flow<WellbeingScoreEntity?>

    @Query("SELECT * FROM wellbeing_score ORDER BY date DESC LIMIT :limit")
    fun getRecentScores(limit: Int = 30): Flow<List<WellbeingScoreEntity>>
}
