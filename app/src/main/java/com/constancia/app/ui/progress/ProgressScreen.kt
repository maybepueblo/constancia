package com.constancia.app.ui.progress

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.outlined.CalendarViewWeek
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.constancia.app.R
import com.constancia.app.domain.model.Milestone
import com.constancia.app.domain.stats.HabitStats
import com.constancia.app.domain.stats.MonthRate
import com.constancia.app.domain.usecase.stats.ObserveProgressUseCase
import com.constancia.app.domain.usecase.stats.ProgressData
import com.constancia.app.ui.components.EmptyState
import com.constancia.app.ui.components.HabitIcon
import com.constancia.app.ui.components.HeatmapGrid
import com.constancia.app.ui.components.HeatmapLegend
import com.constancia.app.ui.components.ProgressBar
import com.constancia.app.ui.components.SectionHeader
import com.constancia.app.ui.components.StatTile
import com.constancia.app.ui.components.StreakCard
import com.constancia.app.ui.components.daysText
import com.constancia.app.ui.components.formatMedium
import com.constancia.app.ui.components.milestoneLabel
import com.constancia.app.ui.components.percentText
import com.constancia.app.ui.components.trajectoryText
import com.constancia.app.ui.theme.LocalProgressColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class ProgressViewModel @Inject constructor(observeProgress: ObserveProgressUseCase) : ViewModel() {
    val data: StateFlow<ProgressData?> =
        observeProgress().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressScreen(
    onOpenHabit: (Long) -> Unit,
    onOpenMountain: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenJournal: () -> Unit,
    viewModel: ProgressViewModel = hiltViewModel(),
) {
    val data by viewModel.data.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.progress_title)) }) },
    ) { padding ->
        val progress = data
        if (progress == null) {
            LinearProgressIndicator(
                Modifier
                    .padding(padding)
                    .fillMaxWidth(),
            )
            return@Scaffold
        }
        val summary = progress.summary
        if (summary.habits.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.Insights,
                title = stringResource(R.string.progress_empty_title),
                body = stringResource(R.string.progress_empty_body),
                modifier = Modifier.padding(padding),
            )
            return@Scaffold
        }
        val primary = LocalProgressColor.current
        val habitsById = summary.habits.associateBy { it.habit.id }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "streak") { StreakCard(summary.globalStreak, onClick = onOpenMountain, showBest = true) }

            item(key = "sections") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionCard(Icons.Outlined.CalendarViewWeek, R.string.summary_title, onOpenInsights, Modifier.weight(1f))
                    SectionCard(Icons.Outlined.Landscape, R.string.mountain_title, onOpenMountain, Modifier.weight(1f))
                    SectionCard(Icons.Outlined.EditNote, R.string.journal_title, onOpenJournal, Modifier.weight(1f))
                }
            }

            item(key = "summary") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(
                            stringResource(R.string.progress_active_habits),
                            summary.habits.size.toString(),
                            Modifier.weight(1f),
                        )
                        StatTile(
                            stringResource(R.string.progress_total_completions),
                            summary.totalCompletions.toString(),
                            Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(
                            stringResource(R.string.progress_month_rate),
                            percentText(summary.monthRate),
                            Modifier.weight(1f),
                        )
                        StatTile(
                            stringResource(R.string.progress_best_streak),
                            daysText(summary.bestCurrentStreakDays),
                            Modifier.weight(1f),
                        )
                    }
                }
            }

            item(key = "heatmap") {
                Column {
                    SectionHeader(stringResource(R.string.progress_heatmap_title))
                    val activeDays = summary.heatmap.count { it.done > 0 }
                    HeatmapGrid(
                        cells = summary.heatmap,
                        color = primary,
                        contentDescription = stringResource(R.string.a11y_heatmap_year, activeDays),
                    )
                    HeatmapLegend(primary, Modifier.padding(top = 8.dp))
                }
            }

            item(key = "monthly") {
                Column {
                    SectionHeader(stringResource(R.string.progress_monthly_title))
                    MonthlyBars(summary.monthly, primary)
                }
            }

            item(key = "milestones") {
                Column {
                    SectionHeader(stringResource(R.string.progress_milestones_title))
                    if (progress.milestones.isEmpty()) {
                        Text(
                            stringResource(R.string.progress_milestones_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(progress.milestones, key = { it.id }) { milestone ->
                                val stats = habitsById[milestone.habitId] ?: return@items
                                MilestoneChip(milestone, stats, onClick = { onOpenHabit(milestone.habitId) })
                            }
                        }
                    }
                }
            }

            item(key = "habitsHeader") { SectionHeader(stringResource(R.string.progress_habits_title)) }
            items(summary.habits, key = { it.habit.id }) { stats ->
                HabitProgressRow(stats, onClick = { onOpenHabit(stats.habit.id) })
            }
        }
    }
}

@Composable
private fun MonthlyBars(months: List<MonthRate>, color: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(12.dp),
    ) {
        months.forEach { month ->
            val target = month.rate ?: 0f
            val animated by animateFloatAsState(target, tween(600), label = "bar")
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .semantics(mergeDescendants = true) {},
            ) {
                Text(percentText(month.rate), style = MaterialTheme.typography.labelSmall)
                Box(
                    Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth(0.6f)
                        .fillMaxHeight(animated.coerceAtLeast(0.02f))
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(if (month.rate == null) MaterialTheme.colorScheme.surfaceContainerHighest else color),
                )
                Text(
                    month.month.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MilestoneChip(milestone: Milestone, stats: HabitStats, onClick: () -> Unit) {
    val color = Color(stats.habit.colorArgb)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(color.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = color)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                "${stats.habit.name} · ${milestoneLabel(milestone.type)}",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
            Text(milestone.achievedOn.formatMedium(), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun HabitProgressRow(stats: HabitStats, onClick: () -> Unit) {
    val color = Color(stats.habit.colorArgb)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        HabitIcon(stats.habit)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stats.habit.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                trajectoryText(stats.trajectory),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ProgressBar(
                progress = { stats.strength / 100f },
                color = color,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(daysText(stats.streak.currentDays), style = MaterialTheme.typography.titleSmall, color = color)
            Text(percentText(stats.monthRate), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun SectionCard(icon: ImageVector, @StringRes label: Int, onClick: () -> Unit, modifier: Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp, horizontal = 8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
