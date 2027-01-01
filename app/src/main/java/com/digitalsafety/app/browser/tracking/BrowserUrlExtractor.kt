package com.digitalsafety.app.browser.tracking

import android.view.accessibility.AccessibilityEvent
import com.digitalsafety.app.core.util.SafeLogger
import java.net.IDN
import java.net.URI
import java.util.Locale

/**
 * Extracts and immediately sanitises the currently visible browser hostname/domain
 * using AccessibilityService node inspection.
 *
 * Raw URL-bar text exists only briefly inside extraction so it can be reduced to
 * a validated lowercase hostname. Full URLs (paths, query strings, fragments, and
 * userinfo) are never returned, retained, logged, or persisted.
 *
 * The view IDs below are public Android resource identifiers observed in browser
 * accessibility trees.
 */
object BrowserUrlExtractor {

    private const val TAG = "BrowserUrlExtractor"
    private const val MAX_INPUT_LENGTH = 2_048
    private const val MAX_HOSTNAME_LENGTH = 253
    private const val MAX_LABEL_LENGTH = 63

    /**
     * Browser URL bar view IDs.
     *
     * Key = package name, Value = ordered list of candidate view resource IDs.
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

    private val PLACEHOLDER_TEXTS = setOf(
        "search or type url",
        "search or type web address",
        "search or enter address",
        "search or enter website",
        "type a web address"
    )

    /**
     * Non-web / browser-internal schemes rejected before host parsing.
     */
    private val REJECTED_SCHEME_PREFIXES = listOf(
        "chrome://",
        "chrome-extension://",
        "chrome-search://",
        "chrome-untrusted://",
        "edge://",
        "opera://",
        "samsunginternet://",
        "brave://",
        "vivaldi://",
        "about:",
        "file://",
        "content://",
        "javascript:",
        "data:",
        "blob:",
        "view-source:",
        "devtools:",
        "intent://",
        "android-app://",
        "mailto:",
        "tel:",
        "sms:"
    )

    private val COMMON_PREFIXES_TO_STRIP = listOf("www.", "m.", "mobile.", "amp.")
    private val ASCII_LABEL_REGEX = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$")
    private val ALPHA_TLD_REGEX = Regex("^[a-z]{2,63}$")
    private val PUNYCODE_TLD_REGEX = Regex("^xn--[a-z0-9-]{1,59}$")
    private val NUMERIC_ONLY_REGEX = Regex("^[0-9]+$")
    private val IPV4_CANDIDATE_REGEX = Regex("^[0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+$")

    /**
     * Returns the set of browser packages configured for domain extraction.
     */
    fun supportedPackages(): Set<String> = BROWSER_URL_VIEW_IDS.keys

    /**
     * Check if a package is a supported browser for domain extraction.
     */
    fun isSupportedBrowser(packageName: String): Boolean =
        packageName in BROWSER_URL_VIEW_IDS

    /**
     * Extract and immediately sanitise the current website domain from a
     * browser's URL bar.
     *
     * @return Normalised lowercase domain (e.g. `"youtube.com"`), or `null` if
     *         unavailable, internal, malformed, or not a valid domain/IPv4 host.
     */
    fun extractDomain(packageName: String, event: AccessibilityEvent): String? {
        val viewIds = BROWSER_URL_VIEW_IDS[packageName] ?: return null

        for (viewId in viewIds) {
            val domain = extractSanitisedDomainByViewId(event, viewId)
            if (domain != null) return domain
        }

        return null
    }

    /**
     * Read URL-bar text from the node identified by [viewId] and discard the
     * raw text immediately after sanitising it to a domain.
     *
     * Properly recycles all AccessibilityNodeInfo references.
     */
    @Suppress("DEPRECATION") // recycle() deprecated on API 34+, still required for minSdk 26
    private fun extractSanitisedDomainByViewId(
        event: AccessibilityEvent,
        viewId: String
    ): String? {
        val source = event.source ?: return null
        try {
            val nodes = source.findAccessibilityNodeInfosByViewId(viewId)
            if (nodes.isNullOrEmpty()) return null

            try {
                val rawText = nodes.firstOrNull()?.text?.toString()
                return sanitizeDomain(rawText)
            } finally {
                nodes.forEach { it.recycle() }
            }
        } catch (_: Exception) {
            SafeLogger.w(TAG, "Node inspection failed during domain extraction")
            return null
        } finally {
            source.recycle()
        }
    }

    /**
     * Pure-Kotlin sanitiser converting transient URL-bar text into a validated,
     * normalised lowercase domain/host.
     *
     * Rules:
     * - Rejects null, blank, overly long, control-char, or whitespace-containing input.
     * - Rejects known URL-bar placeholders and browser-internal/non-HTTP(S) schemes.
     * - Strips userinfo (`user:pass@`), port (`:443`), path (`/...`), query (`?...`),
     *   and fragment (`#...`).
     * - Converts IDNs to lowercase punycode ASCII via [java.net.IDN.toASCII].
     * - Rejects loopback/unspecified addresses (`localhost`, `127.0.0.0/8`, `0.0.0.0`,
     *   bracketed IPv6 literals) and single-label hostnames.
     * - Validates dotted-quad IPv4 octets (`0..255`).
     * - Strips a single leading non-meaningful prefix (`www.`, `m.`, `mobile.`, `amp.`)
     *   only when at least 3 labels remain (so short domains like `m.me` stay intact).
     */
    fun sanitizeDomain(rawUrlText: String?): String? {
        if (rawUrlText.isNullOrBlank()) return null
        if (rawUrlText.length > MAX_INPUT_LENGTH) return null

        val trimmed = rawUrlText.trim()
        if (trimmed.isEmpty()) return null

        // Reject whitespace or control characters (filters search queries and injected controls).
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) return null

        val lowerInput = trimmed.lowercase(Locale.ROOT)

        // Reject URL-bar placeholder strings.
        if (lowerInput in PLACEHOLDER_TEXTS) return null

        // Reject relative/query/fragment-only inputs.
        if (lowerInput.startsWith("/") || lowerInput.startsWith("?") || lowerInput.startsWith("#")) {
            return null
        }

        // Reject known browser-internal and non-web schemes.
        if (REJECTED_SCHEME_PREFIXES.any { lowerInput.startsWith(it) }) return null

        // If an explicit scheme is present, allow only http or https.
        val schemeIndex = trimmed.indexOf("://")
        val withoutScheme = if (schemeIndex >= 0) {
            val scheme = trimmed.substring(0, schemeIndex).lowercase(Locale.ROOT)
            if (scheme != "http" && scheme != "https") return null
            trimmed.substring(schemeIndex + 3)
        } else {
            // Without an explicit http(s):// scheme, allow only "host:port"
            // (with optional path/query/fragment). This rejects colon-prefixed
            // non-web URIs such as sip:user@example.com or xmpp:user@jabber.org,
            // while valid http(s)://user:pass@host URLs remain accepted above.
            val firstColon = trimmed.indexOf(':')
            if (firstColon >= 0) {
                val afterColon = trimmed.substring(firstColon + 1)
                val portSegment = afterColon.takeWhile { it != '/' && it != '?' && it != '#' }
                val looksLikeHostPort = portSegment.isNotEmpty() && portSegment.all { it.isDigit() }
                if (!looksLikeHostPort) return null
            }
            trimmed
        }

        if (withoutScheme.isEmpty()) return null

        // Extract raw authority (everything before '/', '?', or '#').
        val rawAuthority = withoutScheme
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore('\\')
            .trim()

        if (rawAuthority.isEmpty()) return null

        // Remove userinfo if present (use last '@' to handle unusual inputs safely).
        val hostAndPort = rawAuthority.substringAfterLast('@')
        if (hostAndPort.isEmpty()) return null

        // Reject IPv6 bracketed literals (e.g. [::1], [2001:db8::1]:8080) as non-domain.
        if (hostAndPort.startsWith("[") || hostAndPort.contains("]")) return null

        // Parse via java.net.URI when ASCII-clean to cross-check authority; fallback to port split.
        val rawHost = extractHostWithoutPort(hostAndPort) ?: return null
        val trimmedHost = rawHost.trimEnd('.')
        if (trimmedHost.isEmpty()) return null

        // Convert IDN / Unicode hostnames to ASCII punycode (lowercase).
        val asciiHost = try {
            IDN.toASCII(trimmedHost, IDN.USE_STD3_ASCII_RULES)
                .lowercase(Locale.ROOT)
                .trimEnd('.')
        } catch (_: IllegalArgumentException) {
            return null
        }

        if (asciiHost.isEmpty() || asciiHost.length > MAX_HOSTNAME_LENGTH) return null
        if (asciiHost.startsWith('.') || asciiHost.contains("..")) return null

        // Reject loopback / local development hosts.
        if (asciiHost == "localhost" || asciiHost.endsWith(".localhost")) return null

        // Explicit IPv4 handling (private LAN IPs remain intentionally allowed).
        if (IPV4_CANDIDATE_REGEX.matches(asciiHost)) {
            return validateIpv4(asciiHost)
        }

        // Validate DNS hostname labels.
        val labels = asciiHost.split('.')
        if (labels.size < 2) return null

        for (label in labels) {
            if (label.isEmpty() || label.length > MAX_LABEL_LENGTH) return null
            if (!ASCII_LABEL_REGEX.matches(label)) return null
        }

        val tld = labels.last()
        if (NUMERIC_ONLY_REGEX.matches(tld)) return null
        if (!ALPHA_TLD_REGEX.matches(tld) && !PUNYCODE_TLD_REGEX.matches(tld)) return null

        return stripCommonPrefix(asciiHost)
    }

    /**
     * Strip a single leading common prefix (`www.`, `m.`, `mobile.`, `amp.`) when
     * doing so preserves at least 2 domain labels (so short hosts like `m.me` or
     * `www.co` are not mangled).
     */
    fun stripCommonPrefix(lowercaseHost: String): String {
        val labels = lowercaseHost.split('.')
        if (labels.size < 3) return lowercaseHost

        for (prefix in COMMON_PREFIXES_TO_STRIP) {
            if (lowercaseHost.startsWith(prefix)) {
                val candidate = lowercaseHost.removePrefix(prefix)
                if (candidate.contains('.')) {
                    return candidate
                }
            }
        }
        return lowercaseHost
    }

    private fun extractHostWithoutPort(hostAndPort: String): String? {
        // Attempt URI parsing for standard ASCII authorities.
        try {
            val uri = URI("https://$hostAndPort")
            val uriHost = uri.host
            if (!uriHost.isNullOrBlank()) {
                if (uri.port != -1 && uri.port !in 1..65535) return null
                return uriHost
            }
        } catch (_: Exception) {
            // Fall through for IDN/Unicode hostnames where java.net.URI may return null.
        }

        val colonCount = hostAndPort.count { it == ':' }
        return when (colonCount) {
            0 -> hostAndPort
            1 -> {
                val hostPart = hostAndPort.substringBefore(':')
                val portPart = hostAndPort.substringAfter(':')
                val portNum = portPart.toIntOrNull()
                if (portPart.isEmpty() || portNum == null || portNum !in 1..65535) return null
                hostPart
            }
            else -> null // Multiple colons outside brackets are malformed.
        }
    }

    private fun validateIpv4(candidate: String): String? {
        val octets = candidate.split('.').map { it.toIntOrNull() ?: return null }
        if (octets.size != 4 || octets.any { it !in 0..255 }) return null

        // Reject loopback (127.0.0.0/8) and unspecified (0.0.0.0).
        if (octets[0] == 127) return null
        if (octets.all { it == 0 }) return null

        return octets.joinToString(".")
    }
}
