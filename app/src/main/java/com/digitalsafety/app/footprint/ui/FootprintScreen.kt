package com.digitalsafety.app.footprint.ui

import android.content.Context
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.digitalsafety.app.core.theme.RiskHigh
import com.digitalsafety.app.core.theme.RiskLow
import com.digitalsafety.app.core.theme.RiskMedium
import com.digitalsafety.app.core.theme.ScoreExcellent
import com.digitalsafety.app.core.theme.ScoreFair
import com.digitalsafety.app.core.theme.ScorePoor
import com.digitalsafety.app.core.ui.loadAppIcon
import com.digitalsafety.app.footprint.FootprintCategory
import com.digitalsafety.app.footprint.FootprintEntry
import com.digitalsafety.app.footprint.FootprintScore
import com.digitalsafety.app.footprint.FootprintViewModel
import com.digitalsafety.app.footprint.HistoryClearStatus
import com.digitalsafety.app.footprint.PermissionSummary
import com.digitalsafety.app.footprint.RiskLevel
import com.digitalsafety.app.footprint.ScoreLevel
import com.digitalsafety.app.tracking.AppPermissionInfo
import com.digitalsafety.app.tracking.ExposureLevel
import com.digitalsafety.app.tracking.SensitivePermissionInfo
import com.digitalsafety.app.browser.BrowserUsageSummary
import com.digitalsafety.app.browser.KnownBrowsers
import com.digitalsafety.app.browser.tracking.BrowserHistoryRepository
import com.digitalsafety.app.core.database.dao.DomainUsageAggregate
import com.digitalsafety.app.core.database.entities.BrowserVisitEntity
import com.digitalsafety.app.core.util.TimeUtils
import com.digitalsafety.app.core.util.UsagePeriod
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FootprintScreen(viewModel: FootprintViewModel = viewModel()) {
    val score by viewModel.score.collectAsState()
    val entries by viewModel.entries.collectAsState()
    val analyzedApps by viewModel.analyzedApps.collectAsState()
    val permSummary by viewModel.permissionSummary.collectAsState()
    val isAnalyzing by viewModel.isAnalyzing.collectAsState()
    val showAddDialog by viewModel.showAddDialog.collectAsState()
    val selectedApp by viewModel.selectedApp.collectAsState()
    val browserUsage by viewModel.browserUsage.collectAsState()
    val context = LocalContext.current

    // Browser history state
    val browserPeriod by viewModel.browserPeriod.collectAsState()
    val browserDomainUsage by viewModel.browserDomainUsage.collectAsState()
    val browserTotalDuration by viewModel.browserTotalDuration.collectAsState()
    val browserUniqueDomains by viewModel.browserUniqueDomains.collectAsState()
    val browserTotalVisits by viewModel.browserTotalVisits.collectAsState()
    val selectedDomain by viewModel.selectedDomain.collectAsState()
    val selectedDomainVisits by viewModel.selectedDomainVisits.collectAsState()
    val isClearingHistory by viewModel.isClearingHistory.collectAsState()
    val historyClearStatus by viewModel.historyClearStatus.collectAsState()

    var showClearHistoryDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(historyClearStatus) {
        when (historyClearStatus) {
            HistoryClearStatus.CLEARED -> {
                snackbarHostState.showSnackbar("Browser history cleared.")
                viewModel.consumeHistoryClearStatus()
            }
            HistoryClearStatus.ERROR -> {
                snackbarHostState.showSnackbar("Could not clear browser history. Please try again.")
                viewModel.consumeHistoryClearStatus()
            }
            null -> Unit
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Digital Footprint",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    IconButton(onClick = { viewModel.refreshAnalysis() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { viewModel.openAddDialog() },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add Entry") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Subtitle
            item {
                Text(
                    "Understand your online data exposure. This is an educational " +
                            "privacy-awareness tool, not a cybersecurity assessment.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Score card
            item { score?.let { FootprintScoreCard(it) } }

            // Permission exposure summary
            item {
                PermissionSummaryCard(summary = permSummary, isAnalyzing = isAnalyzing)
            }

            // Score breakdown
            score?.let { s ->
                if (s.factors.isNotEmpty()) {
                    item { ScoreBreakdownCard(s) }
                }
            }

            // Browser Activity section — domain-level history from Room
            item {
                BrowserActivitySection(
                    domainUsage = browserDomainUsage,
                    selectedPeriod = browserPeriod,
                    totalDuration = browserTotalDuration,
                    uniqueDomains = browserUniqueDomains,
                    totalVisits = browserTotalVisits,
                    isClearingHistory = isClearingHistory,
                    onPeriodSelected = { viewModel.selectBrowserPeriod(it) },
                    onDomainClicked = { viewModel.selectDomainForDetail(it) },
                    onClearHistoryClicked = { showClearHistoryDialog = true }
                )
            }

            // Apps with privacy exposure
            val exposedApps = analyzedApps.filter { it.sensitivePermissions.isNotEmpty() }
            if (exposedApps.isNotEmpty()) {
                item {
                    Text(
                        "Apps With Privacy Exposure",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(exposedApps.take(20), key = { it.packageName }) { app ->
                    AppExposureCard(
                        app = app,
                        context = context,
                        onClick = { viewModel.selectApp(app) }
                    )
                }
                if (exposedApps.size > 20) {
                    item {
                        Text(
                            "${exposedApps.size - 20} more apps not shown",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
            }

            // Manual entries
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Manual Footprint Entries",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "${entries.size} entries",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (entries.isEmpty()) {
                item { EmptyEntriesCard() }
            } else {
                items(entries, key = { it.id }) { entry ->
                    FootprintEntryCard(
                        entry = entry,
                        onDelete = { viewModel.removeEntry(entry.id) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }

        // Add entry dialog
        if (showAddDialog) {
            AddEntryDialog(
                onDismiss = { viewModel.closeAddDialog() },
                onSave = { viewModel.addEntry(it) }
            )
        }

        // App detail bottom sheet
        selectedApp?.let { app ->
            AppDetailBottomSheet(
                app = app,
                context = context,
                onDismiss = { viewModel.clearSelectedApp() },
                onReviewPermissions = {
                    try {
                        context.startActivity(viewModel.getAppSettingsIntent(app.packageName))
                    } catch (_: Exception) {
                        // Some OEMs may not support this intent
                    }
                }
            )
        }

        // Domain detail bottom sheet
        selectedDomain?.let { domain ->
            DomainDetailBottomSheet(
                domain = domain,
                visits = selectedDomainVisits,
                onDismiss = { viewModel.clearSelectedDomain() }
            )
        }

        // Clear browser history confirmation dialog
        if (showClearHistoryDialog) {
            AlertDialog(
                onDismissRequest = { showClearHistoryDialog = false },
                title = { Text("Clear Browser History?") },
                text = {
                    Text(
                        "This permanently deletes all saved website domain visits from this " +
                            "device and clears any active browser tracking session. App usage " +
                            "data, wellbeing scores, goals, and manual entries are not affected.",
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showClearHistoryDialog = false
                            viewModel.clearAllBrowserHistory()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Clear Browser History")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showClearHistoryDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

// ======================================================================
// SCORE CARD
// ======================================================================

@Composable
private fun FootprintScoreCard(score: FootprintScore) {
    val scoreColor = when (score.level) {
        ScoreLevel.LOW -> ScoreExcellent
        ScoreLevel.MODERATE -> ScoreFair
        ScoreLevel.HIGH -> ScorePoor
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(
            modifier = Modifier
                .padding(20.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "Educational Privacy Exposure Score",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "${score.score}",
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.Bold,
                    color = scoreColor
                )
                Text(
                    "/100",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(scoreColor.copy(alpha = 0.15f))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    score.level.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scoreColor
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                score.explanation,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
            )
        }
    }
}

// ======================================================================
// PERMISSION SUMMARY
// ======================================================================

@Composable
private fun PermissionSummaryCard(summary: PermissionSummary, isAnalyzing: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Privacy Exposure Summary",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (isAnalyzing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                SummaryStatItem("Analyzed", summary.appsAnalyzed.toString(), MaterialTheme.colorScheme.primary)
                SummaryStatItem("Sensitive", summary.appsWithSensitivePerms.toString(), RiskMedium)
                SummaryStatItem("High", summary.appsHighExposure.toString(), RiskHigh)
                SummaryStatItem("Permissions", summary.totalSensitivePermsDetected.toString(), MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}

@Composable
private fun SummaryStatItem(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ======================================================================
// SCORE BREAKDOWN
// ======================================================================

@Composable
private fun ScoreBreakdownCard(score: FootprintScore) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "How Is This Score Calculated?",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            score.factors.forEach { factor ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(factor.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text(factor.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "+${factor.points}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

// ======================================================================
// APP EXPOSURE CARD
// ======================================================================

@Composable
private fun AppExposureCard(
    app: AppPermissionInfo,
    context: Context,
    onClick: () -> Unit
) {
    val exposureColor = when (app.exposureLevel) {
        ExposureLevel.LOW -> RiskLow
        ExposureLevel.MODERATE -> RiskMedium
        ExposureLevel.HIGH -> RiskHigh
    }
    val icon = remember(app.packageName) { loadAppIcon(context, app.packageName) }
    val grantedPerms = app.sensitivePermissions.filter { it.isGranted }
    val permText = grantedPerms.joinToString(" · ") { it.permission.displayName }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // App icon
            if (icon != null) {
                Image(
                    bitmap = icon,
                    contentDescription = app.appName,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        app.appName.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    app.appName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    formatCategoryName(app.categoryId),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (permText.isNotEmpty()) {
                    Text(
                        permText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Exposure level badge
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(exposureColor.copy(alpha = 0.12f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    app.exposureLevel.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = exposureColor
                )
            }
        }
    }
}

// ======================================================================
// APP DETAIL BOTTOM SHEET
// ======================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppDetailBottomSheet(
    app: AppPermissionInfo,
    context: Context,
    onDismiss: () -> Unit,
    onReviewPermissions: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val icon = remember(app.packageName) { loadAppIcon(context, app.packageName) }
    val exposureColor = when (app.exposureLevel) {
        ExposureLevel.LOW -> RiskLow
        ExposureLevel.MODERATE -> RiskMedium
        ExposureLevel.HIGH -> RiskHigh
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = app.appName,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        app.appName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        formatCategoryName(app.categoryId),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(exposureColor.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        app.exposureLevel.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = exposureColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))

            // Sensitive permissions list
            Text(
                "Sensitive Permissions",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (app.sensitivePermissions.isEmpty()) {
                Text(
                    "No sensitive permissions detected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                app.sensitivePermissions.forEach { perm ->
                    PermissionDetailRow(perm)
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))

            // Why this matters
            Text(
                "Why This Matters",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                buildWhyThisMatters(app),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Review permissions button
            Button(
                onClick = onReviewPermissions,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Review Permissions in Settings")
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PermissionDetailRow(perm: SensitivePermissionInfo) {
    val statusColor = if (perm.isGranted) RiskMedium else RiskLow
    val statusIcon = if (perm.isGranted) Icons.Filled.Warning else Icons.Filled.CheckCircle
    val statusText = if (perm.isGranted) "Granted" else "Not Granted"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            statusIcon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = statusColor
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    perm.permission.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                perm.permission.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun buildWhyThisMatters(app: AppPermissionInfo): String {
    val granted = app.sensitivePermissions.filter { it.isGranted }
    return when {
        granted.isEmpty() -> "This app requests some permissions but none are currently granted. " +
                "Your privacy exposure from this app is minimal."

        app.exposureLevel == ExposureLevel.HIGH -> "This app has access to ${granted.size} sensitive " +
                "device features. Each granted permission allows the app to access personal data when " +
                "you use it. Consider reviewing whether all these permissions are necessary for how " +
                "you use this app."

        app.exposureLevel == ExposureLevel.MODERATE -> "This app has limited access to sensitive " +
                "features. The granted permissions are common for this type of app, but you can " +
                "review them to make sure they align with your expectations."

        else -> "This app has minimal privacy exposure. Permissions appear appropriate for its function."
    }
}

// ======================================================================
// MANUAL ENTRY CARDS
// ======================================================================

@Composable
private fun FootprintEntryCard(entry: FootprintEntry, onDelete: () -> Unit) {
    val riskColor = when (entry.riskLevel) {
        RiskLevel.LOW -> RiskLow
        RiskLevel.MODERATE -> RiskMedium
        RiskLevel.HIGH -> RiskHigh
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(riskColor)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(entry.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(entry.category.displayName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text(" · ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(entry.riskLevel.displayName, style = MaterialTheme.typography.labelSmall, color = riskColor, fontWeight = FontWeight.SemiBold)
                    Text(" · ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(FootprintViewModel.formatDate(entry.dateAdded), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (entry.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(entry.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun EmptyEntriesCard() {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(12.dp))
            Text("No manual entries yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            Text(
                "Tap \"Add Entry\" to log your online accounts and services",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

// ======================================================================
// ADD ENTRY DIALOG
// ======================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddEntryDialog(onDismiss: () -> Unit, onSave: (FootprintEntry) -> Unit) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(FootprintCategory.SOCIAL_MEDIA) }
    var selectedRisk by remember { mutableStateOf(RiskLevel.LOW) }
    var categoryExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Footprint Entry", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    placeholder = { Text("e.g., Instagram Account") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ExposedDropdownMenuBox(
                    expanded = categoryExpanded,
                    onExpandedChange = { categoryExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedCategory.displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = categoryExpanded,
                        onDismissRequest = { categoryExpanded = false }
                    ) {
                        FootprintCategory.entries.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.displayName) },
                                onClick = { selectedCategory = cat; categoryExpanded = false }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    placeholder = { Text("e.g., Public profile, 500+ followers") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Risk Level", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RiskLevel.entries.forEach { risk ->
                        val riskColor = when (risk) {
                            RiskLevel.LOW -> RiskLow
                            RiskLevel.MODERATE -> RiskMedium
                            RiskLevel.HIGH -> RiskHigh
                        }
                        FilterChip(
                            selected = selectedRisk == risk,
                            onClick = { selectedRisk = risk },
                            label = { Text(risk.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = riskColor.copy(alpha = 0.15f),
                                selectedLabelColor = riskColor
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (title.isNotBlank()) {
                        onSave(FootprintEntry(title = title.trim(), category = selectedCategory, description = description.trim(), riskLevel = selectedRisk))
                    }
                },
                enabled = title.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ======================================================================
// BROWSER ACTIVITY SECTION — Domain-level history from Room
// ======================================================================

@Composable
private fun BrowserActivitySection(
    domainUsage: List<DomainUsageAggregate>,
    selectedPeriod: UsagePeriod,
    totalDuration: Long,
    uniqueDomains: Int,
    totalVisits: Int,
    isClearingHistory: Boolean,
    onPeriodSelected: (UsagePeriod) -> Unit,
    onDomainClicked: (DomainUsageAggregate) -> Unit,
    onClearHistoryClicked: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Browser Activity",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                TextButton(
                    onClick = onClearHistoryClicked,
                    enabled = !isClearingHistory
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        if (isClearingHistory) "Clearing…" else "Clear History",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Period filter chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(UsagePeriod.entries.toList(), key = { it.name }) { period ->
                    FilterChip(
                        selected = period == selectedPeriod,
                        onClick = { onPeriodSelected(period) },
                        label = {
                            Text(
                                period.label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (domainUsage.isEmpty()) {
                // Empty state
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Filled.Language,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "No browser activity for ${selectedPeriod.label.lowercase()}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        "Website visits will appear here when detected through the Accessibility Service",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp, start = 16.dp, end = 16.dp)
                    )
                }
            } else {
                // Summary stats
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    BrowserSummaryItem(
                        value = TimeUtils.formatDuration(totalDuration),
                        label = "Browsing",
                        color = MaterialTheme.colorScheme.primary
                    )
                    BrowserSummaryItem(
                        value = uniqueDomains.toString(),
                        label = "Websites",
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    BrowserSummaryItem(
                        value = totalVisits.toString(),
                        label = "Visits",
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Domain cards
                domainUsage.forEach { domain ->
                    DomainUsageCard(
                        domain = domain,
                        onClick = { onDomainClicked(domain) }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }

            // Privacy notice
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Optional Browser Activity uses Accessibility access only when both Android " +
                    "Accessibility and the in-app toggle are enabled. Only normalised website " +
                    "domain, browser identifier, visit time, and duration are stored locally. " +
                    "Full URLs, paths, and query strings are not stored.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun BrowserSummaryItem(value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DomainUsageCard(
    domain: DomainUsageAggregate,
    onClick: () -> Unit
) {
    val displayName = remember(domain.domain) {
        BrowserHistoryRepository.displayNameForDomain(domain.domain)
    }
    val browserName = remember(domain.browserPackage) {
        KnownBrowsers.getBrowserName(domain.browserPackage)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Domain icon placeholder — first letter
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                displayName.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                displayName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                domain.domain,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(horizontalAlignment = Alignment.End) {
            Text(
                TimeUtils.formatDuration(domain.totalDuration),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                "${domain.visitCount} visit${if (domain.visitCount != 1) "s" else ""}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ======================================================================
// DOMAIN DETAIL BOTTOM SHEET
// ======================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DomainDetailBottomSheet(
    domain: DomainUsageAggregate,
    visits: List<BrowserVisitEntity>,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val displayName = remember(domain.domain) {
        BrowserHistoryRepository.displayNameForDomain(domain.domain)
    }
    val browserName = remember(domain.browserPackage) {
        KnownBrowsers.getBrowserName(domain.browserPackage)
    }
    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        displayName.take(1).uppercase(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        displayName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        domain.domain,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Summary stats row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        TimeUtils.formatDuration(domain.totalDuration),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Total time",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${domain.visitCount}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        "Visits",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        browserName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        "Browser",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(12.dp))

            // Individual visits header
            Text(
                "Visit History",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (visits.isEmpty()) {
                Text(
                    "Loading visits…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                // Show individual visit sessions (max 30 to avoid overwhelming UI)
                visits.take(30).forEach { visit ->
                    val startStr = timeFormat.format(Date(visit.startTime))
                    val endStr = timeFormat.format(Date(visit.endTime))
                    val durationStr = TimeUtils.formatDuration(visit.durationMs)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            "$startStr → $endStr",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            durationStr,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (visits.size > 30) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "${visits.size - 30} more visits not shown",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

// ======================================================================
// HELPERS
// ======================================================================

private fun formatCategoryName(categoryId: String): String {
    return when (categoryId) {
        "social_media" -> "Social Media"
        "entertainment" -> "Entertainment"
        "education" -> "Education"
        "productivity" -> "Productivity"
        "communication" -> "Communication"
        "gaming" -> "Gaming"
        "browsing" -> "Browsing"
        "utilities" -> "Utilities"
        "other" -> "Other"
        else -> categoryId.replaceFirstChar { it.uppercase() }
    }
}

