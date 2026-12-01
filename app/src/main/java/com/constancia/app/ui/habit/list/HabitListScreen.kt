package com.constancia.app.ui.habit.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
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
import com.constancia.app.domain.usecase.habit.ObserveActiveHabitsUseCase
import com.constancia.app.domain.usecase.habit.ObserveArchivedHabitsUseCase
import com.constancia.app.domain.usecase.habit.RestoreHabitUseCase
import com.constancia.app.ui.components.EmptyState
import com.constancia.app.ui.components.HabitIcons
import com.constancia.app.ui.components.formatMedium
import com.constancia.app.ui.components.frequencyLabel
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
) : ViewModel() {
    val habits: StateFlow<List<Habit>?> =
        observeActiveHabits().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val archived: StateFlow<List<Habit>> =
        observeArchivedHabits().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun restore(id: Long) {
        viewModelScope.launch { restoreHabit(id) }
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

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.habits_title)) }) },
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
                    HabitListItem(habit, onClick = { onOpenHabit(habit.id) }, modifier = Modifier.animateItem())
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
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitListItem(habit: Habit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = Color(habit.colorArgb)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.18f)),
        ) {
            Icon(HabitIcons.get(habit.iconKey), contentDescription = null, tint = color)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                habit.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(habit.category, frequencyLabel(habit.frequency)).joinToString(" · "),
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
