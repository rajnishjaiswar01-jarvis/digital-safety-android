package com.digitalsafety.app.browser.tracking

import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.net.URI

/**
 * Extracts the current URL/domain from a browser's URL bar
 * using AccessibilityService node inspection.
 *
 * Supports Chrome initially, with a clear extension pattern
 * for additional browsers.
 *
 * The view IDs used here are public Android resource identifiers
 * discovered by inspecting browser accessibility trees. The same
 * IDs are documented in aw-android's WebWatcher.kt (MPL-2.0),
 * but these are factual/functional identifiers, not copyrightable.
 */
object BrowserUrlExtractor {

    private const val TAG = "BrowserUrlExtractor"

    /**
     * Browser URL bar view IDs.
     *
     * Key = package name, Value = list of view IDs to try (in order).
     * Multiple IDs per browser handle different versions/modes.
     */
    private val BROWSER_URL_VIEW_IDS: Map<String, List<String>> = mapOf(
        "com.android.chrome" to listOf(
            "com.android.chrome:id/url_bar"
        ),
        "com.microsoft.emmx" to listOf(
            "com.microsoft.emmx:id/url_bar"
        ),
        "com.sec.android.app.sbrowser" to listOf(
            "com.sec.android.app.sbrowser:id/location_bar_edit_text",
            "com.sec.android.app.sbrowser:id/custom_tab_toolbar_url_bar_text"
        ),
        "com.opera.browser" to listOf(
            "com.opera.browser:id/url_field",
            "com.opera.browser:id/address_field"
        )
    )

    /**
     * Returns the set of browser packages we can extract URLs from.
     */
    fun supportedPackages(): Set<String> = BROWSER_URL_VIEW_IDS.keys

    /**
     * Check if a package is a supported browser for URL extraction.
     */
    fun isSupportedBrowser(packageName: String): Boolean =
        packageName in BROWSER_URL_VIEW_IDS

    /**
     * Attempt to extract the current URL/domain from the browser's URL bar.
     *
     * @param packageName The browser package name
     * @param event       The accessibility event (may carry a source node)
     * @return The extracted URL text, or null if extraction failed
     */
    fun extractUrl(packageName: String, event: AccessibilityEvent): String? {
        val viewIds = BROWSER_URL_VIEW_IDS[packageName] ?: return null

        // Try each known view ID for this browser
        for (viewId in viewIds) {
            val url = extractTextByViewId(event, viewId)
            if (url != null) return url
        }

        Log.d(TAG, "Could not extract URL from $packageName")
        return null
    }

    /**
     * Extract text from a node identified by its view resource ID.
     *
     * Uses the event's source node to search for the target view.
     * Properly recycles all AccessibilityNodeInfo references.
     */
    @Suppress("DEPRECATION") // recycle() deprecated on API 34+, still needed for minSdk 26
    private fun extractTextByViewId(event: AccessibilityEvent, viewId: String): String? {
        val source = event.source ?: return null
        try {
            val nodes = source.findAccessibilityNodeInfosByViewId(viewId)
            if (nodes.isNullOrEmpty()) return null

            try {
                val text = nodes.firstOrNull()?.text?.toString()
                return processUrlText(text)
            } finally {
                nodes.forEach { it.recycle() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error extracting URL from view $viewId: ${e.message}")
            return null
        } finally {
            source.recycle()
        }
    }

    /**
     * Clean and validate extracted URL bar text.
     *
     * Chrome's URL bar may show:
     *   - "youtube.com" (domain only — most common)
     *   - "youtube.com/watch?v=..." (with path)
     *   - "Search or type URL" (placeholder — should be rejected)
     *   - "" or null (empty — should be rejected)
     */
    private fun processUrlText(text: String?): String? {
        if (text.isNullOrBlank()) return null

        val trimmed = text.trim()

        // Reject common placeholder texts
        if (trimmed.equals("Search or type URL", ignoreCase = true)) return null
        if (trimmed.equals("Search or type web address", ignoreCase = true)) return null
        if (trimmed.startsWith("Search", ignoreCase = true) && !trimmed.contains(".")) return null

        // Must contain a dot to look like a domain (filters out search queries)
        if (!trimmed.contains(".")) return null

        return trimmed
    }

    /**
     * Extract the domain from URL bar text.
     *
     * Handles both "youtube.com" and "https://youtube.com/path" formats.
     * Falls back to the raw text if URI parsing fails.
     */
    fun extractDomain(urlText: String): String {
        // Strip protocol if present
        val cleaned = stripProtocol(urlText)

        // Try URI parsing for full URLs
        try {
            val withScheme = if (cleaned.contains("://")) cleaned else "https://$cleaned"
            val uri = URI(withScheme)
            val host = uri.host
            if (!host.isNullOrBlank()) {
                return host.removePrefix("www.")
            }
        } catch (_: Exception) {
            // URI parsing failed — fall back to text splitting
        }

        // Fallback: take everything before the first /
        val domain = cleaned.split("/").firstOrNull() ?: cleaned
        return domain.removePrefix("www.").lowercase()
    }

    /**
     * Strip protocol prefix from URL text.
     */
    private fun stripProtocol(text: String): String {
        return text
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .trim()
    }
}
