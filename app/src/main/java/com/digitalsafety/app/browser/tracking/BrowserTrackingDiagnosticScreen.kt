package com.digitalsafety.app.browser.tracking

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.digitalsafety.app.DigitalSafetyApp

/**
 * Production-safe status and diagnostics screen for optional browser domain tracking.
 *
 * Displays only sanitised status information:
 * - OS Accessibility enabled/disabled
 * - In-app tracking enabled/paused and explicit consent status
 * - Service connected/disconnected state (observed from service lifecycle)
 * - Non-sensitive event counter
 * - General error category (never exception messages)
 *
 * Does NOT display raw URLs, visited domains, package-transition history, or
 * raw Accessibility event payloads.
 */
@Composable
fun BrowserTrackingDiagnosticScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember(context) {
        (context.applicationContext as? DigitalSafetyApp)?.container?.browserTrackingPreferences
            ?: BrowserTrackingPreferences(context)
    }

    val isServiceConnected by BrowserTrackingService.isServiceConnected.collectAsState()
    val eventCount by BrowserTrackingService.eventCount.collectAsState()
    val lastErrorCategory by BrowserTrackingService.lastErrorCategory.collectAsState()

    var osAccessibilityEnabled by remember {
        mutableStateOf(BrowserTrackingPreferences.isOsAccessibilityEnabled(context))
    }
    var consentAcknowledged by remember { mutableStateOf(prefs.isConsentAcknowledged()) }
    var trackingEnabled by remember { mutableStateOf(prefs.isTrackingEnabled()) }
    var showDisclosureDialog by remember { mutableStateOf(false) }
    var openSettingsAfterAcknowledge by remember { mutableStateOf(false) }

    // Refresh OS Accessibility and preference state whenever returning to this screen.
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                osAccessibilityEnabled = BrowserTrackingPreferences.isOsAccessibilityEnabled(context)
                consentAcknowledged = prefs.isConsentAcknowledged()
                trackingEnabled = prefs.isTrackingEnabled()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isActivelyTracking = osAccessibilityEnabled && consentAcknowledged && trackingEnabled

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                "Browser Tracking Status",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Sanitised diagnostic status for optional domain tracking. " +
                    "No URLs, visited domains, or raw event payloads are displayed here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            StatusSummaryCard(
                osAccessibilityEnabled = osAccessibilityEnabled,
                consentAcknowledged = consentAcknowledged,
                trackingEnabled = trackingEnabled,
                isServiceConnected = isServiceConnected,
                eventCount = eventCount,
                lastErrorCategory = lastErrorCategory,
                onToggleTracking = { enable ->
                    if (enable) {
                        if (prefs.isConsentAcknowledged()) {
                            prefs.setTrackingEnabled(true)
                            trackingEnabled = true
                        } else {
                            openSettingsAfterAcknowledge = false
                            showDisclosureDialog = true
                        }
                    } else {
                        prefs.setTrackingEnabled(false)
                        trackingEnabled = false
                        BrowserTrackingService.clearActiveSessionState(resetEventCount = false)
                    }
                },
                onOpenAccessibilityClick = {
                    openSettingsAfterAcknowledge = true
                    showDisclosureDialog = true
                }
            )
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "How Tracking Works",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "• Event processing runs only when BOTH Android Accessibility access " +
                            "and the in-app tracking toggle are enabled.\n" +
                            "• Existing Accessibility permission alone does not enable tracking " +
                            "until you acknowledge the disclosure.\n" +
                            "• Configured browsers: ${BrowserUrlExtractor.supportedPackages().size}.\n" +
                            "• Browser UI changes can affect domain detection accuracy.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                RestrictedSettingsHelpCard()
            }
        }

        item {
            Text(
                if (isActivelyTracking) {
                    "You can pause tracking above or disable Accessibility access in Android Settings at any time."
                } else {
                    "Browser domain tracking is not currently processing events."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item { Spacer(modifier = Modifier.height(32.dp)) }
    }

    if (showDisclosureDialog) {
        BrowserTrackingDisclosureDialog(
            alreadyAcknowledged = consentAcknowledged,
            openSettingsOnConfirm = openSettingsAfterAcknowledge,
            onDismiss = { showDisclosureDialog = false },
            onConfirm = {
                // Separate acknowledgement from tracking activation: never
                // flip trackingEnabled ON automatically.
                if (!consentAcknowledged) {
                    prefs.acknowledgeConsent()
                    consentAcknowledged = true
                }
                val shouldOpenSettings = openSettingsAfterAcknowledge
                showDisclosureDialog = false
                if (shouldOpenSettings) {
                    openAccessibilitySettings(context)
                }
            }
        )
    }
}

@Composable
private fun StatusSummaryCard(
    osAccessibilityEnabled: Boolean,
    consentAcknowledged: Boolean,
    trackingEnabled: Boolean,
    isServiceConnected: Boolean,
    eventCount: Long,
    lastErrorCategory: DiagnosticErrorCategory,
    onToggleTracking: (Boolean) -> Unit,
    onOpenAccessibilityClick: () -> Unit
) {
    val active = osAccessibilityEnabled && consentAcknowledged && trackingEnabled

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (active) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (active) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = if (active) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        active && isServiceConnected -> "Tracking Active"
                        active -> "Enabled (waiting for service)"
                        osAccessibilityEnabled && !trackingEnabled -> "Tracking Paused"
                        else -> "Accessibility Disabled"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            StatusRow(
                label = "Android Accessibility",
                value = if (osAccessibilityEnabled) "Enabled" else "Disabled"
            )
            StatusRow(
                label = "In-app consent",
                value = if (consentAcknowledged) "Acknowledged" else "Not acknowledged"
            )
            StatusRow(
                label = "In-app tracking",
                value = if (trackingEnabled) "Enabled" else "Paused"
            )
            StatusRow(
                label = "Service connection",
                value = if (isServiceConnected) "Connected" else "Not connected"
            )
            StatusRow(
                label = "Accessibility events received",
                value = eventCount.toString()
            )
            Text(
                "Counts general Android Accessibility events while tracking is enabled " +
                    "(including non-browser apps and system windows), not website visits.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                modifier = Modifier.padding(bottom = 4.dp)
            )
            StatusRow(
                label = "Last error category",
                value = lastErrorCategory.label
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Browser Domain Tracking",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "Pause stops processing and clears active session state.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = trackingEnabled && consentAcknowledged,
                    onCheckedChange = onToggleTracking
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onOpenAccessibilityClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    if (osAccessibilityEnabled) {
                        "Review Disclosure & Manage Access"
                    } else {
                        "Review Disclosure & Enable Access"
                    }
                )
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun RestrictedSettingsHelpCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "Android 13+ Restricted Settings",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "If this app was installed outside an app store, Android may grey out " +
                    "the Accessibility toggle as a \"Restricted setting\". To allow it:\n" +
                    "1. Open Settings → Apps → Digital Safety\n" +
                    "2. Tap the menu (⋮) in the top-right corner\n" +
                    "3. Select \"Allow restricted settings\"\n" +
                    "4. Return to Accessibility Settings and enable Digital Safety.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Prominent disclosure dialog shown before acknowledging Accessibility consent
 * or opening Android Accessibility Settings.
 *
 * Confirming this dialog never automatically enables in-app tracking.
 */
@Composable
fun BrowserTrackingDisclosureDialog(
    alreadyAcknowledged: Boolean = false,
    openSettingsOnConfirm: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val confirmLabel = when {
        alreadyAcknowledged && openSettingsOnConfirm -> "Open Settings"
        openSettingsOnConfirm -> "Acknowledge & Open Settings"
        else -> "Acknowledge"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Optional Accessibility Access") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "What Android Accessibility can expose:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Enabling an Accessibility Service grants Android-level visibility " +
                        "into window transitions and UI text shown on screen.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "What Digital Safety actually reads and stores:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Only when both this setting and the in-app toggle are enabled, " +
                        "Digital Safety checks the address bar of supported browsers " +
                        "(Chrome, Edge, Samsung Internet, Opera) and stores only the " +
                        "normalised website domain, browser identifier, start/end times, " +
                        "and duration in the local app database. Full URLs, paths, query " +
                        "strings, passwords, form inputs, and page content are not stored.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    if (alreadyAcknowledged) {
                        "Your current in-app tracking ON/OFF preference will be preserved."
                    } else {
                        "Acknowledging this disclosure does not turn tracking ON automatically. " +
                            "Use the in-app toggle when you are ready to enable tracking."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "This feature is completely optional. Core app usage tracking works " +
                        "without it. Standard Android cloud backups are disabled for this app, " +
                        "though OEM-specific device transfer tools may behave differently.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Text(
                        "Android 13+ note: If the toggle is greyed out as a restricted " +
                            "setting for a sideloaded APK, open Settings → Apps → Digital " +
                            "Safety → ⋮ → Allow restricted settings first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

fun openAccessibilitySettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        // Device does not expose Accessibility Settings via this intent.
    }
}
