package com.digitalsafety.app.core.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Daily wellbeing score record.
 *
 * Stores the computed score and a breakdown of contributing factors.
 * Factors are stored as a simple delimited string to avoid complex join tables.
 * Format: "factorName:value|factorName:value|..."
 */
@Entity(tableName = "wellbeing_score")
data class WellbeingScoreEntity(
    @PrimaryKey
    val date: String,  // "yyyy-MM-dd"

    /** Score from 0-100 */
    val score: Int,

    /** Factor breakdown as delimited string */
    val factorsBreakdown: String = "",

    /** Epoch millis when this score was computed */
    val computedAt: Long = System.currentTimeMillis()
)
