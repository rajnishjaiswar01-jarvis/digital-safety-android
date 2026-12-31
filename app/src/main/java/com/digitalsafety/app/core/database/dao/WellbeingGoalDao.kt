package com.digitalsafety.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.digitalsafety.app.core.database.entities.WellbeingGoalEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WellbeingGoalDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(goal: WellbeingGoalEntity)

    @Query("SELECT * FROM wellbeing_goal WHERE type = 'daily_goal' AND packageName = '__global__' LIMIT 1")
    fun getDailyGoal(): Flow<WellbeingGoalEntity?>

    @Query("SELECT * FROM wellbeing_goal WHERE type = 'daily_goal' AND packageName = '__global__' LIMIT 1")
    suspend fun getDailyGoalOnce(): WellbeingGoalEntity?

    @Query("SELECT * FROM wellbeing_goal WHERE type = 'app_limit' ORDER BY packageName ASC")
    fun getAllAppLimits(): Flow<List<WellbeingGoalEntity>>

    @Query("SELECT * FROM wellbeing_goal WHERE type = 'app_limit' AND packageName = :packageName LIMIT 1")
    suspend fun getAppLimit(packageName: String): WellbeingGoalEntity?

    @Query("DELETE FROM wellbeing_goal WHERE type = :type AND packageName = :packageName")
    suspend fun delete(type: String, packageName: String)
}
