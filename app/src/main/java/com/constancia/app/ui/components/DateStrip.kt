package com.constancia.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private const val PAST_DAYS = 60
private const val FUTURE_DAYS = 14
private const val LEADING_VISIBLE = 3 // días visibles a la izquierda del seleccionado

/** Tira horizontal de días para navegar y corregir registros pasados. */
@Composable
fun DateStrip(
    selected: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val start = remember(today) { today.minusDays(PAST_DAYS.toLong()) }
    val count = PAST_DAYS + FUTURE_DAYS + 1
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = PAST_DAYS - LEADING_VISIBLE)

    LaunchedEffect(selected, start) {
        val index = ChronoUnit.DAYS.between(start, selected).toInt()
        if (index in 0 until count) {
            val visible = listState.layoutInfo.visibleItemsInfo.map { it.index }
            // Solo desplaza si el día no está a la vista (p. ej. al pulsar "Ir a hoy").
            if (index !in visible.drop(1).dropLast(1)) {
                listState.animateScrollToItem((index - LEADING_VISIBLE).coerceAtLeast(0))
            }
        }
    }

    LazyRow(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(count = count, key = { it }) { index ->
            val date = start.plusDays(index.toLong())
            DayCell(
                date = date,
                isSelected = date == selected,
                isToday = date == today,
                onClick = { onSelect(date) },
            )
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, isSelected: Boolean, isToday: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (isSelected) colors.primary else colors.surfaceContainerLow,
        label = "dayCell",
    )
    val content = if (isSelected) colors.onPrimary else colors.onSurface
    val shape = RoundedCornerShape(16.dp)
    val description = date.formatFull()

    Surface(
        onClick = onClick,
        shape = shape,
        color = container,
        modifier = Modifier
            .widthIn(min = 48.dp)
            .then(if (isToday && !isSelected) Modifier.border(1.5.dp, colors.primary, shape) else Modifier)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = isSelected
            },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 8.dp),
        ) {
            Text(
                text = date.dayOfWeek.narrowName(),
                style = MaterialTheme.typography.labelSmall,
                color = if (isSelected) content else colors.onSurfaceVariant,
            )
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = if (isSelected) content else Color.Unspecified,
            )
        }
    }
}
