package com.digitalsafety.app.usage.ui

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.digitalsafety.app.core.database.entities.AppInfoEntity
import com.digitalsafety.app.core.database.entities.DailyUsageEntity
import com.digitalsafety.app.core.ui.AppUsageItem
import com.digitalsafety.app.core.util.TimeUtils
import com.digitalsafety.app.core.util.UsagePeriod
import com.digitalsafety.app.usage.UsageMode
import com.digitalsafety.app.usage.UsageViewModel

/**
 * Full usage screen with:
 * - Daily date selector (Today, Yesterday, Sep 15, Sep 14, ...)
 * - Period filters (Weekly, Monthly, 3 Months)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsageScreen(viewModel: UsageViewModel = viewModel()) {
    val mode by viewModel.mode.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val usageData by viewModel.usageData.collectAsState()
    val allApps by viewModel.allApps.collectAsState()
    val context = LocalContext.current

    val appInfoMap = remember(allApps) { allApps.associateBy { it.packageName } }
    val totalMs = remember(usageData) { usageData.sumOf { it.totalDurationMs } }

    // Derive active selections from mode
    val activeDateStr = (mode as? UsageMode.Daily)?.date
    val activePeriod = (mode as? UsageMode.Period)?.period

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    "App Usage",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            actions = {
                IconButton(onClick = { viewModel.refreshCurrent() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        )

        // ── Row 1: Daily date selector ──────────────────────
        Row(
            modifier = Modifier.padding(start = 16.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.DateRange,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                "Date",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(viewModel.dateTabs) { tab ->
                FilterChip(
                    selected = activeDateStr == tab.date,
                    onClick = { viewModel.selectDate(tab.date) },
                    label = { Text(tab.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // ── Row 2: Period filters ───────────────────────────
        Row(
            modifier = Modifier.padding(start = 16.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.CalendarMonth,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                "Period",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(viewModel.periodFilters) { period ->
                FilterChip(
                    selected = activePeriod == period,
                    onClick = { viewModel.selectPeriod(period) },
                    label = { Text(period.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Loading indicator
        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        }

        // Summary card
        if (usageData.isNotEmpty()) {
            UsageSummaryCard(
                totalMs = totalMs,
                appCount = usageData.size,
                totalOpens = usageData.sumOf { it.openCount },
                label = viewModel.currentLabel,
                isDaily = mode is UsageMode.Daily,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        // App list or empty state
        if (usageData.isEmpty() && !isLoading) {
            EmptyUsageState(mode = mode, label = viewModel.currentLabel)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(usageData, key = { it.packageName }) { usage ->
                    val appInfo = appInfoMap[usage.packageName]
                    AppUsageItem(
                        appName = appInfo?.appName ?: usage.packageName,
                        packageName = usage.packageName,
                        categoryName = appInfo?.categoryId?.let { formatCategoryName(it) },
                        durationMs = usage.totalDurationMs,
                        openCount = usage.openCount,
                        totalDayMs = totalMs,
                        context = context
                    )
                }
                item { Spacer(modifier = Modifier.height(8.dp)) }
            }
        }
    }
}

// ── Summary Card ─────────────────────────────────────────────

@Composable
private fun UsageSummaryCard(
    totalMs: Long,
    appCount: Int,
    totalOpens: Int,
    label: String,
    isDaily: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isDaily) MaterialTheme.colorScheme.secondaryContainer
                             else MaterialTheme.colorScheme.tertiaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isDaily) MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f),
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StatItem(
                    label = "Total Time",
                    value = TimeUtils.formatDuration(totalMs),
                    isDaily = isDaily
                )
                StatItem(
                    label = "Apps Used",
                    value = appCount.toString(),
                    isDaily = isDaily
                )
                StatItem(
                    label = "Total Opens",
                    value = totalOpens.toString(),
                    isDaily = isDaily
                )
            }
        }
    }
}

@Composable
private fun StatItem(label: String, value: String, isDaily: Boolean) {
    val contentColor = if (isDaily) MaterialTheme.colorScheme.onSecondaryContainer
                       else MaterialTheme.colorScheme.onTertiaryContainer

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = contentColor
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor.copy(alpha = 0.7f)
        )
    }
}

// ── Empty State ──────────────────────────────────────────────

@Composable
private fun EmptyUsageState(mode: UsageMode, label: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.History,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "No usage data for $label",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                when (mode) {
                    is UsageMode.Daily -> {
                        if (mode.date == TimeUtils.today())
                            "Use your phone for a while and tap refresh"
                        else
                            "Usage data may not be available for older dates"
                    }
                    is UsageMode.Period ->
                        "Usage data aggregates from daily records stored in the app"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ── Helpers ──────────────────────────────────────────────────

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
