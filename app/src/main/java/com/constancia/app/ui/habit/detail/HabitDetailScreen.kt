package com.constancia.app.ui.habit.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.constancia.app.R
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.model.MilestoneType
import com.constancia.app.domain.usecase.stats.HabitDetail
import com.constancia.app.ui.components.HabitIcons
import com.constancia.app.ui.components.HeatmapGrid
import com.constancia.app.ui.components.HeatmapLegend
import com.constancia.app.ui.components.MilestoneBadge
import com.constancia.app.ui.components.MonthCalendar
import com.constancia.app.ui.components.ProgressBar
import com.constancia.app.ui.components.SectionHeader
import com.constancia.app.ui.components.StatTile
import com.constancia.app.ui.components.StrengthRing
import com.constancia.app.ui.components.daysText
import com.constancia.app.ui.components.formatFull
import com.constancia.app.ui.components.habitGoalLabel
import com.constancia.app.ui.components.milestoneLabel
import com.constancia.app.ui.components.percentText
import com.constancia.app.ui.components.rememberHaptics
import com.constancia.app.ui.components.streakCountText
import com.constancia.app.ui.components.trajectoryText
import com.constancia.app.ui.share.ShareCard
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: HabitDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val month by viewModel.month.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val resources = context.resources

    LaunchedEffect(viewModel) {
        viewModel.noteRemoved.collect { log ->
            val result = snackbar.showSnackbar(
                message = resources.getString(R.string.habit_unmarked_with_note),
                actionLabel = resources.getString(R.string.action_undo),
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.restore(log)
        }
    }

    LaunchedEffect(state) {
        if (state is HabitDetailState.NotFound) onBack()
    }

    val ready = state as? HabitDetailState.Ready
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        ready?.detail?.history?.habit?.name.orEmpty(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    val days = ready?.detail?.stats?.streak?.currentDays ?: 0
                    if (ready != null && days > 0) {
                        val text = pluralStringResource(R.plurals.share_streak, days)
                        val habit = ready.detail.history.habit
                        IconButton(onClick = { viewModel.share(context, ShareCard(days, text, habit.colorArgb, habit.name)) }) {
                            Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.action_share))
                        }
                    }
                    IconButton(onClick = { onEdit(viewModel.habitId) }) {
                        Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.action_edit))
                    }
                },
            )
        },
    ) { padding ->
        if (ready == null) {
            LinearProgressIndicator(
                Modifier
                    .padding(padding)
                    .fillMaxWidth(),
            )
            return@Scaffold
        }
        DetailContent(
            detail = ready.detail,
            month = month,
            contentPadding = padding,
            onPreviousMonth = viewModel::previousMonth,
            onNextMonth = viewModel::nextMonth,
            onDayClick = { date ->
                haptics.tick()
                viewModel.toggleDay(date)
            },
            today = ready.detail.today,
        )
    }
}

@Composable
private fun DetailContent(
    detail: HabitDetail,
    month: YearMonth,
    today: java.time.LocalDate,
    contentPadding: PaddingValues,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDayClick: (java.time.LocalDate) -> Unit,
) {
    val habit = detail.history.habit
    val stats = detail.stats
    val color = Color(habit.colorArgb)
    val timeline = remember(detail.history) { detail.history.timeline() }
    val statusByDate = remember(detail) {
        // Los días a medias no cuentan, pero en el calendario se ven.
        val partial = detail.history.logs.filter { it.status == LogStatus.PARTIAL }.associate { it.date to it.status }
        partial + detail.history.statuses(today)
    }
    val notes = remember(detail.history.logs) {
        detail.history.logs.filter { !it.note.isNullOrBlank() }.sortedByDescending { it.date }.take(50)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding()),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Cabecera: icono, trayectoria y frecuencia
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(color.copy(alpha = 0.18f)),
                ) {
                    Icon(HabitIcons.get(habit.iconKey), contentDescription = null, tint = color, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(trajectoryText(stats.trajectory), style = MaterialTheme.typography.titleMedium)
                    Text(
                        listOfNotNull(habit.category, habitGoalLabel(habit)).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        pluralStringResource(R.plurals.total_completions, stats.totalCompletions, stats.totalCompletions),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!habit.description.isNullOrBlank()) {
                Text(
                    habit.description,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        // Rachas y fuerza
        item(key = "streaks") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                StatTile(
                    label = stringResource(R.string.stat_current_streak),
                    value = daysText(stats.streak.currentDays),
                    supporting = streakCountText(stats.streak),
                    accent = color,
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = stringResource(R.string.stat_best_streak),
                    value = daysText(stats.streak.bestDays),
                    supporting = streakCountText(stats.streak, best = true),
                    modifier = Modifier.weight(1f),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    StrengthRing(stats.strength, color)
                    Text(stringResource(R.string.stat_strength), style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Constancia
        item(key = "consistency") {
            SectionHeader(stringResource(R.string.consistency_title))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(stringResource(R.string.consistency_week), percentText(stats.weekRate), Modifier.weight(1f))
                StatTile(stringResource(R.string.consistency_month), percentText(stats.monthRate), Modifier.weight(1f))
                StatTile(stringResource(R.string.consistency_overall), percentText(stats.overallRate), Modifier.weight(1f))
            }
            Text(
                stringResource(R.string.stat_strength_help),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp),
            )
        }

        // Próximo hito
        item(key = "next") {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(16.dp),
            ) {
                val next = stats.nextMilestone
                if (next == null) {
                    Text(stringResource(R.string.all_milestones), style = MaterialTheme.typography.titleSmall)
                } else {
                    Text(
                        stringResource(R.string.next_milestone_title, milestoneLabel(next)),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    ProgressBar(
                        progress = { stats.nextMilestoneProgress },
                        color = color,
                        trackColor = MaterialTheme.colorScheme.surface,
                        thickness = 8.dp,
                    )
                    val left = next.thresholdDays - stats.streak.currentDays
                    Text(
                        pluralStringResource(R.plurals.next_milestone_left, left, left),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        // Calendario mensual
        item(key = "calendar") {
            SectionHeader(stringResource(R.string.calendar_title))
            MonthCalendar(
                month = month,
                today = today,
                habit = habit,
                statusByDate = statusByDate,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
                onDayClick = onDayClick,
                frequencyAt = timeline::frequencyAt,
            )
            Text(
                stringResource(if (habit.kind == HabitKind.AVOID) R.string.calendar_hint_avoid else R.string.calendar_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
        }

        // Mapa de calor del hábito
        item(key = "heatmap") {
            SectionHeader(stringResource(R.string.heatmap_habit_title))
            HeatmapGrid(
                cells = detail.heatmap,
                color = color,
                contentDescription = stringResource(
                    R.string.a11y_heatmap_habit,
                    detail.heatmap.count { it.level == 1f },
                ),
            )
            HeatmapLegend(color, Modifier.padding(top = 8.dp))
        }

        // Hitos
        item(key = "milestones") {
            SectionHeader(stringResource(R.string.milestones_title))
            val byType = detail.milestones.associateBy { it.type }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                MilestoneType.entries.forEach { type ->
                    MilestoneBadge(type = type, unlocked = byType[type], color = color)
                }
            }
        }

        // Notas
        item(key = "notesHeader") { SectionHeader(stringResource(R.string.notes_title)) }
        if (notes.isEmpty()) {
            item(key = "notesEmpty") {
                Text(
                    stringResource(R.string.notes_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        } else {
            items(notes, key = { "note-${it.date}" }) { log ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(12.dp),
                ) {
                    Text(log.date.formatFull(), style = MaterialTheme.typography.labelMedium, color = color)
                    Text(log.note.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
