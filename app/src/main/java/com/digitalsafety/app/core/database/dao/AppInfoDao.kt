package com.digitalsafety.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.digitalsafety.app.core.database.entities.AppInfoEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AppInfoDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(appInfo: AppInfoEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(apps: List<AppInfoEntity>)

    @Update
    suspend fun update(appInfo: AppInfoEntity)

    @Query("SELECT * FROM app_info WHERE packageName = :packageName")
    suspend fun getByPackageName(packageName: String): AppInfoEntity?

    @Query("SELECT * FROM app_info WHERE isInstalled = 1 ORDER BY appName ASC")
    fun getAllInstalled(): Flow<List<AppInfoEntity>>

    @Query("SELECT * FROM app_info ORDER BY lastSeen DESC")
    fun getAll(): Flow<List<AppInfoEntity>>

    @Query("UPDATE app_info SET lastSeen = :timestamp WHERE packageName = :packageName")
    suspend fun updateLastSeen(packageName: String, timestamp: Long)

    @Query("UPDATE app_info SET categoryId = :categoryId WHERE packageName = :packageName")
    suspend fun updateCategory(packageName: String, categoryId: String)

    @Query("UPDATE app_info SET isInstalled = :installed WHERE packageName = :packageName")
    suspend fun updateInstallStatus(packageName: String, installed: Boolean)
}
