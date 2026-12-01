package com.constancia.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.constancia.app.R
import com.constancia.app.domain.model.HabitDayItem

/**
 * Fila de hábito para la pantalla Hoy: toque = marcar/desmarcar, pulsación larga = nota/justificar.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HabitCheckRow(
    item: HabitDayItem,
    enabled: Boolean,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val habitColor = Color(item.habit.colorArgb)
    val shape = RoundedCornerShape(20.dp)
    val doneLabel = stringResource(R.string.a11y_done)
    val justifiedLabel = stringResource(R.string.a11y_justified)
    val pendingLabel = stringResource(R.string.a11y_pending)
    val containerColor by animateColorAsState(
        targetValue = if (item.isDone) habitColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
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
                onClick = onToggle,
                onLongClick = onLongPress,
            )
            .semantics {
                stateDescription = when {
                    item.isDone -> doneLabel
                    item.isJustified -> justifiedLabel
                    else -> pendingLabel
                }
            }
            .padding(12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(habitColor.copy(alpha = 0.18f)),
        ) {
            Icon(HabitIcons.get(item.habit.iconKey), contentDescription = null, tint = habitColor)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.habit.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = when {
                item.isJustified -> stringResource(R.string.habit_justified)
                item.weekProgress != null ->
                    stringResource(R.string.habit_week_progress, item.weekProgress.done, item.weekProgress.target)
                !item.note.isNullOrBlank() -> item.note
                else -> item.habit.category ?: frequencyLabel(item.habit.frequency)
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        CheckBubble(
            checked = item.isDone,
            justified = item.isJustified,
            color = habitColor,
            enabled = enabled,
            contentDescription = stringResource(R.string.cd_habit_toggle, item.habit.name),
            onToggle = onToggle,
        )
    }
}

@Composable
private fun CheckBubble(
    checked: Boolean,
    justified: Boolean,
    color: Color,
    enabled: Boolean,
    contentDescription: String,
    onToggle: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val scale by animateFloatAsState(
        targetValue = if (checked || reduceMotion) 1f else 0.88f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "checkScale",
    )
    val background by animateColorAsState(
        targetValue = when {
            checked -> color
            justified -> MaterialTheme.colorScheme.surfaceVariant
            else -> Color.Transparent
        },
        label = "checkBackground",
    )
    val outline = if (checked) color else MaterialTheme.colorScheme.outline

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(40.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(background)
            .border(2.dp, outline, CircleShape)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() }),
    ) {
        when {
            checked -> Icon(Icons.Filled.Check, contentDescription = contentDescription, tint = Color.White)
            justified -> Icon(
                Icons.Filled.Shield,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            else -> Box(Modifier.size(1.dp)) // espacio táctil sin icono
        }
    }
}
