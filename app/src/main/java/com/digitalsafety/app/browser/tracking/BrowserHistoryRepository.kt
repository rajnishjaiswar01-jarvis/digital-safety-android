package com.digitalsafety.app.browser.tracking

import com.digitalsafety.app.core.database.dao.BrowserVisitDao
import com.digitalsafety.app.core.database.dao.DomainUsageAggregate
import com.digitalsafety.app.core.database.entities.BrowserVisitEntity
import com.digitalsafety.app.core.util.UsagePeriod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

/**
 * Repository for browser visit history.
 *
 * Handles persistence, consistent domain normalisation, and race-safe deletion.
 * All data is stored locally in Room — no cloud/server.
 */
class BrowserHistoryRepository(
    private val browserVisitDao: BrowserVisitDao
) {
    /**
     * Guards writes against concurrent `clearAllBrowserHistory()` calls.
     */
    private val persistenceMutex = Mutex()

    /**
     * Monotonically incremented whenever history is cleared or tracking is
     * paused/reset. Any in-flight session write captured under an older
     * generation is silently discarded so cleared/paused data cannot reappear.
     */
    private val historyGeneration = AtomicLong(0L)

    fun currentGeneration(): Long = historyGeneration.get()

    fun invalidatePendingSessions(): Long = historyGeneration.incrementAndGet()

    /**
     * Save a completed browser session to Room if [expectedGeneration] still
     * matches the current generation AND [isTrackingStillEnabled] returns true
     * inside the persistence lock.
     *
     * @return true if the session was persisted, false if discarded as stale or paused.
     */
    suspend fun saveSession(
        session: CompletedSession,
        expectedGeneration: Long = historyGeneration.get(),
        isTrackingStillEnabled: () -> Boolean = { true }
    ): Boolean = withContext(Dispatchers.IO) {
        persistenceMutex.withLock {
            if (expectedGeneration != historyGeneration.get() || !isTrackingStillEnabled()) {
                return@withLock false
            }
            val normalizedDomain = normalizeDomain(session.domain) ?: return@withLock false
            val sanitizedOriginal = BrowserUrlExtractor.sanitizeDomain(session.domain)
                ?: normalizedDomain
            browserVisitDao.insertVisit(
                BrowserVisitEntity(
                    domain = normalizedDomain,
                    originalDomain = sanitizedOriginal,
                    browserPackage = session.browserPackage,
                    startTime = session.startTimeMs,
                    endTime = session.endTimeMs,
                    durationMs = session.durationMs,
                    dateKey = session.date
                )
            )
            true
        }
    }

    // ── Queries ──────────────────────────────────────────────

    /** Aggregated domain usage for a given period. */
    fun getAggregatedUsage(period: UsagePeriod): Flow<List<DomainUsageAggregate>> {
        val (start, end) = period.dateRange()
        return browserVisitDao.getAggregatedDomainUsage(start, end)
    }

    /** All raw visits for a specific date (for total counts). */
    fun getVisitsForPeriod(period: UsagePeriod): Flow<List<BrowserVisitEntity>> {
        val (start, end) = period.dateRange()
        return browserVisitDao.getVisitsForDateRange(start, end)
    }

    /** Individual visits for a specific domain in a period. */
    fun getVisitsForDomain(domain: String, period: UsagePeriod): Flow<List<BrowserVisitEntity>> {
        val (start, end) = period.dateRange()
        return browserVisitDao.getVisitsForDomain(domain, start, end)
    }

    // ── Deletion ─────────────────────────────────────────────

    suspend fun deleteVisit(id: Long) = withContext(Dispatchers.IO) {
        browserVisitDao.deleteVisit(id)
    }

    suspend fun deleteVisitsForDate(dateKey: String) = withContext(Dispatchers.IO) {
        browserVisitDao.deleteVisitsForDate(dateKey)
    }

    suspend fun clearAllBrowserHistory() = withContext(Dispatchers.IO) {
        invalidatePendingSessions()
        persistenceMutex.withLock {
            browserVisitDao.clearAllBrowserHistory()
        }
    }

    // ── Domain normalization ─────────────────────────────────

    companion object {
        /**
         * Normalise a domain/URL input by delegating to
         * [BrowserUrlExtractor.sanitizeDomain], keeping extraction and storage
         * normalization strictly consistent.
         */
        fun normalizeDomain(domain: String): String? {
            return BrowserUrlExtractor.sanitizeDomain(domain)
        }

        /** Well-known domain → friendly display name map. */
        private val KNOWN_DISPLAY_NAMES = mapOf(
            "youtube.com" to "YouTube",
            "google.com" to "Google",
            "chatgpt.com" to "ChatGPT",
            "roboapply.jobs" to "RoboApply",
            "reddit.com" to "Reddit",
            "instagram.com" to "Instagram",
            "facebook.com" to "Facebook",
            "github.com" to "GitHub",
            "linkedin.com" to "LinkedIn",
            "twitter.com" to "Twitter",
            "x.com" to "X (Twitter)",
            "wikipedia.org" to "Wikipedia",
            "amazon.com" to "Amazon",
            "amazon.in" to "Amazon India",
            "flipkart.com" to "Flipkart",
            "stackoverflow.com" to "Stack Overflow",
            "medium.com" to "Medium",
            "netflix.com" to "Netflix",
            "spotify.com" to "Spotify",
            "whatsapp.com" to "WhatsApp",
            "telegram.org" to "Telegram",
            "discord.com" to "Discord",
            "twitch.tv" to "Twitch",
            "pinterest.com" to "Pinterest",
            "quora.com" to "Quora",
            "bing.com" to "Bing",
            "yahoo.com" to "Yahoo",
            "outlook.com" to "Outlook",
            "gmail.com" to "Gmail",
            "drive.google.com" to "Google Drive",
            "docs.google.com" to "Google Docs",
            "maps.google.com" to "Google Maps",
            "play.google.com" to "Google Play",
            "mail.google.com" to "Gmail",
            "news.google.com" to "Google News",
        )

        /**
         * Get a friendly display name for a domain.
         *
         * Looks up the normalized domain in a built-in map of well-known
         * websites. For unknown domains, capitalizes the first meaningful
         * part of the domain name.
         *
         * Examples:
         *   youtube.com  → "YouTube"
         *   google.com   → "Google"
         *   roboapply.jobs → "RoboApply"
         *   somesite.io  → "Somesite"
         */
        fun displayNameForDomain(domain: String): String {
            val normalized = normalizeDomain(domain) ?: domain.lowercase().trim()

            // Check known names first
            KNOWN_DISPLAY_NAMES[normalized]?.let { return it }

            // Fallback: capitalize the first part of the domain
            val firstPart = normalized.substringBefore(".")
            return firstPart.replaceFirstChar { it.uppercase() }
        }
    }
}
