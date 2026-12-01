package com.constancia.app.ui.today

import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.constancia.app.R
import com.constancia.app.domain.model.JustificationPolicy
import com.constancia.app.ui.components.HabitIcons
import com.constancia.app.ui.components.formatFull

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitActionsSheet(
    state: HabitActionsState,
    onDismiss: () -> Unit,
    onSaveNote: (String) -> Unit,
    onJustify: () -> Unit,
    onRemoveJustification: () -> Unit,
    onEditHabit: () -> Unit,
    onViewStats: () -> Unit,
) {
    val item = state.item
    val habitColor = Color(item.habit.colorArgb)
    var note by rememberSaveable(item.habit.id, state.date) { mutableStateOf(item.note.orEmpty()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(habitColor.copy(alpha = 0.18f)),
                ) {
                    Icon(HabitIcons.get(item.habit.iconKey), contentDescription = null, tint = habitColor)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(item.habit.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        state.date.formatFull(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Nota (completar con nota / editar nota)
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(280) },
                label = { Text(stringResource(R.string.habit_note_label)) },
                placeholder = { Text(stringResource(R.string.habit_note_placeholder)) },
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { onSaveNote(note) }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(
                        if (item.isDone) R.string.habit_save_note else R.string.habit_complete_with_note,
                    ),
                )
            }

            // Justificar día (no aplica si ya está cumplido)
            if (!item.isDone) {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.habit_justify_title), style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    stringResource(R.string.habit_justify_explanation),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (item.isJustified) {
                    OutlinedButton(onClick = onRemoveJustification, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.habit_unjustify_action))
                    }
                } else {
                    val remaining = state.remainingJustifications
                    Text(
                        text = if (remaining > 0) {
                            pluralStringResource(R.plurals.habit_justifications_left, remaining, remaining)
                        } else {
                            stringResource(R.string.habit_justify_limit, JustificationPolicy.MAX_PER_MONTH)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (remaining > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                    )
                    FilledTonalButton(
                        onClick = onJustify,
                        enabled = remaining > 0,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.habit_justify_action)) }
                }
            }

            Row(modifier = Modifier.align(Alignment.End)) {
                TextButton(onClick = onViewStats) { Text(stringResource(R.string.habit_view_stats)) }
                TextButton(onClick = onEditHabit) { Text(stringResource(R.string.habit_edit)) }
            }
        }
    }
}
