package com.constancia.app.ui.journal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.constancia.app.R
import com.constancia.app.domain.model.JournalEntry
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.usecase.habit.ObserveJournalUseCase
import com.constancia.app.ui.components.EmptyState
import com.constancia.app.ui.components.HabitIcon
import com.constancia.app.ui.components.formatFull
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.text.Normalizer
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject

/** Busca sin distinguir mayúsculas ni tildes, en la nota y en el nombre del hábito. Todas las palabras. */
object JournalSearch {
    private val marks = Regex("\\p{Mn}+")

    private fun fold(text: String): String =
        marks.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase(Locale.ROOT)

    fun filter(entries: List<JournalEntry>, query: String): List<JournalEntry> {
        val words = fold(query).split(" ").filter { it.isNotBlank() }
        if (words.isEmpty()) return entries
        return entries.filter { e ->
            val text = fold(e.note + " " + e.habitName)
            words.all { it in text }
        }
    }
}

@HiltViewModel
class JournalViewModel @Inject constructor(observeJournal: ObserveJournalUseCase) : ViewModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Notas por día, de más nueva a más antigua; null mientras carga. */
    val days: StateFlow<List<Pair<LocalDate, List<JournalEntry>>>?> =
        combine(observeJournal(), _query) { entries, q -> JournalSearch.filter(entries, q).groupBy { it.date }.toList() }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onQueryChange(value: String) {
        _query.value = value
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalScreen(onBack: () -> Unit, onOpenHabit: (Long) -> Unit, viewModel: JournalViewModel = hiltViewModel()) {
    val days by viewModel.days.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.journal_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onQueryChange,
                placeholder = { Text(stringResource(R.string.journal_search)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = if (query.isEmpty()) {
                    null
                } else {
                    {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.journal_clear))
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )
            val list = days ?: return@Column
            if (list.isEmpty()) {
                EmptyState(
                    icon = Icons.Outlined.EditNote,
                    title = stringResource(if (query.isBlank()) R.string.journal_empty_title else R.string.journal_no_results),
                    body = stringResource(if (query.isBlank()) R.string.journal_empty_body else R.string.journal_no_results_body),
                )
                return@Column
            }
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                list.forEach { (date, entries) ->
                    item(key = "day-$date") {
                        Text(
                            date.formatFull(),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(start = 4.dp, top = 12.dp),
                        )
                    }
                    items(entries, key = { "${it.date}-${it.habitId}" }) { entry ->
                        EntryCard(entry, onClick = { onOpenHabit(entry.habitId) })
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryCard(entry: JournalEntry, onClick: () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        HabitIcon(entry.iconKey, entry.colorArgb)
        Column(Modifier.weight(1f)) {
            val state = when (entry.status) {
                LogStatus.DONE -> null
                LogStatus.SKIPPED -> stringResource(R.string.habit_justified)
                LogStatus.PARTIAL -> stringResource(R.string.a11y_partial)
                LogStatus.RELAPSED -> stringResource(R.string.avoid_relapsed)
            }
            Text(
                listOfNotNull(entry.habitName, state).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(entry.note, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
