package com.digitalsafety.app.tracking

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// --- Data models ---

data class AppPermissionInfo(
    val packageName: String,
    val appName: String,
    val categoryId: String,
    val sensitivePermissions: List<SensitivePermissionInfo>,
    val exposureLevel: ExposureLevel,
    val isSystemApp: Boolean
)

data class SensitivePermissionInfo(
    val permission: SensitivePermission,
    val isGranted: Boolean
)

enum class ExposureLevel(val displayName: String, val weight: Int) {
    LOW("Low", 1),
    MODERATE("Moderate", 2),
    HIGH("High", 3)
}

/**
 * Human-readable sensitive permission categories.
 * Maps Android permission strings to user-understandable names.
 */
enum class SensitivePermission(
    val displayName: String,
    val description: String,
    val androidPermissions: List<String>
) {
    LOCATION(
        "Location",
        "Allows the app to access your device location when permission is granted.",
        listOf(
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION"
        )
    ),
    BACKGROUND_LOCATION(
        "Background Location",
        "Allows the app to access your location even when you're not using it.",
        listOf("android.permission.ACCESS_BACKGROUND_LOCATION")
    ),
    CAMERA(
        "Camera",
        "Allows the app to take photos and record video using your camera.",
        listOf("android.permission.CAMERA")
    ),
    MICROPHONE(
        "Microphone",
        "Allows the app to record audio using your device microphone.",
        listOf("android.permission.RECORD_AUDIO")
    ),
    CONTACTS(
        "Contacts",
        "Allows the app to read your contact list and address book.",
        listOf(
            "android.permission.READ_CONTACTS",
            "android.permission.WRITE_CONTACTS"
        )
    ),
    PHONE(
        "Phone",
        "Allows the app to access phone state, make calls, or read call logs.",
        listOf(
            "android.permission.READ_PHONE_STATE",
            "android.permission.CALL_PHONE",
            "android.permission.READ_CALL_LOG"
        )
    ),
    SMS(
        "SMS",
        "Allows the app to read, send, or receive text messages.",
        listOf(
            "android.permission.READ_SMS",
            "android.permission.SEND_SMS",
            "android.permission.RECEIVE_SMS"
        )
    ),
    CALENDAR(
        "Calendar",
        "Allows the app to read or modify your calendar events.",
        listOf(
            "android.permission.READ_CALENDAR",
            "android.permission.WRITE_CALENDAR"
        )
    ),
    STORAGE(
        "Photos & Media",
        "Allows the app to access photos, media, and files on your device.",
        listOf(
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.WRITE_EXTERNAL_STORAGE",
            "android.permission.READ_MEDIA_IMAGES",
            "android.permission.READ_MEDIA_VIDEO",
            "android.permission.READ_MEDIA_AUDIO"
        )
    ),
    BODY_SENSORS(
        "Body Sensors",
        "Allows the app to access data from body sensors like heart rate monitors.",
        listOf("android.permission.BODY_SENSORS")
    )
}

/**
 * Analyzes installed applications for sensitive permission usage.
 *
 * Uses PackageManager to inspect requested and granted permissions.
 * Runs off the main thread. Does NOT modify any app — read-only analysis.
 *
 * Filtering approach:
 * - Includes apps with a launcher intent (user-visible apps)
 * - Includes system apps that were updated from Play Store
 * - Excludes pure framework/helper packages (no launcher entry)
 * - Always includes apps we've already tracked in usage data
 */
class PermissionAnalyzer(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager
    private val categoryResolver: CategoryResolver by lazy { CategoryResolver(context) }

    /**
     * Analyze all user-facing installed apps for sensitive permissions.
     * Returns list sorted by exposure level (HIGH first).
     */
    suspend fun analyzeInstalledApps(): List<AppPermissionInfo> = withContext(Dispatchers.IO) {
        val launchablePackages = getLaunchablePackages()

        launchablePackages.mapNotNull { packageName ->
            try {
                analyzeApp(packageName)
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }.sortedByDescending { it.exposureLevel.weight }
    }

    /**
     * Get packages that have a launcher intent — these are user-visible apps.
     */
    private fun getLaunchablePackages(): Set<String> {
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = packageManager.queryIntentActivities(mainIntent, 0)
        return resolveInfos.map { it.activityInfo.packageName }
            .filter { it != context.packageName } // Exclude ourselves
            .toSet()
    }

    /**
     * Analyze a single app's sensitive permissions.
     */
    private fun analyzeApp(packageName: String): AppPermissionInfo {
        @Suppress("DEPRECATION")
        val packageInfo = packageManager.getPackageInfo(
            packageName,
            PackageManager.GET_PERMISSIONS
        )
        val appInfo = packageManager.getApplicationInfo(packageName, 0)
        val appName = packageManager.getApplicationLabel(appInfo).toString()
        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0

        val sensitivePerms = detectSensitivePermissions(packageInfo)
        val grantedCount = sensitivePerms.count { it.isGranted }

        val exposure = when {
            grantedCount >= 3 -> ExposureLevel.HIGH
            grantedCount >= 1 -> ExposureLevel.MODERATE
            else -> ExposureLevel.LOW
        }

        return AppPermissionInfo(
            packageName = packageName,
            appName = appName,
            categoryId = categoryResolver.resolveCategory(packageName),
            sensitivePermissions = sensitivePerms,
            exposureLevel = exposure,
            isSystemApp = isSystem
        )
    }

    /**
     * Detect which sensitive permissions an app requests and whether they're granted.
     */
    private fun detectSensitivePermissions(packageInfo: PackageInfo): List<SensitivePermissionInfo> {
        val requestedPermissions = packageInfo.requestedPermissions ?: return emptyList()
        val permissionFlags = packageInfo.requestedPermissionsFlags ?: return emptyList()

        val result = mutableListOf<SensitivePermissionInfo>()

        for (sensitiveType in SensitivePermission.entries) {
            // Check if ANY of this type's Android permissions are requested
            var isRequested = false
            var isGranted = false

            for ((index, perm) in requestedPermissions.withIndex()) {
                if (perm in sensitiveType.androidPermissions) {
                    isRequested = true
                    if (index < permissionFlags.size &&
                        (permissionFlags[index] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
                    ) {
                        isGranted = true
                    }
                }
            }

            if (isRequested) {
                result.add(SensitivePermissionInfo(sensitiveType, isGranted))
            }
        }

        return result
    }

    /**
     * Get the intent to open an app's system settings page.
     * Works on all Android versions — opens "App Info" where user can review permissions.
     */
    fun getAppSettingsIntent(packageName: String): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
