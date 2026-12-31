package com.digitalsafety.app.tracking

import android.app.usage.UsageEvents
import com.digitalsafety.app.core.database.entities.DailyUsageEntity
import com.digitalsafety.app.core.database.entities.UsageSessionEntity
import com.digitalsafety.app.core.util.TimeUtils

/**
 * Processes raw usage events into structured sessions and daily aggregates.
 *
 * This is the core state machine that converts ACTIVITY_RESUMED/ACTIVITY_PAUSED
 * event pairs into meaningful usage data.
 *
 * Algorithm:
 * 1. Walk through events chronologically
 * 2. When ACTIVITY_RESUMED: record session start for that package
 * 3. When ACTIVITY_PAUSED: compute duration, close session
 * 4. Handle edge cases: orphaned starts, missing ends, system apps
 *
 * Designed to be testable — takes List<UsageEventData> as input, no Android dependencies.
 */
class UsageEventProcessor {

    companion object {
        /** Minimum session duration to record (filters out sub-second flickers) */
        private const val MIN_SESSION_DURATION_MS = 1_000L  // 1 second

        /** Maximum session duration (prevents unrealistic sessions from orphaned events) */
        private const val MAX_SESSION_DURATION_MS = 12 * 60 * 60 * 1_000L  // 12 hours

        /** Packages to exclude from tracking (our own app, system internals) */
        private val EXCLUDED_PACKAGES = setOf(
            "com.digitalsafety.app",           // Our own app
            "android",                          // Android system
            "com.android.systemui",             // System UI
            "com.android.launcher",             // Launcher
            "com.android.launcher3",            // AOSP Launcher
            "com.google.android.apps.nexuslauncher", // Pixel Launcher
            "com.sec.android.app.launcher",     // Samsung Launcher
            "com.miui.home",                    // Xiaomi Launcher
            "com.huawei.android.launcher",      // Huawei Launcher
        )
    }

    /**
     * Process raw events into usage sessions.
     *
     * @param events Raw events from UsageTracker, sorted chronologically
     * @param date The date these events belong to (for the session's date field)
     * @return List of computed sessions
     */
    fun processEventsToSessions(
        events: List<UsageEventData>,
        date: String
    ): List<UsageSessionEntity> {
        val sessions = mutableListOf<UsageSessionEntity>()

        // Track the start time of the current foreground session per package
        val activeSessionStarts = mutableMapOf<String, Long>()

        for (event in events) {
            if (event.packageName in EXCLUDED_PACKAGES) continue

            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    // App moved to foreground — record start
                    activeSessionStarts[event.packageName] = event.timestamp
                }
                UsageEvents.Event.ACTIVITY_PAUSED -> {
                    // App moved to background — close session
                    val startTime = activeSessionStarts.remove(event.packageName)
                    if (startTime != null) {
                        val duration = event.timestamp - startTime

                        // Validate duration
                        if (duration in MIN_SESSION_DURATION_MS..MAX_SESSION_DURATION_MS) {
                            sessions.add(
                                UsageSessionEntity(
                                    packageName = event.packageName,
                                    startTime = startTime,
                                    endTime = event.timestamp,
                                    durationMs = duration,
                                    date = date
                                )
                            )
                        }
                    }
                    // If startTime is null, it means we missed the RESUMED event
                    // (can happen at day boundaries). We skip it — no fake data.
                }
            }
        }

        // Note: activeSessionStarts may still contain entries for apps that are
        // currently in the foreground (no PAUSED yet). We intentionally don't
        // close these — they'll be properly closed on the next query when the
        // PAUSED event appears.

        return sessions
    }

    /**
     * Aggregate sessions into daily usage summaries.
     *
     * @param sessions Sessions for a single day
     * @param date The date string
     * @return List of per-app daily aggregates
     */
    fun aggregateDailyUsage(
        sessions: List<UsageSessionEntity>,
        date: String
    ): List<DailyUsageEntity> {
        return sessions
            .groupBy { it.packageName }
            .map { (packageName, appSessions) ->
                DailyUsageEntity(
                    packageName = packageName,
                    date = date,
                    totalDurationMs = appSessions.sumOf { it.durationMs },
                    openCount = appSessions.size,
                    firstUsed = appSessions.minOf { it.startTime },
                    lastUsed = appSessions.maxOf { it.endTime }
                )
            }
    }
}
