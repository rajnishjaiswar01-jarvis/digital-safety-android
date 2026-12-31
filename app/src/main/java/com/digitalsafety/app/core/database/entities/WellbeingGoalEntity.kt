package com.digitalsafety.app.core.database.entities

import androidx.room.Entity

/**
 * Stores user-configured wellbeing goals and per-app limits.
 *
 * Two types of rows:
 *   type = "daily_goal", packageName = "__global__"   → daily screen-time goal
 *   type = "app_limit",  packageName = <actual pkg>   → per-app time limit
 *
 * Using a single table with composite key avoids extra tables and joins.
 */
@Entity(
    tableName = "wellbeing_goal",
    primaryKeys = ["type", "packageName"]
)
data class WellbeingGoalEntity(
    /** "daily_goal" or "app_limit" */
    val type: String,

    /** "__global__" for daily goal, actual package name for app limits */
    val packageName: String,

    /** Time limit in milliseconds */
    val limitMs: Long,

    /** Epoch millis when this goal was created/updated */
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val TYPE_DAILY_GOAL = "daily_goal"
        const val TYPE_APP_LIMIT = "app_limit"
        const val GLOBAL_PACKAGE = "__global__"

        /** Default daily goal: 4 hours in millis */
        const val DEFAULT_DAILY_GOAL_MS = 4L * 60 * 60 * 1000

        fun dailyGoal(limitMs: Long) = WellbeingGoalEntity(
            type = TYPE_DAILY_GOAL,
            packageName = GLOBAL_PACKAGE,
            limitMs = limitMs
        )

        fun appLimit(packageName: String, limitMs: Long) = WellbeingGoalEntity(
            type = TYPE_APP_LIMIT,
            packageName = packageName,
            limitMs = limitMs
        )
    }
}
