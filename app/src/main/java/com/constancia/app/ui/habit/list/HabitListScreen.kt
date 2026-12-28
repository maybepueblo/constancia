package com.constancia.app.ui.habit.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.constancia.app.R
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.usecase.habit.DeleteHabitUseCase
import com.constancia.app.domain.usecase.habit.MoveHabitUseCase
import com.constancia.app.domain.usecase.habit.ObserveActiveHabitsUseCase
import com.constancia.app.domain.usecase.habit.ObserveArchivedHabitsUseCase
import com.constancia.app.domain.usecase.habit.RestoreHabitUseCase
import com.constancia.app.ui.components.EmptyState
import com.constancia.app.ui.components.HabitIcon
import com.constancia.app.ui.components.formatMedium
import com.constancia.app.ui.components.habitGoalLabel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HabitListViewModel @Inject constructor(
    observeActiveHabits: ObserveActiveHabitsUseCase,
    observeArchivedHabits: ObserveArchivedHabitsUseCase,
    private val restoreHabit: RestoreHabitUseCase,
    private val moveHabit: MoveHabitUseCase,
    private val deleteHabit: DeleteHabitUseCase,
) : ViewModel() {
    val habits: StateFlow<List<Habit>?> =
        observeActiveHabits().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val archived: StateFlow<List<Habit>> =
        observeArchivedHabits().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun restore(id: Long) {
        viewModelScope.launch { restoreHabit(id) }
    }

    fun move(id: Long, delta: Int) {
        val ids = habits.value?.map { it.id } ?: return
        viewModelScope.launch { moveHabit(ids, id, delta) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { deleteHabit(id) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitListScreen(
    onOpenHabit: (Long) -> Unit,
    onNewHabit: () -> Unit,
    viewModel: HabitListViewModel = hiltViewModel(),
) {
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val archived by viewModel.archived.collectAsStateWithLifecycle()
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var reordering by rememberSaveable { mutableStateOf(false) }
    var deletingId by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.habits_title)) },
                actions = {
                    if (reordering || (habits?.size ?: 0) > 1) {
                        TextButton(onClick = { reordering = !reordering }) {
                            Text(stringResource(if (reordering) R.string.action_done else R.string.habits_reorder))
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onNewHabit) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.editor_new_title))
            }
        },
    ) { padding ->
        val list = habits ?: return@Scaffold
        if (list.isEmpty() && archived.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.Repeat,
                title = stringResource(R.string.habits_empty_title),
                body = stringResource(R.string.habits_empty_body),
                modifier = Modifier.padding(padding),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = padding.calculateTopPadding()),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = padding.calculateBottomPadding() + 88.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(list, key = { it.id }) { habit ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.animateItem()) {
                        HabitListItem(habit, onClick = { onOpenHabit(habit.id) }, modifier = Modifier.weight(1f))
                        if (reordering) {
                            IconButton(
                                onClick = { viewModel.move(habit.id, -1) },
                                enabled = habit.id != list.first().id,
                            ) {
                                Icon(
                                    Icons.Filled.KeyboardArrowUp,
                                    contentDescription = stringResource(R.string.habit_move_up, habit.name),
                                )
                            }
                            IconButton(
                                onClick = { viewModel.move(habit.id, 1) },
                                enabled = habit.id != list.last().id,
                            ) {
                                Icon(
                                    Icons.Filled.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.habit_move_down, habit.name),
                                )
                            }
                        }
                    }
                }
                if (archived.isNotEmpty()) {
                    item(key = "archivedHeader") {
                        TextButton(onClick = { showArchived = !showArchived }) {
                            Icon(
                                if (showArchived) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = null,
                            )
                            Text("${stringResource(R.string.habits_archived)} (${archived.size})")
                        }
                    }
                    if (showArchived) {
                        items(archived, key = { "archived-${it.id}" }) { habit ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.animateItem(),
                            ) {
                                HabitListItem(
                                    habit,
                                    onClick = { onOpenHabit(habit.id) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .alpha(0.6f),
                                )
                                TextButton(onClick = { viewModel.restore(habit.id) }) {
                                    Text(stringResource(R.string.habit_restore))
                                }
                                IconButton(onClick = { deletingId = habit.id }) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = stringResource(R.string.habit_delete_forever, habit.name),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    archived.firstOrNull { it.id == deletingId }?.let { habit ->
        DeleteHabitDialog(
            name = habit.name,
            onDismiss = { deletingId = null },
            onConfirm = {
                viewModel.delete(habit.id)
                deletingId = null
            },
        )
    }
}

/** Borrar es irreversible: se confirma y se recuerda que archivar conserva el historial. */
@Composable
private fun DeleteHabitDialog(name: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.habit_delete_title, name)) },
        text = { Text(stringResource(R.string.habit_delete_body)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text(stringResource(R.string.action_delete)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun HabitListItem(habit: Habit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = Color(habit.colorArgb)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        HabitIcon(habit)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                habit.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(habit.category, habitGoalLabel(habit)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.habit_since, habit.startDate.formatMedium()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
