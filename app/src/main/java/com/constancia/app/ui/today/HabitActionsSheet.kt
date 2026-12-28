package com.constancia.app.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.constancia.app.R
import com.constancia.app.domain.model.HabitDayItem
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.JustificationPolicy
import com.constancia.app.ui.components.HabitIcon
import com.constancia.app.ui.components.ProgressBar
import com.constancia.app.ui.components.amountText
import com.constancia.app.ui.components.formatFull

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitActionsSheet(
    state: HabitActionsState,
    onDismiss: () -> Unit,
    onSaveNote: (String) -> Unit,
    onAddAmount: (delta: Int) -> Unit,
    onSetAmount: (amount: Int) -> Unit,
    onStartTimer: () -> Unit,
    onToggleRelapse: () -> Unit,
    onJustify: (note: String) -> Unit,
    onRemoveJustification: () -> Unit,
    onEditHabit: () -> Unit,
    onViewStats: () -> Unit,
) {
    val item = state.item
    val habitColor = Color(item.habit.colorArgb)
    val completesWithNote = item.habit.kind == HabitKind.CHECK && !item.isDone && !item.isJustified
    var note by rememberSaveable(item.habit.id, state.date) { mutableStateOf(item.note.orEmpty()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HabitIcon(item.habit)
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

            if (item.habit.hasAmount) {
                AmountSection(
                    item = item,
                    onAdd = onAddAmount,
                    onSet = onSetAmount,
                    onStartTimer = onStartTimer.takeIf { state.canTime },
                )
            }
            if (item.isAvoid) {
                Text(
                    pluralStringResource(R.plurals.avoid_clean_days, item.streakDays, item.streakDays),
                    style = MaterialTheme.typography.headlineSmall,
                )
                FilledTonalButton(onClick = onToggleRelapse, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(if (item.isRelapsed) R.string.avoid_undo_relapse else R.string.avoid_log_relapse))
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
                        if (completesWithNote) R.string.habit_complete_with_note else R.string.habit_save_note,
                    ),
                )
            }

            // Justificar día (no aplica si ya está cumplido ni en lo que se evita)
            if (!item.isDone && !item.isAvoid) {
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
                        onClick = { onJustify(note) },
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

/** Cantidad del día: sumar de golpe, escribir el número exacto o cronometrar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AmountSection(
    item: HabitDayItem,
    onAdd: (Int) -> Unit,
    onSet: (Int) -> Unit,
    onStartTimer: (() -> Unit)?,
) {
    // Se rellena solo cuando la cantidad cambia desde los botones, no mientras se escribe.
    var draft by rememberSaveable(item.amount) { mutableStateOf(if (item.amount == 0) "" else item.amount.toString()) }
    val typed = draft.toIntOrNull() ?: 0
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(amountText(item.habit, item.amount), style = MaterialTheme.typography.headlineSmall)
        ProgressBar(
            progress = { item.amountProgress },
            color = Color(item.habit.colorArgb),
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val steps = if (item.habit.targetOrOne > 100) listOf(-10, 10, 50, 100) else listOf(-1, 1, 5, 10)
            steps.forEach { step ->
                SuggestionChip(
                    onClick = { onAdd(step) },
                    enabled = step > 0 || item.amount > 0,
                    label = { Text(if (step > 0) "+$step" else "−${-step}") },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draft,
                onValueChange = { text -> draft = text.filter { it.isDigit() }.take(6) },
                label = { Text(stringResource(R.string.amount_exact)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSet(typed) }),
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(onClick = { onSet(typed) }, enabled = typed != item.amount) {
                Text(stringResource(R.string.action_save))
            }
        }
        if (onStartTimer != null) {
            Button(onClick = onStartTimer, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.timer_start))
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
    }
}
