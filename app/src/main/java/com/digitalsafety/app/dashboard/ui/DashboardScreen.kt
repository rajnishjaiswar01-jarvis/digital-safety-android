package com.digitalsafety.app.dashboard.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.digitalsafety.app.core.database.entities.AppInfoEntity
import com.digitalsafety.app.core.database.entities.DailyUsageEntity
import com.digitalsafety.app.core.database.entities.WellbeingGoalEntity
import com.digitalsafety.app.core.theme.*
import com.digitalsafety.app.core.ui.AppUsageItem
import com.digitalsafety.app.core.ui.loadAppIcon
import com.digitalsafety.app.core.util.TimeUtils
import com.digitalsafety.app.dashboard.DashboardViewModel
import com.digitalsafety.app.insights.Insight
import com.digitalsafety.app.wellbeing.WellbeingUiState
import com.digitalsafety.app.wellbeing.WellbeingViewModel
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onViewAllUsage: () -> Unit = {},
    viewModel: DashboardViewModel = viewModel(),
    wellbeingViewModel: WellbeingViewModel = viewModel()
) {
    val hasPermission by viewModel.hasPermission.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    val todayUsage by viewModel.todayUsage.collectAsState()
    val allApps by viewModel.allApps.collectAsState()
    val wellbeingState by wellbeingViewModel.scoreState.collectAsState()
    val insights by viewModel.insights.collectAsState()
    val context = LocalContext.current

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.recheckPermission()
            wellbeingViewModel.refresh()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    "Digital Safety",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            actions = {
                if (hasPermission) {
                    IconButton(onClick = { viewModel.refreshData() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        )

        if (!hasPermission) {
            PermissionRequestContent(
                onGrantClick = { context.startActivity(viewModel.getUsageSettingsIntent()) }
            )
        } else if (isLoading && todayUsage.isEmpty()) {
            LoadingContent()
        } else if (error != null && todayUsage.isEmpty()) {
            ErrorContent(error = error!!, onRetry = { viewModel.refreshData() })
        } else {
            DashboardContent(todayUsage = todayUsage, allApps = allApps, isLoading = isLoading, context = context, onViewAllUsage = onViewAllUsage, wellbeingState = wellbeingState, insights = insights)
        }
    }
}

@Composable
private fun DashboardContent(
    todayUsage: List<DailyUsageEntity>,
    allApps: List<AppInfoEntity>,
    isLoading: Boolean,
    context: Context,
    onViewAllUsage: () -> Unit,
    wellbeingState: WellbeingUiState,
    insights: List<Insight> = emptyList()
) {
    val appInfoMap = remember(allApps) { allApps.associateBy { it.packageName } }
    val totalUsageMs = remember(todayUsage) { todayUsage.sumOf { it.totalDurationMs } }

    // Compute category breakdown
    val categoryUsage = remember(todayUsage, allApps) {
        todayUsage.groupBy { usage ->
            appInfoMap[usage.packageName]?.categoryId ?: "other"
        }.map { (catId, usages) ->
            CategoryUsageData(
                categoryId = catId,
                categoryName = formatCategoryName(catId),
                totalMs = usages.sumOf { it.totalDurationMs },
                color = getCategoryColor(catId)
            )
        }.sortedByDescending { it.totalMs }
    }

    // Most used app
    val mostUsedApp = remember(todayUsage) { todayUsage.firstOrNull() }
    val mostUsedAppName = remember(mostUsedApp, appInfoMap) {
        mostUsedApp?.let { appInfoMap[it.packageName]?.appName ?: it.packageName } ?: "—"
    }

    // Most used category
    val mostUsedCategory = remember(categoryUsage) { categoryUsage.firstOrNull() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isLoading) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        // Total usage card
        item {
            TotalUsageCard(totalUsageMs = totalUsageMs, appCount = todayUsage.size)
        }

        // Wellbeing Score card — inserted between total usage and quick stats
        if (wellbeingState.isLoaded && wellbeingState.score >= 0) {
            item {
                WellbeingScoreCard(state = wellbeingState)
            }
        }

        // Daily Insights card
        if (insights.isNotEmpty()) {
            item {
                DailyInsightsCard(insights = insights)
            }
        }

        // Quick stats row
        if (todayUsage.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickStatCard(
                        label = "Most Used App",
                        value = mostUsedAppName,
                        modifier = Modifier.weight(1f)
                    )
                    QuickStatCard(
                        label = "Top Category",
                        value = mostUsedCategory?.categoryName ?: "—",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Category breakdown chart
        if (categoryUsage.isNotEmpty()) {
            item {
                CategoryBreakdownCard(categories = categoryUsage, totalMs = totalUsageMs)
            }
        }

        // Top 5 apps bar chart
        if (todayUsage.isNotEmpty()) {
            item {
                TopAppsBarChart(
                    topApps = todayUsage.take(5),
                    appInfoMap = appInfoMap,
                    maxMs = todayUsage.first().totalDurationMs
                )
            }
        }

        // Empty state
        if (todayUsage.isEmpty() && !isLoading) {
            item { EmptyUsageCard() }
        }

        // Top apps list (only first 5 on dashboard)
        if (todayUsage.isNotEmpty()) {
            item {
                Text(
                    "Today's Top Apps",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(todayUsage.take(5), key = { it.packageName }) { usage ->
                val appInfo = appInfoMap[usage.packageName]
                AppUsageItem(
                    appName = appInfo?.appName ?: usage.packageName,
                    packageName = usage.packageName,
                    categoryName = appInfo?.categoryId?.let { formatCategoryName(it) },
                    durationMs = usage.totalDurationMs,
                    openCount = usage.openCount,
                    totalDayMs = totalUsageMs,
                    context = context
                )
            }
            if (todayUsage.size > 5) {
                item {
                    Text(
                        "View all ${todayUsage.size} apps in Usage tab →",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onViewAllUsage() }
                            .padding(start = 4.dp, top = 4.dp)
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

// --- Cards ---

@Composable
private fun TotalUsageCard(totalUsageMs: Long, appCount: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(20.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "Today's Screen Time",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                TimeUtils.formatDuration(totalUsageMs),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "$appCount apps used",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun QuickStatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CategoryBreakdownCard(categories: List<CategoryUsageData>, totalMs: Long) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "Usage by Category",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Stacked horizontal bar
            if (totalMs > 0) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    var xOffset = 0f
                    categories.forEach { cat ->
                        val width = (cat.totalMs.toFloat() / totalMs) * size.width
                        drawRoundRect(
                            color = cat.color,
                            topLeft = Offset(xOffset, 0f),
                            size = Size(width.coerceAtLeast(2f), size.height),
                            cornerRadius = if (xOffset == 0f || xOffset + width >= size.width)
                                CornerRadius(12f) else CornerRadius(0f)
                        )
                        xOffset += width
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Legend
            categories.take(5).forEach { cat ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(cat.color)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        cat.categoryName,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        TimeUtils.formatDurationShort(cat.totalMs),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    val pct = if (totalMs > 0) (cat.totalMs * 100 / totalMs).toInt() else 0
                    Text(
                        " ($pct%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Simple horizontal bar chart for top 5 apps — pure Compose Canvas, no library.
 */
@Composable
private fun TopAppsBarChart(
    topApps: List<DailyUsageEntity>,
    appInfoMap: Map<String, AppInfoEntity>,
    maxMs: Long
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "Top Apps",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(12.dp))

            topApps.forEach { usage ->
                val appName = appInfoMap[usage.packageName]?.appName
                    ?: usage.packageName.substringAfterLast(".")
                val barFraction = if (maxMs > 0) usage.totalDurationMs.toFloat() / maxMs else 0f

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        appName,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(80.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f).height(16.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(barFraction)
                                .height(16.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        TimeUtils.formatDurationShort(usage.totalDurationMs),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.width(40.dp)
                    )
                }
            }
        }
    }
}

// --- Static screens ---

@Composable
private fun PermissionRequestContent(onGrantClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Security,
            contentDescription = null,
            modifier = Modifier.size(80.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            "Usage Access Required",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            "Digital Safety needs permission to view your app usage data. " +
                    "This data stays on your device and is never shared.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "Tap the button below, find \"Digital Safety\" in the list, " +
                    "and enable the toggle.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = onGrantClick,
            modifier = Modifier.fillMaxWidth(0.7f),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Grant Usage Access", modifier = Modifier.padding(vertical = 4.dp))
        }
    }
}

@Composable
private fun LoadingContent() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(16.dp))
            Text("Loading usage data...", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ErrorContent(error: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Something went wrong", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text(error, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onRetry) { Text("Retry") }
    }
}

@Composable
private fun EmptyUsageCard() {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(12.dp))
            Text("No usage data yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            Text("Use your phone for a while and refresh", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// --- Wellbeing Score Card ---

@Composable
private fun WellbeingScoreCard(state: WellbeingUiState) {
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
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp).fillMaxWidth()
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = scoreColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Digital Wellbeing",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Score gauge + stats
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Circular gauge
                Box(
                    modifier = Modifier.size(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val sweepAngle = (state.score / 100f) * 270f
                    Canvas(modifier = Modifier.size(100.dp)) {
                        // Track
                        drawArc(
                            color = scoreColor.copy(alpha = 0.15f),
                            startAngle = 135f,
                            sweepAngle = 270f,
                            useCenter = false,
                            style = Stroke(width = 10f, cap = StrokeCap.Round)
                        )
                        // Progress
                        drawArc(
                            color = scoreColor,
                            startAngle = 135f,
                            sweepAngle = sweepAngle,
                            useCenter = false,
                            style = Stroke(width = 10f, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "${state.score}",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = scoreColor
                        )
                        Text(
                            state.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.width(20.dp))

                // Stats column
                Column(modifier = Modifier.weight(1f)) {
                    // Screen time
                    WellbeingStatRow(
                        label = "Screen Time",
                        value = TimeUtils.formatDuration(state.totalUsageMs)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    // Daily goal
                    WellbeingStatRow(
                        label = "Daily Goal",
                        value = TimeUtils.formatDuration(state.dailyGoalMs)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    // Remaining / Exceeded
                    if (state.remainingMs >= 0) {
                        WellbeingStatRow(
                            label = "Remaining",
                            value = TimeUtils.formatDuration(state.remainingMs),
                            valueColor = ScoreExcellent
                        )
                    } else {
                        WellbeingStatRow(
                            label = "Exceeded by",
                            value = TimeUtils.formatDuration(abs(state.remainingMs)),
                            valueColor = ScorePoor
                        )
                    }
                }
            }

            // Weakest factor hint
            val weakestFactor = state.factors.minByOrNull { it.contribution }
            if (weakestFactor != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "💡 ${weakestFactor.explanation}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Disclaimer
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Educational awareness score — not a medical or professional assessment.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
private fun WellbeingStatRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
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
            fontWeight = FontWeight.SemiBold,
            color = valueColor
        )
    }
}

// --- Data & helpers ---

private data class CategoryUsageData(
    val categoryId: String,
    val categoryName: String,
    val totalMs: Long,
    val color: Color
)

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

// ======================================================================
// DAILY INSIGHTS CARD
// ======================================================================

@Composable
private fun DailyInsightsCard(insights: List<Insight>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "💡",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Daily Insights",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            insights.forEachIndexed { index, insight ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        insight.emoji,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 1.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            insight.title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            insight.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (index < insights.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 32.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }
}

// ======================================================================
// HELPERS
// ======================================================================

private fun getCategoryColor(categoryId: String): Color {
    return when (categoryId) {
        "social_media" -> CategorySocialMedia
        "entertainment" -> CategoryEntertainment
        "education" -> CategoryEducation
        "productivity" -> CategoryProductivity
        "communication" -> CategoryCommunication
        "gaming" -> CategoryGaming
        "browsing" -> CategoryBrowsing
        "utilities" -> CategoryUtilities
        "other" -> CategoryOther
        else -> CategoryOther
    }
}
