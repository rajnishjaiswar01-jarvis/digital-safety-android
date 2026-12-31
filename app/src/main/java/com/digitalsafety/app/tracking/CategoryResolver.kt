package com.digitalsafety.app.tracking

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build

/**
 * Resolves app package names to human-readable categories.
 *
 * Strategy (in priority order):
 * 1. Check our curated map of well-known packages
 * 2. Fall back to Android's ApplicationInfo.category (API 26+)
 * 3. Default to "other"
 *
 * The curated map covers the most popular apps in India/global markets
 * to handle the ~60% of apps where ApplicationInfo.category returns UNDEFINED.
 */
class CategoryResolver(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager

    /**
     * Resolve the category ID for a given package name.
     */
    fun resolveCategory(packageName: String): String {
        // 1. Check curated map first
        CURATED_CATEGORIES[packageName]?.let { return it }

        // 2. Try system category
        try {
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            val systemCategory = mapSystemCategory(appInfo.category)
            if (systemCategory != "other") return systemCategory
        } catch (_: PackageManager.NameNotFoundException) {
            // App not installed — fall through
        }

        // 3. Default
        return "other"
    }

    /**
     * Get the user-visible app name for a package.
     */
    fun getAppName(packageName: String): String {
        return try {
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            // Extract a readable name from the package name
            packageName.substringAfterLast(".")
                .replaceFirstChar { it.uppercase() }
        }
    }

    /**
     * Check if a package is a user-visible app (not a system framework).
     */
    fun isUserApp(packageName: String): Boolean {
        return try {
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            // Include apps that are either non-system or have been updated
            (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0 ||
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0 ||
                    packageName in ALWAYS_TRACK_PACKAGES
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    /**
     * Map Android's integer category to our category ID.
     */
    private fun mapSystemCategory(category: Int): String {
        return when (category) {
            ApplicationInfo.CATEGORY_SOCIAL -> "social_media"
            ApplicationInfo.CATEGORY_VIDEO,
            ApplicationInfo.CATEGORY_AUDIO,
            ApplicationInfo.CATEGORY_IMAGE -> "entertainment"
            ApplicationInfo.CATEGORY_GAME -> "gaming"
            ApplicationInfo.CATEGORY_NEWS -> "browsing"
            ApplicationInfo.CATEGORY_MAPS,
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> "productivity"
            else -> "other"
        }
    }

    companion object {
        /**
         * Curated mapping of popular package names to categories.
         *
         * This covers the most common apps to compensate for unreliable
         * ApplicationInfo.category values. Can be extended over time.
         */
        private val CURATED_CATEGORIES = mapOf(
            // --- Social Media ---
            "com.instagram.android" to "social_media",
            "com.facebook.katana" to "social_media",
            "com.facebook.lite" to "social_media",
            "com.twitter.android" to "social_media",
            "com.twitter.android.lite" to "social_media",
            "com.zhiliaoapp.musically" to "social_media",  // TikTok
            "com.ss.android.ugc.trill" to "social_media",  // TikTok (alt)
            "com.snapchat.android" to "social_media",
            "com.reddit.frontpage" to "social_media",
            "com.linkedin.android" to "social_media",
            "com.pinterest" to "social_media",
            "in.mohalla.sharechat" to "social_media",
            "com.kustomer.kik" to "social_media",
            "com.tumblr" to "social_media",
            "com.discord" to "social_media",
            "org.telegram.messenger" to "social_media",

            // --- Entertainment ---
            "com.google.android.youtube" to "entertainment",
            "com.google.android.apps.youtube.music" to "entertainment",
            "com.netflix.mediaclient" to "entertainment",
            "com.amazon.avod.thirdpartyclient" to "entertainment",  // Prime Video
            "in.startv.hotstar" to "entertainment",  // Disney+ Hotstar
            "com.spotify.music" to "entertainment",
            "com.apple.android.music" to "entertainment",
            "com.gaana" to "entertainment",
            "com.jio.media.jiobeats" to "entertainment",  // JioSaavn
            "tv.twitch.android.app" to "entertainment",
            "com.mxtech.videoplayer.ad" to "entertainment",  // MX Player
            "com.mxtech.videoplayer.pro" to "entertainment",
            "com.voot.android" to "entertainment",
            "com.sonyliv" to "entertainment",
            "com.zee5.hibuv" to "entertainment",

            // --- Communication ---
            "com.whatsapp" to "communication",
            "com.whatsapp.w4b" to "communication",  // WhatsApp Business
            "com.google.android.gm" to "communication",  // Gmail
            "com.microsoft.office.outlook" to "communication",
            "com.google.android.apps.messaging" to "communication",  // Messages
            "com.samsung.android.messaging" to "communication",
            "com.google.android.dialer" to "communication",  // Phone
            "com.samsung.android.dialer" to "communication",
            "com.google.android.apps.tachyon" to "communication",  // Google Meet
            "us.zoom.videomeetings" to "communication",
            "com.Slack" to "communication",
            "com.skype.raider" to "communication",
            "com.viber.voip" to "communication",
            "com.google.android.apps.dynamite" to "communication",  // Google Chat

            // --- Education ---
            "com.google.android.apps.classroom" to "education",
            "com.duolingo" to "education",
            "org.khanacademy.android" to "education",
            "com.byjus.thelearningapp" to "education",
            "com.vedantu" to "education",
            "com.unacademy.unacademyapp" to "education",
            "co.minda" to "education",
            "com.meritnation.app" to "education",

            // --- Productivity ---
            "com.google.android.apps.docs" to "productivity",
            "com.google.android.apps.docs.editors.docs" to "productivity",
            "com.google.android.apps.docs.editors.sheets" to "productivity",
            "com.google.android.apps.docs.editors.slides" to "productivity",
            "com.google.android.calendar" to "productivity",
            "com.google.android.keep" to "productivity",  // Google Keep
            "com.microsoft.office.word" to "productivity",
            "com.microsoft.office.excel" to "productivity",
            "com.microsoft.office.powerpoint" to "productivity",
            "com.microsoft.teams" to "productivity",
            "com.notion.android" to "productivity",
            "com.todoist" to "productivity",
            "com.google.android.apps.tasks" to "productivity",  // Google Tasks
            "com.google.android.deskclock" to "utilities",
            "com.google.android.calculator" to "utilities",
            "com.android.calculator2" to "utilities",
            "com.google.android.apps.nbu.files" to "utilities",  // Files by Google

            // --- Browsing ---
            "com.android.chrome" to "browsing",
            "org.mozilla.firefox" to "browsing",
            "com.opera.browser" to "browsing",
            "com.opera.mini.native" to "browsing",
            "com.brave.browser" to "browsing",
            "com.microsoft.emmx" to "browsing",  // Edge
            "com.UCMobile.intl" to "browsing",  // UC Browser
            "com.sec.android.app.sbrowser" to "browsing",  // Samsung Internet
            "com.duckduckgo.mobile.android" to "browsing",
            "mark.via.gp" to "browsing",  // Via Browser

            // --- Gaming ---
            "com.supercell.clashofclans" to "gaming",
            "com.supercell.clashroyale" to "gaming",
            "com.activision.callofduty.shooter" to "gaming",
            "com.tencent.ig" to "gaming",  // PUBG/BGMI
            "com.dts.freefireth" to "gaming",  // Free Fire
            "com.mojang.minecraftpe" to "gaming",
            "com.kiloo.subwaysurf" to "gaming",
            "com.king.candycrushsaga" to "gaming",
            "com.innersloth.spacemafia" to "gaming",  // Among Us
            "com.roblox.client" to "gaming",

            // --- Shopping/Finance (mapped to "other" for now) ---
            "com.amazon.mShop.android.shopping" to "other",
            "com.flipkart.android" to "other",
            "club.meesho" to "other",
            "net.one97.paytm" to "other",
            "com.phonepe.app" to "other",
            "com.google.android.apps.nbu.paisa.user" to "other",  // Google Pay
        )

        /** System apps that users typically want to track (browsers, camera, etc.) */
        private val ALWAYS_TRACK_PACKAGES = setOf(
            "com.android.chrome",
            "com.google.android.youtube",
            "com.google.android.gm",
            "com.google.android.apps.photos",
            "com.google.android.apps.maps",
            "com.google.android.dialer",
            "com.google.android.apps.messaging",
            "com.google.android.calendar",
            "com.google.android.deskclock",
            "com.google.android.camera",
            "com.sec.android.app.sbrowser",  // Samsung Internet
        )
    }
}
