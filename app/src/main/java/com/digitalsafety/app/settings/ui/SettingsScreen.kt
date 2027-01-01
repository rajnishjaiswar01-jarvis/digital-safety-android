package com.digitalsafety.app.settings.ui

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.digitalsafety.app.DigitalSafetyApp
import com.digitalsafety.app.browser.tracking.BrowserTrackingDisclosureDialog
import com.digitalsafety.app.browser.tracking.BrowserTrackingPreferences
import com.digitalsafety.app.browser.tracking.BrowserTrackingService
import com.digitalsafety.app.browser.tracking.openAccessibilitySettings
import com.digitalsafety.app.core.database.entities.AppInfoEntity
import com.digitalsafety.app.core.database.entities.DailyUsageEntity
import com.digitalsafety.app.core.database.entities.WellbeingGoalEntity
import com.digitalsafety.app.core.theme.ScoreExcellent
import com.digitalsafety.app.core.theme.ScoreFair
import com.digitalsafety.app.core.theme.ScoreGood
import com.digitalsafety.app.core.theme.ScorePoor
import com.digitalsafety.app.core.ui.loadAppIcon
import com.digitalsafety.app.core.util.TimeUtils
import com.digitalsafety.app.wellbeing.AppLimitUiState
import com.digitalsafety.app.wellbeing.LimitStatus
import com.digitalsafety.app.wellbeing.ScoreFactor
import com.digitalsafety.app.wellbeing.WellbeingUiState
import com.digitalsafety.app.wellbeing.WellbeingViewModel

/**
 * Settings screen with Digital Wellbeing goals and per-app limits management.
 *
 * Replaces the previous Day-5 placeholder.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateToBrowserDiagnostics: () -> Unit = {},
    wellbeingViewModel: WellbeingViewModel = viewModel()
) {
    val scoreState by wellbeingViewModel.scoreState.collectAsState()
    val dailyGoal by wellbeingViewModel.dailyGoal.collectAsState()
    val appLimitStatuses by wellbeingViewModel.appLimitStatuses.collectAsState()
    val allApps by wellbeingViewModel.allApps.collectAsState()
    val todayUsage by wellbeingViewModel.todayUsage.collectAsState()
    val context = LocalContext.current

    var showAppLimitDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ── Daily Screen Time Goal ──────────────────────
            item {
                DailyGoalCard(
                    currentGoalMs = dailyGoal?.limitMs ?: WellbeingGoalEntity.DEFAULT_DAILY_GOAL_MS,
                    onGoalChanged = { hours, minutes ->
                        wellbeingViewModel.setDailyGoal(hours, minutes)
                    }
                )
            }

            // ── Wellbeing Score Breakdown ────────────────────
            if (scoreState.isLoaded && scoreState.score >= 0) {
                item {
                    ScoreBreakdownCard(state = scoreState)
                }
            }

            // ── Per-App Limits ───────────────────────────────
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Per-App Limits",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(onClick = { showAppLimitDialog = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "Add app limit")
                    }
                }
            }

            if (appLimitStatuses.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                    ) {
                        Text(
                            "No per-app limits set. Tap + to add one.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            items(appLimitStatuses, key = { it.packageName }) { limitState ->
                AppLimitItem(
                    state = limitState,
                    context = context,
                    onRemove = { wellbeingViewModel.removeAppLimit(limitState.packageName) }
                )
            }

            // ── Browser Activity ────────────────────────────
            item {
                Spacer(modifier = Modifier.height(8.dp))
                BrowserActivitySettingsCard(
                    context = context,
                    onViewDiagnostics = onNavigateToBrowserDiagnostics
                )
            }

            // ── Disclaimer ──────────────────────────────────
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Digital Wellbeing Score is an educational awareness tool. " +
                            "It is not a medical, psychological, or cybersecurity assessment.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    // ── Add App Limit Dialog ────────────────────────────
    if (showAppLimitDialog) {
        AddAppLimitDialog(
            allApps = allApps,
            todayUsage = todayUsage,
            existingLimits = appLimitStatuses.map { it.packageName }.toSet(),
            context = context,
            onDismiss = { showAppLimitDialog = false },
            onSetLimit = { pkg, limitMs ->
                wellbeingViewModel.setAppLimit(pkg, limitMs)
                showAppLimitDialog = false
            }
        )
    }
}

// ─── Daily Goal Card ─────────────────────────────────────────

@Composable
private fun DailyGoalCard(
    currentGoalMs: Long,
    onGoalChanged: (hours: Int, minutes: Int) -> Unit
) {
    val currentHoursFloat = currentGoalMs / (60f * 60 * 1000)
    // Slider range: 1.0h to 12.0h in 0.5h steps
    var sliderValue by remember(currentGoalMs) { mutableFloatStateOf(currentHoursFloat) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Daily Screen Time Goal",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Display current goal
            val displayHours = sliderValue.toInt()
            val displayMinutes = ((sliderValue - displayHours) * 60).toInt()
            Text(
                buildString {
                    append("${displayHours}h")
                    if (displayMinutes > 0) append(" ${displayMinutes}m")
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )

            Spacer(modifier = Modifier.height(8.dp))

            Slider(
                value = sliderValue,
                onValueChange = { newVal ->
                    // Snap to 0.5h increments
                    sliderValue = (newVal * 2).toInt() / 2f
                },
                onValueChangeFinished = {
                    val h = sliderValue.toInt()
                    val m = ((sliderValue - h) * 60).toInt()
                    onGoalChanged(h, m)
                },
                valueRange = 1f..12f,
                steps = 21, // (12 - 1) * 2 - 1 = 21 steps for 0.5h increments
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("1h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f))
                Text("12h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f))
            }
        }
    }
}

// ─── Score Breakdown Card ────────────────────────────────────

@Composable
private fun ScoreBreakdownCard(state: WellbeingUiState) {
    val scoreColor = when {
        state.score >= 80 -> ScoreExcellent
        state.score >= 60 -> ScoreGood
        state.score >= 40 -> ScoreFair
        else -> ScorePoor
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = scoreColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Wellbeing Score Breakdown",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    "${state.score}/100",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = scoreColor
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            state.factors.forEach { factor ->
                FactorRow(factor = factor)
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun FactorRow(factor: ScoreFactor) {
    val progress = factor.contribution.toFloat() / factor.maxContribution
    val barColor = when {
        progress >= 0.75f -> ScoreExcellent
        progress >= 0.5f -> ScoreGood
        progress >= 0.25f -> ScoreFair
        else -> ScorePoor
    }

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                factor.name,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
            Text(
                "${factor.contribution}/${factor.maxContribution}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = barColor
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = barColor,
            trackColor = barColor.copy(alpha = 0.15f),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            factor.explanation,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ─── Per-App Limit Item ──────────────────────────────────────

@Composable
private fun AppLimitItem(
    state: AppLimitUiState,
    context: Context,
    onRemove: () -> Unit
) {
    val icon = remember(state.packageName) { loadAppIcon(context, state.packageName) }
    val statusColor = when (state.status) {
        LimitStatus.WITHIN -> ScoreExcellent
        LimitStatus.NEAR -> ScoreFair
        LimitStatus.EXCEEDED -> ScorePoor
        LimitStatus.NO_LIMIT -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val usageProgress = if (state.limitMs > 0) {
        (state.usedMs.toFloat() / state.limitMs).coerceIn(0f, 1f)
    } else 0f

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // App icon
            if (icon != null) {
                Image(
                    bitmap = icon,
                    contentDescription = state.appName,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        state.appName.take(1).uppercase(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        state.appName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        state.status.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    "${TimeUtils.formatDuration(state.usedMs)} / ${TimeUtils.formatDuration(state.limitMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { usageProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = statusColor,
                    trackColor = statusColor.copy(alpha = 0.15f),
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "Remove limit",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

// ─── Add App Limit Dialog ────────────────────────────────────

@Composable
private fun AddAppLimitDialog(
    allApps: List<AppInfoEntity>,
    todayUsage: List<DailyUsageEntity>,
    existingLimits: Set<String>,
    context: Context,
    onDismiss: () -> Unit,
    onSetLimit: (packageName: String, limitMs: Long) -> Unit
) {
    // Only show installed apps that don't already have a limit
    val availableApps = remember(allApps, existingLimits) {
        allApps.filter { it.isInstalled && it.packageName !in existingLimits }
            .sortedBy { it.appName }
    }

    var selectedApp by remember { mutableStateOf<AppInfoEntity?>(null) }
    var limitHours by remember { mutableStateOf(0) }
    var limitMinutes by remember { mutableStateOf(30) }

    val totalMinutes = limitHours * 60 + limitMinutes
    val isValid = totalMinutes >= 1 && totalMinutes <= 12 * 60

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (selectedApp == null) "Select App" else "Set Limit",
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            if (selectedApp == null) {
                // App selection list
                if (availableApps.isEmpty()) {
                    Text(
                        "No more apps to limit.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(availableApps, key = { it.packageName }) { app ->
                            val appIcon = remember(app.packageName) {
                                loadAppIcon(context, app.packageName)
                            }
                            val usageMs = todayUsage
                                .find { it.packageName == app.packageName }
                                ?.totalDurationMs ?: 0L

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { selectedApp = app }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (appIcon != null) {
                                    Image(
                                        bitmap = appIcon,
                                        contentDescription = app.appName,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            app.appName.take(1).uppercase(),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        app.appName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (usageMs > 0) {
                                        Text(
                                            "Today: ${TimeUtils.formatDuration(usageMs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Limit configuration with Hours + Minutes
                Column {
                    Text(
                        "Set daily limit for ${selectedApp!!.appName}:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    // Display current limit
                    Text(
                        buildString {
                            if (limitHours > 0) append("${limitHours}h ")
                            append("${limitMinutes}m")
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isValid) MaterialTheme.colorScheme.primary
                               else MaterialTheme.colorScheme.error
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Hours slider
                    Text(
                        "Hours: $limitHours",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = limitHours.toFloat(),
                        onValueChange = { limitHours = it.toInt() },
                        valueRange = 0f..12f,
                        steps = 11,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("0h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("12h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Minutes slider
                    Text(
                        "Minutes: $limitMinutes",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = limitMinutes.toFloat(),
                        onValueChange = { limitMinutes = it.toInt() },
                        valueRange = 0f..59f,
                        steps = 58,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("0m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("59m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    if (!isValid) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            if (totalMinutes < 1) "Minimum limit is 1 minute"
                            else "Maximum limit is 12 hours",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (selectedApp != null) {
                TextButton(
                    onClick = {
                        val limitMs = totalMinutes.toLong() * 60 * 1000
                        onSetLimit(selectedApp!!.packageName, limitMs)
                    },
                    enabled = isValid
                ) {
                    Text("Set Limit")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                if (selectedApp != null) {
                    selectedApp = null
                } else {
                    onDismiss()
                }
            }) {
                Text(if (selectedApp != null) "Back" else "Cancel")
            }
        }
    )
}

// ─── Browser Activity Settings Card ──────────────────────────

@Composable
private fun BrowserActivitySettingsCard(
    context: Context,
    onViewDiagnostics: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember(context) {
        (context.applicationContext as? DigitalSafetyApp)?.container?.browserTrackingPreferences
            ?: BrowserTrackingPreferences(context)
    }
    val isServiceConnected by BrowserTrackingService.isServiceConnected.collectAsState()

    var osAccessibilityEnabled by remember {
        mutableStateOf(BrowserTrackingPreferences.isOsAccessibilityEnabled(context))
    }
    var consentAcknowledged by remember { mutableStateOf(prefs.isConsentAcknowledged()) }
    var trackingEnabled by remember { mutableStateOf(prefs.isTrackingEnabled()) }
    var showDisclosureDialog by remember { mutableStateOf(false) }
    var openSettingsAfterAcknowledge by remember { mutableStateOf(false) }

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

    val isEffectivelyEnabled = consentAcknowledged && trackingEnabled
    val isActive = osAccessibilityEnabled && isEffectivelyEnabled && isServiceConnected
    val badgeLabel = when {
        isActive -> "Active"
        osAccessibilityEnabled && isEffectivelyEnabled -> "Waiting"
        osAccessibilityEnabled -> "Paused"
        else -> "Disabled"
    }
    val badgeColor = when {
        isActive -> ScoreExcellent
        osAccessibilityEnabled -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header with status
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    "Browser Activity",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                // Status badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isActive) ScoreExcellent.copy(alpha = 0.12f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(badgeColor.copy(alpha = if (isActive) 1f else 0.7f))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Description
            Text(
                "Optional domain tracking in supported browsers using Accessibility access. " +
                    "Requires both Android Accessibility permission and explicit in-app consent. " +
                    "Only normalised domains and timestamps are stored locally.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            // In-app tracking control toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Enable domain tracking",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        if (!consentAcknowledged) {
                            "Review disclosure to enable"
                        } else if (trackingEnabled && !osAccessibilityEnabled) {
                            "Turn on Android Accessibility to start"
                        } else if (trackingEnabled) {
                            "Pausing clears active session state"
                        } else {
                            "Paused — no events processed"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = isEffectivelyEnabled,
                    onCheckedChange = { enable ->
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
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Manage Access — shows disclosure; never flips tracking ON automatically
                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        openSettingsAfterAcknowledge = true
                        showDisclosureDialog = true
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        Icons.Filled.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Manage Access", style = MaterialTheme.typography.labelMedium)
                }

                // View sanitised Diagnostics / Status
                androidx.compose.material3.OutlinedButton(
                    onClick = onViewDiagnostics,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        Icons.Filled.Timer,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Status", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }

    if (showDisclosureDialog) {
        BrowserTrackingDisclosureDialog(
            alreadyAcknowledged = consentAcknowledged,
            openSettingsOnConfirm = openSettingsAfterAcknowledge,
            onDismiss = { showDisclosureDialog = false },
            onConfirm = {
                // Separate acknowledgement from tracking activation: preserve
                // existing ON/OFF tracking preference.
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
