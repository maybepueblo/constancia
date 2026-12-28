package com.constancia.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.constancia.app.R
import com.constancia.app.domain.model.Task
import java.time.LocalDate
import java.util.Locale

@Composable
fun TaskRow(
    task: Task,
    today: LocalDate,
    onToggle: (Boolean) -> Unit,
    onToggleSubtask: (subtaskId: Long, completed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    showDueDate: Boolean = false,
    onRescheduleTomorrow: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    var expanded by rememberSaveable(task.id) { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    val contentAlpha = if (task.completed) 0.6f else 1f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .animateContentSize()
            .padding(vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 4.dp)) {
            Checkbox(checked = task.completed, onCheckedChange = onToggle)
            Column(
                Modifier
                    .weight(1f)
                    .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (task.completed) TextDecoration.LineThrough else null,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                TaskMetaLine(task = task, today = today, showDueDate = showDueDate)
            }
            if (task.subtasks.isNotEmpty()) {
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        Icons.Filled.ExpandMore,
                        contentDescription = stringResource(R.string.task_toggle_subtasks),
                        modifier = Modifier.rotate(chevronRotation),
                    )
                }
            }
            if (onRescheduleTomorrow != null && !task.completed) {
                IconButton(onClick = onRescheduleTomorrow) {
                    Icon(Icons.Outlined.Update, contentDescription = stringResource(R.string.task_reschedule_tomorrow))
                }
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.action_delete))
                }
            }
        }
        AnimatedVisibility(visible = expanded) {
            Column(Modifier.padding(start = 36.dp, end = 12.dp, bottom = 4.dp)) {
                task.subtasks.forEach { subtask ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = subtask.completed,
                            onCheckedChange = { onToggleSubtask(subtask.id, it) },
                        )
                        Text(
                            text = subtask.title,
                            style = MaterialTheme.typography.bodyMedium,
                            textDecoration = if (subtask.completed) TextDecoration.LineThrough else null,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskMetaLine(task: Task, today: LocalDate, showDueDate: Boolean) {
    val due = task.dueDate
    val isOverdue = !task.completed && due != null && due.isBefore(today)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .align(Alignment.CenterVertically)
                .size(8.dp)
                .clip(CircleShape)
                .background(priorityColor(task.priority)),
        )
        Text(
            text = priorityLabel(task.priority),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when {
            isOverdue -> Text(
                text = stringResource(
                    R.string.task_overdue,
                    relativeDayLabel(due!!, today).lowercase(Locale.getDefault()),
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
            showDueDate && due != null -> Text(
                text = relativeDayLabel(due, today),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        task.repeat?.let { rule ->
            Text(
                text = repeatLabel(rule),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (task.subtasks.isNotEmpty()) {
            Text(
                text = stringResource(R.string.task_subtasks_progress, task.completedSubtasks, task.subtasks.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (task.rescheduleCount > 0 && !task.completed) {
            Text(
                text = pluralStringResource(R.plurals.task_rescheduled_count, task.rescheduleCount, task.rescheduleCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
