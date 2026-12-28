package com.constancia.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.constancia.app.R
import com.constancia.app.domain.model.DayPart
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.RepeatRule
import com.constancia.app.domain.model.TaskPriority
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

private val fullFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)
private val mediumFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

fun LocalDate.formatFull(): String = fullFormatter.withLocale(Locale.getDefault()).format(this)
    .replaceFirstChar { it.titlecase(Locale.getDefault()) }

fun LocalDate.formatMedium(): String = mediumFormatter.withLocale(Locale.getDefault()).format(this)

fun DayOfWeek.narrowName(): String = getDisplayName(TextStyle.NARROW, Locale.getDefault())

fun DayOfWeek.shortName(): String = getDisplayName(TextStyle.SHORT, Locale.getDefault())

/** "Hoy" / "Ayer" / "Mañana" / fecha media. */
@Composable
@ReadOnlyComposable
fun relativeDayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.date_today)
    today.minusDays(1) -> stringResource(R.string.date_yesterday)
    today.plusDays(1) -> stringResource(R.string.date_tomorrow)
    else -> date.formatMedium()
}

@Composable
@ReadOnlyComposable
fun frequencyLabel(frequency: HabitFrequency): String = when (frequency) {
    HabitFrequency.Daily -> stringResource(R.string.freq_daily)
    is HabitFrequency.SpecificDays -> frequency.days.sorted().joinToString(" · ") { it.shortName() }
    is HabitFrequency.TimesPerWeek ->
        pluralStringResource(R.plurals.freq_times_per_week, frequency.times, frequency.times)
}

@Composable
@ReadOnlyComposable
fun priorityLabel(priority: TaskPriority): String = stringResource(
    when (priority) {
        TaskPriority.LOW -> R.string.priority_low
        TaskPriority.MEDIUM -> R.string.priority_medium
        TaskPriority.HIGH -> R.string.priority_high
    },
)

@Composable
@ReadOnlyComposable
fun priorityColor(priority: TaskPriority): Color = when (priority) {
    TaskPriority.LOW -> MaterialTheme.colorScheme.outline
    TaskPriority.MEDIUM -> MaterialTheme.colorScheme.tertiary
    TaskPriority.HIGH -> MaterialTheme.colorScheme.error
}

/** El DatePicker de Material 3 trabaja con milisegundos UTC a medianoche. */
fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

fun Long.utcMillisToLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/** "3 de 8 vasos" / "10 de 30 min". */
@Composable
@ReadOnlyComposable
fun amountText(habit: Habit, amount: Int): String =
    stringResource(R.string.amount_of, amount, habit.targetOrOne, unitText(habit)).trim()

@Composable
@ReadOnlyComposable
fun unitText(habit: Habit): String =
    if (habit.kind == HabitKind.TIME) stringResource(R.string.unit_minutes) else habit.unit.orEmpty()

@Composable
@ReadOnlyComposable
fun repeatLabel(rule: RepeatRule?): String = stringResource(
    when (rule) {
        null -> R.string.repeat_none
        RepeatRule.DAILY -> R.string.repeat_daily
        RepeatRule.WEEKDAYS -> R.string.repeat_weekdays
        RepeatRule.WEEKLY -> R.string.repeat_weekly
        RepeatRule.MONTHLY -> R.string.repeat_monthly
        RepeatRule.YEARLY -> R.string.repeat_yearly
    },
)

@Composable
@ReadOnlyComposable
fun dayPartLabel(part: DayPart): String = stringResource(
    when (part) {
        DayPart.MORNING -> R.string.part_morning
        DayPart.AFTERNOON -> R.string.part_afternoon
        DayPart.NIGHT -> R.string.part_night
        DayPart.ANY -> R.string.part_any
    },
)

/** Qué es el hábito en una línea: "8 vasos · Todos los días", "A evitar". */
@Composable
@ReadOnlyComposable
fun habitGoalLabel(habit: Habit): String = when {
    habit.kind == HabitKind.AVOID -> stringResource(R.string.kind_avoid)
    habit.hasAmount -> "${habit.targetOrOne} ${unitText(habit)}".trim() + " · " + frequencyLabel(habit.frequency)
    else -> frequencyLabel(habit.frequency)
}

/** Cada cuánto se suma con un toque: solo si llegar al objetivo a toques es razonable. */
val Habit.countsByTap: Boolean get() = kind == HabitKind.COUNT && targetOrOne <= 12
