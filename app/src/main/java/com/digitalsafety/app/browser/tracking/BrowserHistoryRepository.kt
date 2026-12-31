package com.digitalsafety.app.browser.tracking

import com.digitalsafety.app.core.database.dao.BrowserVisitDao
import com.digitalsafety.app.core.database.dao.DomainUsageAggregate
import com.digitalsafety.app.core.database.entities.BrowserVisitEntity
import com.digitalsafety.app.core.util.UsagePeriod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Repository for browser visit history.
 *
 * Handles persistence, domain normalization, and aggregation.
 * All data is stored locally in Room — no cloud/server.
 */
class BrowserHistoryRepository(
    private val browserVisitDao: BrowserVisitDao
) {

    /**
     * Save a completed browser session to Room.
     * Called from BrowserTrackingService when a session ends.
     */
    suspend fun saveSession(session: CompletedSession) = withContext(Dispatchers.IO) {
        val normalizedDomain = normalizeDomain(session.domain)
        browserVisitDao.insertVisit(
            BrowserVisitEntity(
                domain = normalizedDomain,
                originalDomain = session.domain,
                browserPackage = session.browserPackage,
                startTime = session.startTimeMs,
                endTime = session.endTimeMs,
                durationMs = session.durationMs,
                dateKey = session.date
            )
        )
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
        browserVisitDao.clearAllBrowserHistory()
    }

    // ── Domain normalization ─────────────────────────────────

    companion object {
        /**
         * Normalize a domain by removing common mobile/www prefixes.
         *
         * Examples:
         *   m.youtube.com → youtube.com
         *   www.youtube.com → youtube.com
         *   mobile.twitter.com → twitter.com
         *   en.m.wikipedia.org → wikipedia.org  (keeps meaningful TLD)
         *   mail.google.com → mail.google.com  (keeps meaningful subdomain)
         *
         * Does NOT blindly strip all subdomains — only known mobile/www prefixes.
         */
        fun normalizeDomain(domain: String): String {
            var d = domain.lowercase().trim()

            // Strip protocol if accidentally included
            d = d.removePrefix("https://").removePrefix("http://")

            // Remove trailing slash/path
            d = d.split("/").first()

            // Strip well-known non-meaningful prefixes
            val prefixesToStrip = listOf("www.", "m.", "mobile.", "amp.")
            for (prefix in prefixesToStrip) {
                if (d.startsWith(prefix)) {
                    val candidate = d.removePrefix(prefix)
                    // Only strip if what remains still has at least one dot (is a valid domain)
                    if (candidate.contains(".")) {
                        d = candidate
                        break // Only strip one prefix layer
                    }
                }
            }

            return d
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
            val normalized = normalizeDomain(domain)

            // Check known names first
            KNOWN_DISPLAY_NAMES[normalized]?.let { return it }

            // Fallback: capitalize the first part of the domain
            val firstPart = normalized.substringBefore(".")
            return firstPart.replaceFirstChar { it.uppercase() }
        }
    }
}
