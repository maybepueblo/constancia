package com.constancia.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.constancia.app.R
import com.constancia.app.core.color.ColorMath
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitDayItem
import com.constancia.app.domain.model.HabitKind

/**
 * Fila de hábito en Inicio. El toque hace lo natural en cada tipo (marcar, sumar uno, cronometrar);
 * la pulsación larga abre las opciones.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HabitCheckRow(
    item: HabitDayItem,
    enabled: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    timerRunning: Boolean = false,
) {
    val habitColor = Color(item.habit.colorArgb)
    val tint = habitTint(item.habit.colorArgb)
    val shape = RoundedCornerShape(24.dp)
    val stateText = habitStateText(item)
    val containerColor by animateColorAsState(
        targetValue = if (item.isDone) habitColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerLow,
        label = "habitContainer",
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor)
            .combinedClickable(
                enabled = enabled,
                onClickLabel = stringResource(R.string.a11y_toggle_habit),
                onLongClickLabel = stringResource(R.string.a11y_more_options),
                onClick = onTap,
                onLongClick = onLongPress,
            )
            .semantics { stateDescription = stateText }
            .padding(12.dp),
    ) {
        HabitIcon(item.habit)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = item.habit.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (item.streakDays > 1 && !item.isAvoid) StreakTag(item.streakDays, tint)
                Text(
                    text = habitSubtitle(item),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        CheckBubble(item, timerRunning, habitColor, tint, enabled, onTap)
    }
}

/** Color del hábito para iconos y trazos: el elegido, aclarado u oscurecido si no se distinguiría. */
@Composable
fun habitTint(colorArgb: Int): Color {
    val surface = MaterialTheme.colorScheme.surfaceContainerLow.toArgb()
    return remember(colorArgb, surface) { Color(ColorMath.ensureContrast(colorArgb, surface, 3.0)) }
}

/** Icono del hábito en su color, igual en toda la app. */
@Composable
fun HabitIcon(iconKey: String, colorArgb: Int, modifier: Modifier = Modifier) {
    val color = Color(colorArgb)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(46.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(color.copy(alpha = 0.18f)),
    ) {
        Icon(HabitIcons.get(iconKey), contentDescription = null, tint = habitTint(colorArgb))
    }
}

@Composable
fun HabitIcon(habit: Habit, modifier: Modifier = Modifier) = HabitIcon(habit.iconKey, habit.colorArgb, modifier)

@Composable
private fun StreakTag(days: Int, color: Color) {
    val label = daysText(days)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics { stateDescription = label },
    ) {
        Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Text(days.toString(), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun habitSubtitle(item: HabitDayItem): String {
    val week = item.weekProgress
    return when {
        item.isJustified -> stringResource(R.string.habit_justified)
        item.isRelapsed -> stringResource(R.string.avoid_relapsed)
        item.isAvoid -> pluralStringResource(R.plurals.avoid_clean_days, item.streakDays, item.streakDays)
        item.habit.hasAmount -> amountText(item.habit, item.amount)
        week != null && week.target > 0 -> stringResource(R.string.habit_week_progress, week.done, week.target)
        !item.note.isNullOrBlank() -> item.note
        else -> item.habit.category ?: frequencyLabel(item.habit.frequency)
    }
}

@Composable
private fun habitStateText(item: HabitDayItem): String = when {
    item.isJustified -> stringResource(R.string.a11y_justified)
    item.isAvoid -> habitSubtitle(item)
    item.isDone -> stringResource(R.string.a11y_done)
    item.habit.hasAmount && item.amount > 0 -> amountText(item.habit, item.amount)
    else -> stringResource(R.string.a11y_pending)
}

@Composable
private fun CheckBubble(
    item: HabitDayItem,
    timerRunning: Boolean,
    color: Color,
    tint: Color,
    enabled: Boolean,
    onTap: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val scheme = MaterialTheme.colorScheme
    val filled = item.isDone || item.isRelapsed
    val fillColor = if (item.isRelapsed) scheme.error else color
    val scale by animateFloatAsState(
        targetValue = if (filled || reduceMotion) 1f else 0.9f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "checkScale",
    )
    val background by animateColorAsState(
        targetValue = when {
            filled -> fillColor
            item.isJustified -> scheme.surfaceVariant
            item.isAvoid -> color.copy(alpha = 0.18f)
            else -> Color.Transparent
        },
        label = "checkBackground",
    )
    val ring by animateFloatAsState(item.amountProgress, label = "amountRing")
    val icon: ImageVector? = when {
        item.isRelapsed -> Icons.Filled.Close
        item.isDone || (item.isAvoid && !item.isJustified) -> Icons.Filled.Check
        item.isJustified -> Icons.Filled.Shield
        item.habit.kind == HabitKind.TIME -> if (timerRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow
        item.habit.kind == HabitKind.COUNT -> Icons.Filled.Add
        else -> null
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(background)
            .then(
                if (item.habit.hasAmount || item.isAvoid || filled) {
                    Modifier
                } else {
                    Modifier.border(2.5.dp, scheme.outline, CircleShape)
                },
            )
            .clickable(
                enabled = enabled,
                onClickLabel = stringResource(R.string.a11y_toggle_habit),
                role = Role.Button,
                onClick = onTap,
            ),
    ) {
        if (item.habit.hasAmount && !item.isDone && !item.isJustified) {
            ProgressRing(
                progress = { ring },
                color = tint,
                trackColor = scheme.surfaceContainerHighest,
                thickness = 4.dp,
                modifier = Modifier.size(44.dp),
            )
        }
        if (icon != null) {
            Icon(
                icon,
                contentDescription = stringResource(R.string.cd_habit_toggle, item.habit.name),
                tint = when {
                    filled -> readableOn(fillColor)
                    item.isJustified -> scheme.onSurfaceVariant
                    else -> tint
                },
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
