package com.constancia.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.constancia.app.R
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.LogStatus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Calendario mensual de un hábito: cumplidos (relleno), justificados (anillo), fallos (punto).
 * Tocar un día entre la fecha de inicio y hoy lo marca/desmarca.
 */
@Composable
fun MonthCalendar(
    month: YearMonth,
    today: LocalDate,
    habit: Habit,
    statusByDate: Map<LocalDate, LogStatus>,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    /** Frecuencia vigente cada día; null = en pausa. */
    frequencyAt: (LocalDate) -> HabitFrequency? = { habit.frequency },
) {
    val color = Color(habit.colorArgb)
    val canGoNext = month.isBefore(YearMonth.from(today))
    val canGoPrev = month.isAfter(YearMonth.from(habit.startDate))

    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrevious, enabled = canGoPrev) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.calendar_prev))
            }
            Text(
                text = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault()))
                    .replaceFirstChar { it.titlecase(Locale.getDefault()) },
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onNext, enabled = canGoNext) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.calendar_next))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            DayOfWeek.entries.forEach { day ->
                Text(
                    day.narrowName(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        val first = month.atDay(1)
        val leading = first.dayOfWeek.value - 1
        val totalCells = leading + month.lengthOfMonth()
        val rows = (totalCells + 6) / 7
        for (row in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val dayNumber = row * 7 + col - leading + 1
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .padding(3.dp),
                    ) {
                        if (dayNumber in 1..month.lengthOfMonth()) {
                            val date = month.atDay(dayNumber)
                            val frequency = frequencyAt(date)
                            val weekly = frequency is HabitFrequency.TimesPerWeek
                            CalendarDay(
                                date = date,
                                status = statusByDate[date],
                                isToday = date == today,
                                inRange = !date.isBefore(habit.startDate) && !date.isAfter(today),
                                scheduled = frequency?.isScheduledOn(date.dayOfWeek) == true,
                                showMissed = !weekly,
                                color = color,
                                onClick = { onDayClick(date) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDay(
    date: LocalDate,
    status: LogStatus?,
    isToday: Boolean,
    inRange: Boolean,
    scheduled: Boolean,
    showMissed: Boolean,
    color: Color,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val background = when (status) {
        LogStatus.DONE -> color
        LogStatus.SKIPPED -> colors.surfaceContainerHigh
        LogStatus.PARTIAL -> color.copy(alpha = 0.3f)
        LogStatus.RELAPSED -> colors.errorContainer
        null -> Color.Transparent
    }
    val textColor = when {
        status == LogStatus.DONE -> readableOn(color)
        status == LogStatus.RELAPSED -> colors.onErrorContainer
        !scheduled -> colors.onSurfaceVariant.copy(alpha = 0.6f)
        else -> colors.onSurface
    }
    val missed = showMissed && inRange && scheduled && status == null && !isToday
    val stateText = when {
        status == LogStatus.DONE -> stringResource(R.string.a11y_done)
        status == LogStatus.SKIPPED -> stringResource(R.string.a11y_justified)
        status == LogStatus.PARTIAL -> stringResource(R.string.a11y_partial)
        status == LogStatus.RELAPSED -> stringResource(R.string.avoid_relapsed)
        missed -> stringResource(R.string.a11y_missed)
        else -> null
    }
    val todayText = if (isToday) stringResource(R.string.date_today) else null
    val description = listOfNotNull(todayText, date.formatFull(), stateText).joinToString(", ")

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .alpha(if (inRange) 1f else 0.35f)
            .clip(CircleShape)
            .background(background)
            .then(
                when {
                    isToday -> Modifier.border(2.dp, colors.primary, CircleShape)
                    status == LogStatus.SKIPPED -> Modifier.border(1.5.dp, colors.outline, CircleShape)
                    else -> Modifier
                },
            )
            .clickable(enabled = inRange, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        Text(
            date.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
            color = textColor,
        )
        if (missed) {
            Box(
                Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(colors.error.copy(alpha = 0.7f)),
            )
        } else {
            Spacer(Modifier.size(4.dp))
        }
    }
}
