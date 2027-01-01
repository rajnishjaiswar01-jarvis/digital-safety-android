package com.digitalsafety.app.browser.tracking

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserTrackingPreferencesTest {

    private class InMemoryBooleanStore : ConsentBooleanStore {
        private val values = mutableMapOf<String, Boolean>()

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
            values[key] ?: defaultValue

        override fun putBoolean(key: String, value: Boolean) {
            values[key] = value
        }
    }

    @Test
    fun defaults_consentAndTrackingAreFalse() {
        val prefs = BrowserTrackingPreferences(InMemoryBooleanStore())

        assertFalse(prefs.isConsentAcknowledged())
        assertFalse(prefs.isTrackingEnabled())
        assertFalse(prefs.isEffectivelyEnabled())
    }

    @Test
    fun setTrackingEnabled_refusedBeforeConsent() {
        val prefs = BrowserTrackingPreferences(InMemoryBooleanStore())

        val result = prefs.setTrackingEnabled(true)

        assertFalse(result)
        assertFalse(prefs.isTrackingEnabled())
        assertFalse(prefs.isEffectivelyEnabled())
    }

    @Test
    fun acknowledgeConsent_doesNotAutomaticallyEnableTracking() {
        val prefs = BrowserTrackingPreferences(InMemoryBooleanStore())

        prefs.acknowledgeConsent()

        assertTrue(prefs.isConsentAcknowledged())
        assertFalse(prefs.isTrackingEnabled())
        assertFalse(prefs.isEffectivelyEnabled())
    }

    @Test
    fun acknowledgeConsent_preservesIntentionallyPausedTrackingPreference() {
        val store = InMemoryBooleanStore()
        val prefs = BrowserTrackingPreferences(store)

        // User acknowledges, explicitly enables tracking, then intentionally pauses it.
        prefs.acknowledgeConsent()
        assertTrue(prefs.setTrackingEnabled(true))
        assertTrue(prefs.isEffectivelyEnabled())
        assertTrue(prefs.setTrackingEnabled(false))
        assertFalse(prefs.isTrackingEnabled())

        // Re-opening Manage Access / acknowledging again must NOT turn tracking back on.
        prefs.acknowledgeConsent()

        assertTrue(prefs.isConsentAcknowledged())
        assertFalse(prefs.isTrackingEnabled())
        assertFalse(prefs.isEffectivelyEnabled())
    }

    @Test
    fun explicitToggle_persistsAcrossNewPreferencesInstance() {
        val store = InMemoryBooleanStore()
        val initial = BrowserTrackingPreferences(store)
        initial.acknowledgeConsent()
        assertTrue(initial.setTrackingEnabled(true))

        val reloaded = BrowserTrackingPreferences(store)
        assertTrue(reloaded.isConsentAcknowledged())
        assertTrue(reloaded.isTrackingEnabled())
        assertTrue(reloaded.isEffectivelyEnabled())
    }
}
