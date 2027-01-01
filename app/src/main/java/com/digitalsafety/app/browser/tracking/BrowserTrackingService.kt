package com.digitalsafety.app.browser.tracking

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.view.accessibility.AccessibilityEvent
import com.digitalsafety.app.DigitalSafetyApp
import com.digitalsafety.app.core.util.SafeLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * General, non-sensitive error categories exposed to the diagnostics screen.
 * No exception messages, URLs, domains, or package names are included.
 */
enum class DiagnosticErrorCategory(val label: String) {
    NONE("None"),
    STORAGE_UNAVAILABLE("Storage unavailable"),
    PERSISTENCE_FAILED("Unable to save visit")
}

/**
 * Opt-in AccessibilityService that detects normalised website domains in
 * supported browsers.
 *
 * Privacy & consent guarantees:
 * - Processes events ONLY when both OS Accessibility access AND explicit in-app
 *   consent + tracking preference are enabled.
 * - Raw URL text exists only transiently inside [BrowserUrlExtractor] and is
 *   never retained in models, StateFlows, Room, diagnostics, or logs.
 * - Production diagnostics expose only sanitised status, counters, and general
 *   error categories.
 * - Pausing tracking or clearing history immediately discards active/pending
 *   session state and invalidates in-flight persistence generations.
 */
class BrowserTrackingService : AccessibilityService() {

    companion object {
        private const val TAG = "BrowserTrackingService"

        @Volatile
        private var activeInstance: BrowserTrackingService? = null

        private val _isServiceConnected = MutableStateFlow(false)
        val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

        private val _isTrackingEnabled = MutableStateFlow(false)
        val isTrackingEnabled: StateFlow<Boolean> = _isTrackingEnabled.asStateFlow()

        private val _eventCount = MutableStateFlow(0L)
        val eventCount: StateFlow<Long> = _eventCount.asStateFlow()

        private val _lastErrorCategory = MutableStateFlow(DiagnosticErrorCategory.NONE)
        val lastErrorCategory: StateFlow<DiagnosticErrorCategory> = _lastErrorCategory.asStateFlow()

        /**
         * Packages that should NOT trigger "browser lost focus" while the user
         * remains inside a browser.
         */
        private val SYSTEM_OVERLAY_PACKAGES = setOf(
            "com.android.systemui",
            "com.samsung.android.app.cocktailbarservice",
            "com.samsung.android.app.routines",
            "com.miui.home",
            "com.android.inputmethod.latin",
            "com.google.android.inputmethod.latin",
            "com.samsung.android.honeyboard",
            "com.swiftkey.swiftkey",
            "com.touchtype.swiftkey",
            "com.baidu.input",
            "com.android.packageinstaller",
            "android",
            "com.android.providers.downloads.ui",
            "com.google.android.permissioncontroller",
            "com.google.android.gms"
        )

        /**
         * Called when the user pauses tracking or clears browser history.
         * Safely clears active/pending session state on the running service
         * instance (if any) without persisting the session.
         */
        fun clearActiveSessionState(resetEventCount: Boolean = false) {
            activeInstance?.let { service ->
                service.repository?.invalidatePendingSessions()
                service.resetTrackingState(resetEventCount)
            }
            if (resetEventCount) {
                _eventCount.value = 0L
            }
        }
    }

    private val trackerLock = Any()
    private lateinit var sessionTracker: BrowserSessionTracker
    private var repository: BrowserHistoryRepository? = null
    private var trackingPreferences: BrowserTrackingPreferences? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Kept as a field so SharedPreferences does not garbage-collect the listener.
    private val preferenceChangeListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == BrowserTrackingPreferences.KEY_TRACKING_ENABLED ||
                key == BrowserTrackingPreferences.KEY_CONSENT_ACKNOWLEDGED
            ) {
                val enabled = trackingPreferences?.isEffectivelyEnabled() == true
                _isTrackingEnabled.value = enabled
                if (!enabled) {
                    repository?.invalidatePendingSessions()
                    resetTrackingState(resetEventCount = false)
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
        activeInstance = this

        val app = application as? DigitalSafetyApp
        repository = app?.container?.browserHistoryRepository
        trackingPreferences = app?.container?.browserTrackingPreferences
            ?: BrowserTrackingPreferences(applicationContext)

        if (repository == null) {
            _lastErrorCategory.value = DiagnosticErrorCategory.STORAGE_UNAVAILABLE
            SafeLogger.w(TAG, "Browser history repository unavailable")
        }

        _isTrackingEnabled.value = trackingPreferences?.isEffectivelyEnabled() == true
        trackingPreferences?.registerListener(preferenceChangeListener)

        sessionTracker = BrowserSessionTracker(
            onSessionCompleted = { session ->
                val repo = repository
                if (repo == null) {
                    _lastErrorCategory.value = DiagnosticErrorCategory.STORAGE_UNAVAILABLE
                    return@BrowserSessionTracker
                }

                // Capture generation BEFORE checking consent so a concurrent pause
                // cannot race between the check and the capture.
                val capturedGeneration = repo.currentGeneration()
                if (trackingPreferences?.isEffectivelyEnabled() != true) {
                    return@BrowserSessionTracker
                }

                serviceScope.launch {
                    try {
                        if (trackingPreferences?.isEffectivelyEnabled() != true) {
                            return@launch
                        }
                        val saved = repo.saveSession(
                            session = session,
                            expectedGeneration = capturedGeneration,
                            isTrackingStillEnabled = {
                                trackingPreferences?.isEffectivelyEnabled() == true
                            }
                        )
                        if (saved && _lastErrorCategory.value == DiagnosticErrorCategory.PERSISTENCE_FAILED) {
                            _lastErrorCategory.value = DiagnosticErrorCategory.NONE
                        }
                    } catch (_: Exception) {
                        _lastErrorCategory.value = DiagnosticErrorCategory.PERSISTENCE_FAILED
                        SafeLogger.e(TAG, "Failed to persist completed session")
                    }
                }
            }
        )

        SafeLogger.i(TAG, "Service created")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        _isServiceConnected.value = true
        _isTrackingEnabled.value = trackingPreferences?.isEffectivelyEnabled() == true
        SafeLogger.i(TAG, "Service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        // Enforce explicit in-app consent + tracking preference on every event.
        val prefs = trackingPreferences
        if (prefs == null || !prefs.isEffectivelyEnabled()) {
            _isTrackingEnabled.value = false
            resetTrackingState(resetEventCount = false)
            return
        }

        _isTrackingEnabled.value = true
        val packageName = event.packageName?.toString() ?: return
        val eventType = event.eventType

        _eventCount.update { it + 1 }

        if (BrowserUrlExtractor.isSupportedBrowser(packageName)) {
            handleBrowserEvent(packageName, event)
        } else if (shouldTriggerBrowserLostFocus(packageName, eventType)) {
            handleBrowserLostFocus()
        }
    }

    private fun shouldTriggerBrowserLostFocus(packageName: String, eventType: Int): Boolean {
        val hasSession = synchronized(trackerLock) { sessionTracker.hasActiveSession() }
        if (!hasSession) return false
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return false
        if (packageName in SYSTEM_OVERLAY_PACKAGES) return false

        if (packageName.contains("inputmethod", ignoreCase = true) ||
            packageName.contains("keyboard", ignoreCase = true) ||
            packageName.contains("swiftkey", ignoreCase = true)
        ) {
            return false
        }

        return true
    }

    private fun handleBrowserEvent(browserPackage: String, event: AccessibilityEvent) {
        val domain = BrowserUrlExtractor.extractDomain(browserPackage, event)

        synchronized(trackerLock) {
            if (domain != null) {
                sessionTracker.onDomainDetected(domain, browserPackage)
            } else {
                sessionTracker.onNullUrlEvent(browserPackage)
            }
        }
    }

    private fun handleBrowserLostFocus() {
        synchronized(trackerLock) {
            sessionTracker.onBrowserLostFocus()
        }
    }

    private fun resetTrackingState(resetEventCount: Boolean) {
        synchronized(trackerLock) {
            if (::sessionTracker.isInitialized) {
                sessionTracker.reset()
            }
        }
        if (resetEventCount) {
            _eventCount.value = 0L
        }
    }

    override fun onInterrupt() {
        SafeLogger.w(TAG, "Service interrupted")
        handleBrowserLostFocus()
    }

    override fun onDestroy() {
        SafeLogger.i(TAG, "Service destroyed")
        trackingPreferences?.unregisterListener(preferenceChangeListener)
        handleBrowserLostFocus()
        _isServiceConnected.value = false
        if (activeInstance === this) {
            activeInstance = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }
}
