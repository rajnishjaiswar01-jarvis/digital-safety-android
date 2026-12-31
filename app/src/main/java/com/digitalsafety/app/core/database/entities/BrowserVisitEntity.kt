package com.digitalsafety.app.core.database.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Persists a single completed browser visit session.
 *
 * Each row represents one continuous visit to a domain — from the time
 * the domain first appeared in the browser URL bar until the user
 * navigated away, switched tabs, or left the browser.
 *
 * Privacy: Only domain, browser package, and timestamps are stored.
 * No page content, passwords, form data, or personal information.
 */
@Entity(
    tableName = "browser_visit",
    indices = [
        Index("dateKey"),
        Index("domain"),
        Index("startTime")
    ]
)
data class BrowserVisitEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    /** Normalized domain (e.g., "youtube.com") */
    val domain: String,

    /** Original domain before normalization (e.g., "m.youtube.com") */
    val originalDomain: String,

    /** Browser package name (e.g., "com.android.chrome") */
    val browserPackage: String,

    /** Session start time in epoch millis */
    val startTime: Long,

    /** Session end time in epoch millis */
    val endTime: Long,

    /** Session duration in millis */
    val durationMs: Long,

    /** Date key for efficient per-day queries, format "yyyy-MM-dd" */
    val dateKey: String
)
