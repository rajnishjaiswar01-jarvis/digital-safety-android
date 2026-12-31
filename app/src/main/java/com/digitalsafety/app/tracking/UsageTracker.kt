package com.digitalsafety.app.tracking

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings

/**
 * Wrapper around Android's UsageStatsManager.
 *
 * Handles:
 * - Permission checking (AppOpsManager)
 * - Querying raw UsageEvents for a time range
 * - Providing the intent to open usage access settings
 *
 * This class does NOT process events — that's UsageEventProcessor's job.
 */
class UsageTracker(private val context: Context) {

    private val usageStatsManager: UsageStatsManager by lazy {
        context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    }

    /**
     * Check if the app has been granted usage stats access.
     *
     * This is a "special" permission that cannot be requested via a runtime dialog.
     * The user must manually toggle it in Settings.
     */
    fun hasUsagePermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Get the intent to open the usage access settings page.
     * The user must manually enable our app there.
     */
    fun getUsageSettingsIntent(): Intent {
        return Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
    }

    /**
     * Query raw usage events for a time range.
     *
     * Returns a list of event objects for processing.
     * This is the primary data source — more reliable than queryUsageStats()
     * for computing accurate per-app session durations.
     *
     * @param startTime Epoch millis (inclusive)
     * @param endTime Epoch millis (inclusive)
     * @return List of simplified event data, or empty if no permission
     */
    fun queryEvents(startTime: Long, endTime: Long): List<UsageEventData> {
        if (!hasUsagePermission()) return emptyList()

        val events = mutableListOf<UsageEventData>()
        try {
            val usageEvents = usageStatsManager.queryEvents(startTime, endTime)
            val event = UsageEvents.Event()

            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(event)

                // We only care about foreground/background transitions
                when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED,
                    UsageEvents.Event.ACTIVITY_PAUSED -> {
                        events.add(
                            UsageEventData(
                                packageName = event.packageName,
                                timestamp = event.timeStamp,
                                eventType = event.eventType
                            )
                        )
                    }
                    // Future: could track DEVICE_SHUTDOWN, DEVICE_STARTUP for edge cases
                }
            }
        } catch (e: SecurityException) {
            // Permission was revoked — return empty
            return emptyList()
        }

        return events
    }
}

/**
 * Simplified representation of a usage event.
 * Decoupled from Android's UsageEvents.Event to make processing testable.
 */
data class UsageEventData(
    val packageName: String,
    val timestamp: Long,
    val eventType: Int
)
