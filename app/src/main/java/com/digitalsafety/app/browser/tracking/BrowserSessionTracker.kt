package com.digitalsafety.app.browser.tracking

import com.digitalsafety.app.core.util.SafeLogger
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A completed browsing session on a single normalised domain.
 *
 * Raw URL text (paths, query parameters, fragments) is intentionally NOT part
 * of this model.
 */
data class CompletedSession(
    val domain: String,
    val browserPackage: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationMs: Long,
    val date: String  // "yyyy-MM-dd"
)

/**
 * Pure Kotlin state machine for tracking browser domain sessions.
 *
 * Tracks the currently active normalised domain and emits a [CompletedSession]
 * whenever the domain changes, the browser changes, or the browser loses focus.
 *
 * Debouncing: Rapid accessibility events for the same domain do NOT create
 * separate sessions.
 *
 * Domain stability: A domain change in the same browser is committed only after
 * the new domain is observed [DOMAIN_CONFIRM_COUNT] times or persists for
 * [DOMAIN_CONFIRM_MS].
 *
 * Null tolerance: Temporary null extraction results do NOT close the active
 * session.
 *
 * Thread safety: this class is NOT thread-safe. Callers must synchronise access
 * or confine all calls to a single thread.
 */
class BrowserSessionTracker(
    private val now: () -> Long = { System.currentTimeMillis() },
    private val onSessionCompleted: (CompletedSession) -> Unit = {}
) {
    companion object {
        private const val TAG = "BrowserSessionTracker"

        /**
         * Minimum session duration to record (avoids noise from rapid transitions).
         */
        private const val MIN_SESSION_MS = 2_000L

        /**
         * Grace period before committing a pending domain change.
         */
        private const val DOMAIN_CONFIRM_MS = 2_000L

        /**
         * Consecutive observations of a new domain required to confirm a change.
         */
        private const val DOMAIN_CONFIRM_COUNT = 2
    }

    // ── Current session state ─────────────────────────────────
    private var currentDomain: String? = null
    private var currentBrowser: String? = null
    private var sessionStartMs: Long = 0L
    private var lastSeenMs: Long = 0L

    // ── Pending domain change state ───────────────────────────
    private var pendingDomain: String? = null
    private var pendingBrowser: String? = null
    private var pendingFirstSeenMs: Long = 0L
    private var pendingCount: Int = 0

    /**
     * Record a sanitised domain observed in [browser].
     */
    fun onDomainDetected(domain: String, browser: String): CompletedSession? {
        if (domain.isBlank() || browser.isBlank()) return null
        val nowMs = now()

        // Case 1: Same domain + same browser → continue session.
        if (domain == currentDomain && browser == currentBrowser) {
            lastSeenMs = nowMs
            clearPendingDomain()
            return null
        }

        // Case 2: No active session → start immediately.
        if (currentDomain == null) {
            startNewSession(domain, browser, nowMs)
            return null
        }

        // Case 3: Different domain or browser → stability check.
        return handlePotentialDomainChange(domain, browser, nowMs)
    }

    /**
     * Called when domain extraction returns null for a browser event.
     * Keeps the active session alive during scrolling or page loads.
     */
    fun onNullUrlEvent(browser: String) {
        val nowMs = now()
        if (currentBrowser == browser && currentDomain != null) {
            lastSeenMs = nowMs
        }
    }

    /**
     * Called when the browser loses focus. Closes the active session if any.
     */
    fun onBrowserLostFocus(): CompletedSession? {
        clearPendingDomain()
        val completed = closeCurrentSession()
        if (completed != null) {
            SafeLogger.d(TAG, "Active session closed on focus loss")
        }
        return completed
    }

    /**
     * Immediately discard active and pending session state WITHOUT emitting
     * a completed session. Used when tracking is paused or browser history is
     * cleared so nothing is written back after user action.
     */
    fun reset() {
        val hadState = currentDomain != null || pendingDomain != null
        currentDomain = null
        currentBrowser = null
        sessionStartMs = 0L
        lastSeenMs = 0L
        clearPendingDomain()
        if (hadState) {
            SafeLogger.d(TAG, "Session state cleared")
        }
    }

    fun hasActiveSession(): Boolean = currentDomain != null

    /**
     * Returns true if a pending domain transition is currently buffered.
     */
    fun hasPendingDomain(): Boolean = pendingDomain != null

    private fun handlePotentialDomainChange(
        domain: String,
        browser: String,
        nowMs: Long
    ): CompletedSession? {
        // Browser changed entirely → commit switch immediately.
        if (browser != currentBrowser) {
            SafeLogger.d(TAG, "Browser transition committed")
            clearPendingDomain()
            val completed = closeCurrentSession()
            startNewSession(domain, browser, nowMs)
            return completed
        }

        // Same browser, different domain → stability check.
        if (domain == pendingDomain) {
            pendingCount++
            val elapsed = nowMs - pendingFirstSeenMs

            if (pendingCount >= DOMAIN_CONFIRM_COUNT || elapsed >= DOMAIN_CONFIRM_MS) {
                SafeLogger.d(TAG, "Domain transition confirmed")
                val completed = closeCurrentSession()
                startNewSession(domain, browser, pendingFirstSeenMs)
                lastSeenMs = nowMs
                clearPendingDomain()
                return completed
            }
            return null
        }

        pendingDomain = domain
        pendingBrowser = browser
        pendingFirstSeenMs = nowMs
        pendingCount = 1
        return null
    }

    private fun startNewSession(domain: String, browser: String, startMs: Long) {
        currentDomain = domain
        currentBrowser = browser
        sessionStartMs = startMs
        lastSeenMs = startMs
    }

    private fun closeCurrentSession(): CompletedSession? {
        val domain = currentDomain ?: return null
        val browser = currentBrowser ?: return null
        val endMs = if (lastSeenMs > sessionStartMs) lastSeenMs else now()
        val durationMs = endMs - sessionStartMs

        currentDomain = null
        currentBrowser = null

        if (durationMs < MIN_SESSION_MS) {
            return null
        }

        val session = CompletedSession(
            domain = domain,
            browserPackage = browser,
            startTimeMs = sessionStartMs,
            endTimeMs = endMs,
            durationMs = durationMs,
            date = formatDate(sessionStartMs)
        )

        SafeLogger.d(TAG, "Session completed")
        onSessionCompleted(session)
        return session
    }

    private fun clearPendingDomain() {
        pendingDomain = null
        pendingBrowser = null
        pendingFirstSeenMs = 0L
        pendingCount = 0
    }

    private fun formatDate(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(millis))
    }
}
