package com.digitalsafety.app.browser.tracking

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings

/**
 * Minimal key-value abstraction so [BrowserTrackingPreferences] consent rules
 * can be unit-tested on the JVM without Robolectric.
 */
internal interface ConsentBooleanStore {
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
}

private class SharedPrefsBooleanStore(
    private val prefs: SharedPreferences
) : ConsentBooleanStore {
    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }
}

/**
 * Lightweight SharedPreferences wrapper for optional browser domain tracking
 * consent and on/off control.
 *
 * Design rules:
 * - Both consent acknowledgement and tracking default to OFF.
 * - Existing OS Accessibility permission does NOT imply in-app consent.
 * - Consent acknowledgement and tracking activation are strictly separate:
 *   acknowledging the disclosure never flips tracking ON automatically.
 * - Both explicit acknowledgement AND trackingEnabled must be true before
 *   [BrowserTrackingService] processes any browser events.
 * - Preferences persist across process restarts.
 */
class BrowserTrackingPreferences private constructor(
    private val store: ConsentBooleanStore,
    private val prefs: SharedPreferences?
) {
    constructor(context: Context) : this(
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    private constructor(prefs: SharedPreferences) : this(
        store = SharedPrefsBooleanStore(prefs),
        prefs = prefs
    )

    internal constructor(store: ConsentBooleanStore) : this(
        store = store,
        prefs = null
    )

    fun isConsentAcknowledged(): Boolean =
        store.getBoolean(KEY_CONSENT_ACKNOWLEDGED, false)

    fun isTrackingEnabled(): Boolean =
        store.getBoolean(KEY_TRACKING_ENABLED, false)

    /**
     * Returns true only when the user has explicitly acknowledged the disclosure
     * AND has browser tracking turned on inside the app.
     */
    fun isEffectivelyEnabled(): Boolean =
        isConsentAcknowledged() && isTrackingEnabled()

    /**
     * Record explicit user acknowledgement of the Accessibility disclosure
     * WITHOUT modifying the user's current tracking ON/OFF preference.
     */
    fun acknowledgeConsent() {
        store.putBoolean(KEY_CONSENT_ACKNOWLEDGED, true)
    }

    /**
     * Toggle in-app browser domain tracking.
     *
     * Refuses to enable tracking if explicit disclosure consent has not been
     * acknowledged yet.
     */
    fun setTrackingEnabled(enabled: Boolean): Boolean {
        if (enabled && !isConsentAcknowledged()) {
            return false
        }
        store.putBoolean(KEY_TRACKING_ENABLED, enabled)
        return true
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs?.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs?.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        const val PREFS_NAME = "browser_tracking_prefs"
        const val KEY_CONSENT_ACKNOWLEDGED = "consent_acknowledged"
        const val KEY_TRACKING_ENABLED = "tracking_enabled"

        /**
         * Check whether Android currently lists [BrowserTrackingService] as an
         * enabled Accessibility Service for this app.
         */
        fun isOsAccessibilityEnabled(context: Context): Boolean {
            return try {
                val enabled = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ) ?: return false

                val component = ComponentName(context, BrowserTrackingService::class.java)
                val fullName = component.flattenToString()
                val shortName = component.flattenToShortString()

                enabled.split(':').any { entry ->
                    entry.equals(fullName, ignoreCase = true) ||
                        entry.equals(shortName, ignoreCase = true)
                }
            } catch (_: Exception) {
                false
            }
        }
    }
}
