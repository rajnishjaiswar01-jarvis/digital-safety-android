package com.digitalsafety.app.core.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Represents a tracked application on the device.
 *
 * Stores metadata about each app we've observed in usage data.
 * The icon is NOT stored here — it's loaded on-demand from PackageManager
 * and cached in memory to keep the database lightweight.
 */
@Entity(tableName = "app_info")
data class AppInfoEntity(
    @PrimaryKey
    val packageName: String,

    /** User-visible app name (e.g., "Instagram") */
    val appName: String,

    /** Category ID from our Category table */
    val categoryId: String = "other",

    /** Epoch millis when we first saw this app in usage data */
    val firstSeen: Long = System.currentTimeMillis(),

    /** Epoch millis when we last saw this app in usage data */
    val lastSeen: Long = System.currentTimeMillis(),

    /** Whether the app is currently installed */
    val isInstalled: Boolean = true
)
