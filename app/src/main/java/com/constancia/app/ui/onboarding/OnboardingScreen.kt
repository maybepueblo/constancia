package com.constancia.app.ui.onboarding

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.constancia.app.R
import com.constancia.app.core.color.ThemePalette
import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.model.DayPart
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.stats.WidgetPose
import com.constancia.app.domain.usecase.habit.SaveHabitUseCase
import com.constancia.app.domain.usecase.settings.UpdatePreferencesUseCase
import com.constancia.app.ui.components.HabitIcon
import com.constancia.app.ui.components.SisyphusScene
import com.constancia.app.ui.components.habitGoalLabel
import com.constancia.app.ui.theme.LocalSceneColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Hábitos de ejemplo: enseñan los distintos tipos y se pueden cambiar después. */
enum class StarterHabit(
    @StringRes val label: Int,
    val icon: String,
    val color: Long,
    val kind: HabitKind = HabitKind.CHECK,
    val target: Int? = null,
    @StringRes val unit: Int? = null,
    val frequency: HabitFrequency = HabitFrequency.Daily,
    val part: DayPart = DayPart.ANY,
) {
    WATER(R.string.starter_water, "water_drop", 0xFF1E88E5, HabitKind.COUNT, 8, R.string.starter_water_unit),
    MEDITATE(R.string.starter_meditate, "self_improvement", 0xFF5E35B1, HabitKind.TIME, 10, part = DayPart.MORNING),
    EXERCISE(R.string.starter_exercise, "fitness_center", 0xFFFB8C00, frequency = HabitFrequency.TimesPerWeek(3)),
    STUDY(R.string.starter_study, "school", 0xFF00897B, HabitKind.TIME, 30, part = DayPart.AFTERNOON),
    READ(R.string.starter_read, "local_library", 0xFF6D4C41, HabitKind.COUNT, 10, R.string.starter_read_unit, part = DayPart.NIGHT),
    SLEEP(R.string.starter_sleep, "bedtime", 0xFF546E7A, part = DayPart.NIGHT),
    NO_SMOKING(R.string.starter_no_smoking, "smoke_free", 0xFFE53935, HabitKind.AVOID),
    ;

    fun toHabit(name: String, unitName: String?, start: LocalDate) = Habit(
        name = name, iconKey = icon, colorArgb = color.toInt(), startDate = start, frequency = frequency,
        kind = kind, target = target, unit = unitName, dayPart = part,
    )
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val saveHabit: SaveHabitUseCase,
    private val preferences: UpdatePreferencesUseCase,
    private val time: TimeProvider,
) : ViewModel() {
    val today: LocalDate get() = time.today()
    private var finishing = false

    fun finish(habits: List<Habit>) {
        if (finishing) return
        finishing = true
        viewModelScope.launch {
            habits.forEach { saveHabit(it) }
            preferences.onboardingDone()
        }
    }
}

/** Bienvenida: qué es la app en tres pantallas y unos hábitos para empezar. Se puede saltar. */
@Composable
fun OnboardingScreen(viewModel: OnboardingViewModel = hiltViewModel()) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var picked by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    val resources = LocalContext.current.resources

    fun finish() = viewModel.finish(
        StarterHabit.entries.filter { it.ordinal in picked }.map { s ->
            s.toHabit(resources.getString(s.label), s.unit?.let(resources::getString), viewModel.today)
        },
    )

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(20.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                when (page) {
                    0 -> Intro(WidgetPose.WAVING, 0, R.string.onboarding_1_title, R.string.onboarding_1_body)
                    1 -> Intro(WidgetPose.PUSHING, 12, R.string.onboarding_2_title, R.string.onboarding_2_body)
                    else -> {
                        Text(stringResource(R.string.onboarding_3_title), style = MaterialTheme.typography.headlineMedium)
                        Text(
                            stringResource(R.string.onboarding_3_body),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        StarterHabit.entries.forEach { starter ->
                            StarterRow(starter, starter.ordinal in picked) {
                                picked = if (starter.ordinal in picked) picked - starter.ordinal else picked + starter.ordinal
                            }
                        }
                    }
                }
            }
            Button(
                onClick = { if (page < 2) page++ else finish() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            ) {
                Text(
                    when {
                        page < 2 -> stringResource(R.string.onboarding_next)
                        picked.isEmpty() -> stringResource(R.string.onboarding_start_empty)
                        else -> stringResource(R.string.onboarding_start)
                    },
                )
            }
            if (page < 2) {
                TextButton(onClick = { page = 2 }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.onboarding_skip))
                }
            }
        }
    }
}

@Composable
private fun Intro(pose: WidgetPose, days: Int, @StringRes title: Int, @StringRes body: Int) {
    val (start, end) = ThemePalette.widgetGradient(LocalSceneColor.current.toArgb(), pose)
    Box(
        Modifier
            .fillMaxWidth()
            .height(280.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(Brush.linearGradient(listOf(Color(start), Color(end)))),
    ) { SisyphusScene(pose, days, Modifier.fillMaxSize(), alignEnd = false) }
    Text(stringResource(title), style = MaterialTheme.typography.headlineMedium)
    Text(
        stringResource(body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun StarterRow(starter: StarterHabit, picked: Boolean, onToggle: () -> Unit) {
    val name = stringResource(starter.label)
    val habit = starter.toHabit(name, starter.unit?.let { stringResource(it) }, LocalDate.MIN)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                if (picked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
            )
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .semantics { selected = picked }
            .padding(12.dp),
    ) {
        HabitIcon(habit)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(
                habitGoalLabel(habit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            if (picked) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}
