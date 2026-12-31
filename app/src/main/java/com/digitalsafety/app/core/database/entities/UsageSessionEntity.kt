package com.digitalsafety.app.core.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Represents a single foreground usage session.
 *
 * A session is defined as one continuous period where an app was in the foreground.
 * Computed from ACTIVITY_RESUMED → ACTIVITY_PAUSED event pairs.
 */
@Entity(
    tableName = "usage_session",
    foreignKeys = [
        ForeignKey(
            entity = AppInfoEntity::class,
            parentColumns = ["packageName"],
            childColumns = ["packageName"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("packageName"),
        Index("date"),
        Index("packageName", "date")
    ]
)
data class UsageSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    /** Package name of the app */
    val packageName: String,

    /** Epoch millis when the session started */
    val startTime: Long,

    /** Epoch millis when the session ended */
    val endTime: Long,

    /** Duration in milliseconds (endTime - startTime) */
    val durationMs: Long,

    /** Date string in "yyyy-MM-dd" format for easy daily queries */
    val date: String
)
