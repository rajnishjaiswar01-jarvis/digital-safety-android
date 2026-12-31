package com.digitalsafety.app.browser.tracking

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * AccessibilityService that detects the currently visible website domain
 * in supported browsers (Chrome initially).
 *
 * Production version: persists completed sessions to Room via
 * BrowserHistoryRepository. Also maintains in-memory state for
 * the diagnostic screen.
 *
 * Session rules:
 * - One continuous visit to the same domain = ONE session/visit
 * - TYPE_WINDOW_CONTENT_CHANGED does NOT create new sessions
 * - Null/empty URL extractions do NOT close the current session
 * - "Browser lost focus" is only triggered by genuine foreground app changes
 *   (TYPE_WINDOW_STATE_CHANGED from a non-browser, non-system package)
 * - System overlays, keyboards, and notification shade do NOT end sessions
 *
 * Privacy: Only domain names and timestamps are recorded. No page content,
 * passwords, form data, or personal information is collected.
 */
class BrowserTrackingService : AccessibilityService() {

    companion object {
        private const val TAG = "BrowserTrackingService"
        private const val MAX_SESSION_LOG = 50

        // Static state accessible from diagnostic UI
        private val _isServiceRunning = MutableStateFlow(false)
        val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

        private val _completedSessions = MutableStateFlow<List<CompletedSession>>(emptyList())
        val completedSessions: StateFlow<List<CompletedSession>> = _completedSessions.asStateFlow()

        private val _activeSession = MutableStateFlow<ActiveSessionInfo?>(null)
        val activeSession: StateFlow<ActiveSessionInfo?> = _activeSession.asStateFlow()

        private val _lastEvent = MutableStateFlow("")
        val lastEvent: StateFlow<String> = _lastEvent.asStateFlow()

        private val _eventCount = MutableStateFlow(0L)
        val eventCount: StateFlow<Long> = _eventCount.asStateFlow()

        /**
         * Packages that should NOT trigger "browser lost focus".
         * These are system components that frequently fire accessibility events
         * even while the user remains in a browser.
         */
        private val SYSTEM_OVERLAY_PACKAGES = setOf(
            "com.android.systemui",             // Status bar, notification shade, quick settings
            "com.samsung.android.app.cocktailbarservice",  // Samsung edge panel
            "com.samsung.android.app.routines",  // Samsung routines
            "com.miui.home",                     // Xiaomi launcher (gesture hints)
            "com.android.inputmethod.latin",     // Google keyboard
            "com.google.android.inputmethod.latin", // Gboard
            "com.samsung.android.honeyboard",    // Samsung keyboard
            "com.swiftkey.swiftkey",             // SwiftKey
            "com.touchtype.swiftkey",            // SwiftKey alt package
            "com.baidu.input",                   // Baidu IME
            "com.android.packageinstaller",      // Package installer dialogs
            "android",                           // System process
            "com.android.providers.downloads.ui", // Download notifications
            "com.google.android.permissioncontroller", // Permission dialogs
            "com.google.android.gms",            // Google Play Services (background events)
        )
    }

    private lateinit var sessionTracker: BrowserSessionTracker
    private var lastActivePackage: String? = null
    private var repository: BrowserHistoryRepository? = null

    /** Coroutine scope for non-blocking DB writes. Cancelled in onDestroy. */
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "BrowserTrackingService created")

        // Get repository from AppContainer
        try {
            val app = application as? com.digitalsafety.app.DigitalSafetyApp
            repository = app?.container?.browserHistoryRepository
            Log.i(TAG, "Repository initialized: ${repository != null}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get repository: ${e.message}")
        }

        sessionTracker = BrowserSessionTracker(
            onSessionCompleted = { session ->
                // 1. Persist to Room (non-blocking)
                repository?.let { repo ->
                    serviceScope.launch {
                        try {
                            repo.saveSession(session)
                            Log.d(TAG, "Session persisted: ${session.domain}")
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to persist session: ${e.message}")
                        }
                    }
                }

                // 2. Update in-memory log for diagnostic UI
                val current = _completedSessions.value.toMutableList()
                current.add(0, session)
                if (current.size > MAX_SESSION_LOG) {
                    current.removeAt(current.lastIndex)
                }
                _completedSessions.value = current
                _activeSession.value = null
            }
        )
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.i(TAG, "BrowserTrackingService connected — accessibility events active")
        _isServiceRunning.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val packageName = event.packageName?.toString() ?: return
        val eventType = event.eventType

        _eventCount.value += 1

        if (BrowserUrlExtractor.isSupportedBrowser(packageName)) {
            // ── Event from a browser ──
            handleBrowserEvent(packageName, event, eventType)
        } else if (shouldTriggerBrowserLostFocus(packageName, eventType)) {
            // ── Genuine foreground app change away from browser ──
            handleBrowserLostFocus(packageName)
        }
        // All other events (system overlays, keyboards, content changes
        // from non-browser packages) are silently ignored — they do NOT
        // close the browser session.
    }

    /**
     * Determine if a non-browser event should trigger "browser lost focus".
     *
     * Only TYPE_WINDOW_STATE_CHANGED from a real foreground app counts.
     * System overlays, keyboards, and content changes are ignored because
     * they fire constantly while the user remains in the browser.
     */
    private fun shouldTriggerBrowserLostFocus(packageName: String, eventType: Int): Boolean {
        // Must have an active browser session to lose focus
        if (!sessionTracker.hasActiveSession()) return false

        // Only WINDOW_STATE_CHANGED indicates a genuine app transition.
        // WINDOW_CONTENT_CHANGED from a non-browser package is typically
        // a system overlay update and must NOT end the session.
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return false

        // Ignore known system/overlay packages that fire events while
        // the user is still in the browser
        if (packageName in SYSTEM_OVERLAY_PACKAGES) return false

        // Ignore keyboard packages generically (any IME)
        if (packageName.contains("inputmethod", ignoreCase = true) ||
            packageName.contains("keyboard", ignoreCase = true) ||
            packageName.contains("swiftkey", ignoreCase = true)) return false

        // This is a genuine foreground switch to a different app
        Log.d(TAG, "Genuine browser lost focus detected → $packageName")
        return true
    }

    private fun handleBrowserEvent(browserPackage: String, event: AccessibilityEvent, eventType: Int) {
        val urlText = BrowserUrlExtractor.extractUrl(browserPackage, event)

        if (urlText != null) {
            val domain = BrowserUrlExtractor.extractDomain(urlText)

            _lastEvent.value = "${timeFormat.format(Date())} | $domain | ${eventTypeName(eventType)}"

            sessionTracker.onDomainDetected(domain, urlText, browserPackage)

            _activeSession.value = sessionTracker.getCurrentSessionInfo()

            lastActivePackage = browserPackage
        } else {
            // URL extraction returned null — this happens frequently during
            // scrolling, page loading, and DOM changes. Do NOT close or
            // restart the session. Just notify the tracker so it can
            // update lastSeen.
            sessionTracker.onNullUrlEvent(browserPackage)

            if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                _lastEvent.value = "${timeFormat.format(Date())} | (no URL) | ${eventTypeName(eventType)}"
            }
            lastActivePackage = browserPackage
        }
    }

    private fun handleBrowserLostFocus(newPackage: String) {
        Log.d(TAG, "Browser lost focus → $newPackage")
        _lastEvent.value = "${timeFormat.format(Date())} | Left browser → $newPackage"

        sessionTracker.onBrowserLostFocus()
        _activeSession.value = null
        lastActivePackage = newPackage
    }

    override fun onInterrupt() {
        Log.w(TAG, "BrowserTrackingService interrupted")
        sessionTracker.onBrowserLostFocus()
        _activeSession.value = null
    }

    override fun onDestroy() {
        Log.i(TAG, "BrowserTrackingService destroyed")
        sessionTracker.onBrowserLostFocus()
        _isServiceRunning.value = false
        _activeSession.value = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun eventTypeName(type: Int): String = when (type) {
        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> "WINDOW_STATE"
        AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> "CONTENT_CHANGED"
        AccessibilityEvent.TYPE_WINDOWS_CHANGED -> "WINDOWS_CHANGED"
        else -> "TYPE_$type"
    }
}
