package com.constancia.app.ui.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.constancia.app.R
import com.constancia.app.core.time.TimeProvider
import com.constancia.app.core.time.observeToday
import com.constancia.app.domain.repository.HabitRepository
import com.constancia.app.domain.stats.HabitStatsCalculator
import com.constancia.app.domain.stats.HabitWeek
import com.constancia.app.domain.stats.Pattern
import com.constancia.app.domain.stats.PatternsCalculator
import com.constancia.app.domain.stats.WeeklySummary
import com.constancia.app.domain.stats.WeeklySummaryCalculator
import com.constancia.app.ui.components.HabitIcon
import com.constancia.app.ui.components.ProgressBar
import com.constancia.app.ui.components.SectionHeader
import com.constancia.app.ui.components.StatTile
import com.constancia.app.ui.components.formatMedium
import com.constancia.app.ui.components.percentText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs

data class InsightsState(
    val summary: WeeklySummary,
    val patterns: List<Pattern>,
    val canGoBack: Boolean,
)

@HiltViewModel
class InsightsViewModel @Inject constructor(habits: HabitRepository, time: TimeProvider) : ViewModel() {

    /** Semanas hacia atrás; 0 = la actual. */
    private val offset = MutableStateFlow(0L)

    private val source = combine(habits.observeActiveHistories(), time.observeToday()) { h, today -> h to today }

    // Los patrones son lo más caro y no dependen de la semana que se mira.
    private val patterns = source.map { (h, today) -> PatternsCalculator.compute(h, today) }.distinctUntilChanged()

    val state: StateFlow<InsightsState?> = combine(source, patterns, offset) { (histories, today), found, weeks ->
        val start = HabitStatsCalculator.weekStart(today).minusWeeks(weeks)
        val first = histories.minOfOrNull { it.habit.startDate } ?: today
        InsightsState(
            summary = WeeklySummaryCalculator.compute(histories, start, today),
            patterns = found,
            canGoBack = first.isBefore(start),
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun previousWeek() {
        offset.value++
    }

    fun nextWeek() {
        if (offset.value > 0) offset.value--
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsScreen(onBack: () -> Unit, onOpenHabit: (Long) -> Unit, viewModel: InsightsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.summary_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        val ready = state
        if (ready == null) {
            LinearProgressIndicator(
                Modifier
                    .padding(padding)
                    .fillMaxWidth(),
            )
            return@Scaffold
        }
        val summary = ready.summary
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "week") {
                WeekPicker(summary, ready.canGoBack, viewModel::previousWeek, viewModel::nextWeek)
            }
            item(key = "headline") { Headline(summary) }
            item(key = "habitsHeader") { SectionHeader(stringResource(R.string.summary_by_habit)) }
            items(summary.habits, key = { "habit-${it.habit.id}" }) { week ->
                HabitWeekRow(week, onClick = { onOpenHabit(week.habit.id) })
            }
            item(key = "patternsHeader") { SectionHeader(stringResource(R.string.patterns_title)) }
            if (ready.patterns.isEmpty()) {
                item(key = "patternsEmpty") {
                    Text(
                        stringResource(R.string.patterns_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            } else {
                items(ready.patterns) { PatternCard(it) }
                item(key = "patternsNote") {
                    Text(
                        stringResource(R.string.patterns_note, PatternsCalculator.WEEKS),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekPicker(summary: WeeklySummary, canGoBack: Boolean, onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious, enabled = canGoBack) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.summary_previous_week))
        }
        Text(
            if (summary.isCurrent) {
                stringResource(R.string.summary_this_week)
            } else {
                stringResource(
                    R.string.summary_range,
                    summary.weekStart.formatMedium(),
                    summary.weekStart.plusDays(6).formatMedium(),
                )
            },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onNext, enabled = !summary.isCurrent) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.summary_next_week))
        }
    }
}

@Composable
private fun Headline(summary: WeeklySummary) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(20.dp),
        ) {
            val on = MaterialTheme.colorScheme.onPrimaryContainer
            Text(percentText(summary.rate), style = MaterialTheme.typography.displayMedium, color = on)
            val change = summary.changePoints
            Text(
                when {
                    summary.rate == null -> stringResource(R.string.summary_nothing)
                    change == null -> stringResource(R.string.summary_first)
                    change > 0 -> stringResource(R.string.summary_better, change)
                    change < 0 -> stringResource(R.string.summary_worse, abs(change))
                    else -> stringResource(R.string.summary_same)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = on,
            )
            summary.best?.let {
                Text(stringResource(R.string.summary_best, it.habit.name), style = MaterialTheme.typography.bodyMedium, color = on)
            }
            summary.worst?.let {
                Text(stringResource(R.string.summary_focus, it.habit.name), style = MaterialTheme.typography.bodyMedium, color = on)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(
                stringResource(R.string.summary_days_label),
                stringResource(R.string.summary_days_value, summary.completeDays),
                Modifier.weight(1f),
            )
            StatTile(stringResource(R.string.progress_total_completions), summary.completions.toString(), Modifier.weight(1f))
        }
    }
}

@Composable
private fun HabitWeekRow(week: HabitWeek, onClick: () -> Unit) {
    val color = Color(week.habit.colorArgb)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        HabitIcon(week.habit)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(week.habit.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            ProgressBar(
                progress = { week.rate ?: 0f },
                color = color,
                thickness = 8.dp,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(percentText(week.rate), style = MaterialTheme.typography.titleSmall)
            if (week.previousRate != null) {
                Text(
                    stringResource(R.string.summary_before, percentText(week.previousRate)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PatternCard(pattern: Pattern) {
    Text(
        when (pattern) {
            is Pattern.WeakDay -> if (pattern.habit == null) {
                stringResource(R.string.pattern_weak_day, pattern.day.plural(), pattern.rate, pattern.average)
            } else {
                stringResource(R.string.pattern_weak_day_habit, pattern.habit.name, pattern.day.plural(), pattern.rate, pattern.average)
            }
            is Pattern.StrongDay ->
                stringResource(R.string.pattern_strong_day, pattern.day.plural(), pattern.rate, pattern.average)
            is Pattern.Together ->
                stringResource(R.string.pattern_together, pattern.first.name, pattern.second.name, pattern.with, pattern.without)
            is Pattern.Trend -> stringResource(
                if (pattern.now > pattern.before) R.string.pattern_trend_up else R.string.pattern_trend_down,
                pattern.habit.name,
                pattern.before,
                pattern.now,
            )
        },
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(16.dp),
    )
}

/** "lunes", "sábados": en español solo el fin de semana cambia en plural. */
private fun DayOfWeek.plural(): String {
    val name = getDisplayName(TextStyle.FULL, Locale.getDefault())
    return if (name.endsWith("s")) name else name + "s"
}
