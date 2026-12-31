package com.digitalsafety.app.browser.tracking

import android.util.Log

/**
 * A completed browsing session on a single domain.
 *
 * Recorded when the user navigates away from a domain,
 * switches tabs, or leaves the browser.
 */
data class CompletedSession(
    val domain: String,
    val url: String,
    val browserPackage: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationMs: Long,
    val date: String  // "yyyy-MM-dd"
)

/**
 * Pure Kotlin state machine for tracking browser sessions.
 *
 * Tracks the currently active domain and emits a [CompletedSession]
 * whenever the domain changes, the browser changes, or the browser
 * loses focus.
 *
 * Debouncing: Rapid accessibility events for the same domain
 * do NOT create separate sessions. A session continues as long
 * as the same domain remains in the URL bar.
 *
 * Domain stability: A domain change is only committed after the
 * new domain has been observed [DOMAIN_CONFIRM_COUNT] times or
 * persists for [DOMAIN_CONFIRM_MS]. This prevents brief flickers
 * in Chrome's URL bar from splitting sessions.
 *
 * Null tolerance: If URL extraction temporarily returns null,
 * the current session is NOT closed. Chrome accessibility events
 * frequently contain incomplete data during scrolling/loading.
 *
 * Thread safety: this class is NOT thread-safe. Call all methods
 * from the same thread (the AccessibilityService main thread).
 */
class BrowserSessionTracker(
    private val now: () -> Long = { System.currentTimeMillis() },
    private val onSessionCompleted: (CompletedSession) -> Unit = {}
) {
    companion object {
        private const val TAG = "BrowserSessionTracker"

        /**
         * Minimum session duration to record (avoids noise from rapid transitions).
         * Sessions shorter than this are silently dropped.
         */
        private const val MIN_SESSION_MS = 2_000L  // 2 seconds

        /**
         * Grace period: after a potential domain change, wait this long
         * before committing. If the old domain reappears within this window,
         * we treat the change as noise and keep the original session.
         */
        private const val DOMAIN_CONFIRM_MS = 2_000L  // 2 seconds

        /**
         * Number of consecutive events with the new domain before we
         * commit the domain change. Provides stability against one-off
         * URL bar flickers.
         */
        private const val DOMAIN_CONFIRM_COUNT = 2

        /**
         * How long a session can survive without receiving any event
         * before we consider it stale. This handles edge cases where
         * the browser is open but generating no events.
         * Not used for active closing — only for staleness checks.
         */
        private const val SESSION_STALE_MS = 5 * 60 * 1_000L  // 5 minutes
    }

    // ── Current session state ─────────────────────────────────
    private var currentDomain: String? = null
    private var currentUrl: String? = null
    private var currentBrowser: String? = null
    private var sessionStartMs: Long = 0L
    private var lastSeenMs: Long = 0L  // last time we got an event for this session

    // ── Pending domain change state ───────────────────────────
    // When we detect a different domain, we don't immediately commit it.
    // Instead we track it here and only commit after confirmation.
    private var pendingDomain: String? = null
    private var pendingUrl: String? = null
    private var pendingBrowser: String? = null
    private var pendingFirstSeenMs: Long = 0L
    private var pendingCount: Int = 0

    /**
     * Called when a URL/domain is detected in a browser.
     *
     * If the domain or browser changed, the previous session is closed
     * and a new one starts — but ONLY after the new domain has been
     * confirmed (stability check).
     *
     * If the domain is the same as the active session, this updates
     * lastSeen and is otherwise a no-op.
     */
    fun onDomainDetected(domain: String, url: String, browser: String): CompletedSession? {
        val nowMs = now()

        // ── Case 1: Same domain + same browser → continue session ──
        if (domain == currentDomain && browser == currentBrowser) {
            currentUrl = url
            lastSeenMs = nowMs
            // Clear any pending domain change — user went back to current domain
            clearPendingDomain()
            return null
        }

        // ── Case 2: No active session → start one immediately ──
        if (currentDomain == null) {
            startNewSession(domain, url, browser, nowMs)
            return null
        }

        // ── Case 3: Different domain detected → stability check ──
        return handlePotentialDomainChange(domain, url, browser, nowMs)
    }

    /**
     * Called when URL extraction returns null/empty for a browser event.
     *
     * This does NOT close the current session. Chrome frequently fails
     * to provide URL bar text during scrolling, loading, and DOM changes.
     * The session stays alive.
     */
    fun onNullUrlEvent(browser: String) {
        val nowMs = now()
        // If we have an active session in this browser, just update lastSeen
        if (currentBrowser == browser && currentDomain != null) {
            lastSeenMs = nowMs
        }
        // Don't clear pending domain — a null event doesn't confirm anything
    }

    /**
     * Called when the browser loses focus (user leaves browser,
     * screen off, etc). Closes the current session if one exists.
     */
    fun onBrowserLostFocus(): CompletedSession? {
        clearPendingDomain()
        val completed = closeCurrentSession()
        if (completed != null) {
            Log.d(TAG, "Browser lost focus, closed session: ${completed.domain}")
        }
        return completed
    }

    /**
     * Returns info about the current active session for diagnostic display.
     */
    fun getCurrentSessionInfo(): ActiveSessionInfo? {
        val domain = currentDomain ?: return null
        val browser = currentBrowser ?: return null
        return ActiveSessionInfo(
            domain = domain,
            url = currentUrl ?: domain,
            browserPackage = browser,
            startTimeMs = sessionStartMs,
            elapsedMs = now() - sessionStartMs
        )
    }

    fun hasActiveSession(): Boolean = currentDomain != null

    // ── Internal helpers ──────────────────────────────────────

    /**
     * Handle a potential domain change with stability checking.
     *
     * We don't immediately switch — we require the new domain to be
     * observed consistently before committing.
     */
    private fun handlePotentialDomainChange(
        domain: String, url: String, browser: String, nowMs: Long
    ): CompletedSession? {

        // Browser changed entirely → commit immediately (different app)
        if (browser != currentBrowser) {
            Log.d(TAG, "Browser changed: $currentBrowser → $browser, committing switch")
            clearPendingDomain()
            val completed = closeCurrentSession()
            startNewSession(domain, url, browser, nowMs)
            return completed
        }

        // Same browser, different domain → apply stability check
        if (domain == pendingDomain) {
            // Same pending domain seen again → increment count
            pendingCount++
            pendingUrl = url
            val elapsed = nowMs - pendingFirstSeenMs

            if (pendingCount >= DOMAIN_CONFIRM_COUNT || elapsed >= DOMAIN_CONFIRM_MS) {
                // Confirmed! Commit the domain change.
                Log.d(TAG, "Domain change confirmed: $currentDomain → $domain " +
                        "(count=$pendingCount, elapsed=${elapsed}ms)")
                val completed = closeCurrentSession()
                // Start the new session from when the pending domain was first seen
                startNewSession(domain, url, browser, pendingFirstSeenMs)
                lastSeenMs = nowMs
                clearPendingDomain()
                return completed
            }

            // Not confirmed yet — keep waiting
            return null

        } else {
            // Different domain than what's pending → reset pending
            pendingDomain = domain
            pendingUrl = url
            pendingBrowser = browser
            pendingFirstSeenMs = nowMs
            pendingCount = 1

            Log.d(TAG, "Potential domain change: $currentDomain → $domain (pending confirmation)")
            return null
        }
    }

    private fun startNewSession(domain: String, url: String, browser: String, startMs: Long) {
        currentDomain = domain
        currentUrl = url
        currentBrowser = browser
        sessionStartMs = startMs
        lastSeenMs = startMs
        Log.d(TAG, "Session started: $domain ($browser)")
    }

    private fun closeCurrentSession(): CompletedSession? {
        val domain = currentDomain ?: return null
        val browser = currentBrowser ?: return null
        val endMs = if (lastSeenMs > sessionStartMs) lastSeenMs else now()
        val durationMs = endMs - sessionStartMs

        val url = currentUrl ?: domain
        currentDomain = null
        currentUrl = null
        currentBrowser = null

        // Skip very short sessions to reduce noise
        if (durationMs < MIN_SESSION_MS) {
            Log.d(TAG, "Skipping short session: $domain (${durationMs}ms)")
            return null
        }

        val session = CompletedSession(
            domain = domain,
            url = url,
            browserPackage = browser,
            startTimeMs = sessionStartMs,
            endTimeMs = endMs,
            durationMs = durationMs,
            date = formatDate(sessionStartMs)
        )

        Log.i(TAG, "Session completed: $domain — ${formatDurationSimple(durationMs)}")
        onSessionCompleted(session)
        return session
    }

    private fun clearPendingDomain() {
        pendingDomain = null
        pendingUrl = null
        pendingBrowser = null
        pendingFirstSeenMs = 0L
        pendingCount = 0
    }

    private fun formatDate(millis: Long): String {
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        return sdf.format(java.util.Date(millis))
    }

    private fun formatDurationSimple(ms: Long): String {
        val totalSeconds = ms / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s"
    }
}

/**
 * Snapshot of the currently active session for diagnostic UI.
 */
data class ActiveSessionInfo(
    val domain: String,
    val url: String,
    val browserPackage: String,
    val startTimeMs: Long,
    val elapsedMs: Long
)
