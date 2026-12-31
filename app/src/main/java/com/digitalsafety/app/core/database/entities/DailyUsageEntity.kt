package com.digitalsafety.app.core.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * Pre-computed daily aggregate for an app.
 *
 * Avoids re-processing thousands of UsageEvents/sessions
 * for dashboard and analytics views.
 * Updated each time the app is opened for today's data.
 */
@Entity(
    tableName = "daily_usage",
    primaryKeys = ["packageName", "date"],
    foreignKeys = [
        ForeignKey(
            entity = AppInfoEntity::class,
            parentColumns = ["packageName"],
            childColumns = ["packageName"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("date"),
        Index("packageName")
    ]
)
data class DailyUsageEntity(
    /** Package name of the app */
    val packageName: String,

    /** Date string in "yyyy-MM-dd" format */
    val date: String,

    /** Total foreground time in milliseconds for this day */
    val totalDurationMs: Long = 0,

    /** Number of times the app was opened (sessions started) */
    val openCount: Int = 0,

    /** Epoch millis — earliest session start on this day */
    val firstUsed: Long = 0,

    /** Epoch millis — latest session end on this day */
    val lastUsed: Long = 0
)
