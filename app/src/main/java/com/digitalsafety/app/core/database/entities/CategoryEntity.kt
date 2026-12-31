package com.digitalsafety.app.core.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Application category.
 *
 * Categories are used to group apps for usage analysis.
 * Pre-seeded with defaults; users can create custom categories later.
 */
@Entity(tableName = "category")
data class CategoryEntity(
    @PrimaryKey
    val id: String,

    /** Display name (e.g., "Social Media") */
    val name: String,

    /** Material icon name for display */
    val iconName: String = "category",

    /** Display order in lists/filters */
    val sortOrder: Int = 0,

    /** Whether this is a user-created category */
    val isCustom: Boolean = false
)
