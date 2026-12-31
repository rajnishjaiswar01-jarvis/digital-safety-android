package com.digitalsafety.app.browser

/**
 * Data model for website-level browser activity.
 *
 * NOT populated with fake data. This model is prepared for a future
 * browser tracking module that would require either:
 *   - AccessibilityService (to read browser URL bar)
 *   - A custom browser extension
 *   - ContentProvider from browser (not available on Chrome)
 *
 * Currently, only app-level browser usage is available via UsageStatsManager.
 * Website-level tracking is NOT possible without additional Android permissions.
 */
data class BrowserActivity(
    val browserPackageName: String,
    val browserName: String,
    val website: String,
    val title: String,
    val startTime: Long,
    val endTime: Long,
    val durationMs: Long,
    val date: String
)

/**
 * Summary of browser usage from UsageStatsManager (app-level only).
 * Website-level detail requires AccessibilityService or equivalent.
 */
data class BrowserUsageSummary(
    val browserPackageName: String,
    val browserName: String,
    val totalDurationMs: Long,
    val openCount: Int,
    val isInstalled: Boolean,
    val websiteTrackingAvailable: Boolean = false
)

/**
 * Known browser packages for detection.
 */
object KnownBrowsers {
    val BROWSER_PACKAGES = mapOf(
        "com.android.chrome" to "Chrome",
        "org.mozilla.firefox" to "Firefox",
        "com.brave.browser" to "Brave",
        "com.opera.browser" to "Opera",
        "com.opera.mini.native" to "Opera Mini",
        "com.microsoft.emmx" to "Edge",
        "com.sec.android.app.sbrowser" to "Samsung Internet",
        "com.vivaldi.browser" to "Vivaldi",
        "org.mozilla.focus" to "Firefox Focus",
        "com.duckduckgo.mobile.android" to "DuckDuckGo",
        "com.kiwibrowser.browser" to "Kiwi Browser"
    )

    fun isBrowser(packageName: String): Boolean = packageName in BROWSER_PACKAGES

    fun getBrowserName(packageName: String): String =
        BROWSER_PACKAGES[packageName] ?: packageName
}
