package com.constancia.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.constancia.app.MainActivity
import com.constancia.app.R
import com.constancia.app.domain.usecase.habit.ObserveActiveHabitsUseCase
import com.constancia.app.domain.usecase.settings.ObservePreferencesUseCase
import com.constancia.app.domain.usecase.settings.UpdatePreferencesUseCase
import com.constancia.app.ui.backup.BackupScreen
import com.constancia.app.ui.celebration.MilestoneCelebrationHost
import com.constancia.app.ui.habit.detail.HabitDetailScreen
import com.constancia.app.ui.habit.editor.HabitEditorScreen
import com.constancia.app.ui.habit.list.HabitListScreen
import com.constancia.app.ui.insights.InsightsScreen
import com.constancia.app.ui.journal.JournalScreen
import com.constancia.app.ui.mountain.MountainScreen
import com.constancia.app.ui.onboarding.OnboardingScreen
import com.constancia.app.ui.progress.ProgressScreen
import com.constancia.app.ui.settings.PersonalizationScreen
import com.constancia.app.ui.task.TaskListScreen
import com.constancia.app.ui.today.TodayScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch

// Rutas type-safe (Navigation 2.8 + kotlinx.serialization)
@Serializable data object TodayRoute
@Serializable data object HabitsRoute
@Serializable data object TasksRoute
@Serializable data object ProgressRoute

/** habitId = 0 crea un hábito nuevo. */
@Serializable data class HabitEditorRoute(val habitId: Long = 0L)

@Serializable data class HabitDetailRoute(val habitId: Long)

@Serializable data object BackupRoute

@Serializable data object PersonalizationRoute

@Serializable data object MountainRoute

@Serializable data object InsightsRoute

@Serializable data object JournalRoute

enum class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    @StringRes val label: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    TODAY(TodayRoute, TodayRoute::class, R.string.nav_today, Icons.Filled.Home, Icons.Outlined.Home),
    HABITS(HabitsRoute, HabitsRoute::class, R.string.nav_habits, Icons.Filled.Repeat, Icons.Outlined.Repeat),
    TASKS(TasksRoute, TasksRoute::class, R.string.nav_tasks, Icons.Filled.TaskAlt, Icons.Outlined.TaskAlt),
    PROGRESS(ProgressRoute, ProgressRoute::class, R.string.nav_progress, Icons.Filled.Insights, Icons.Outlined.Insights),
}

private fun NavDestination?.isInHierarchy(route: KClass<*>): Boolean =
    this?.hierarchy?.any { it.hasRoute(route) } ?: false

private fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** ¿Toca la bienvenida? null hasta saberlo. */
@HiltViewModel
class RootViewModel @Inject constructor(
    preferences: ObservePreferencesUseCase,
    observeHabits: ObserveActiveHabitsUseCase,
    updatePreferences: UpdatePreferencesUseCase,
) : ViewModel() {
    init {
        // Quien ya tiene hábitos (actualización o copia restaurada) no necesita la bienvenida nunca más.
        viewModelScope.launch {
            observeHabits().first { it.isNotEmpty() }
            updatePreferences.onboardingDone()
        }
    }

    val showOnboarding: StateFlow<Boolean?> =
        combine(preferences(), observeHabits()) { prefs, habits -> !prefs.onboardingDone && habits.isEmpty() }
            // Una vez decidido que no, no vuelve en esta sesión.
            .transformWhile {
                emit(it)
                it
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

/** @param destination pantalla pedida desde una notificación; se consume al abrirla. */
@Composable
fun ConstanciaRoot(destination: String?, onDestinationOpened: () -> Unit, viewModel: RootViewModel = hiltViewModel()) {
    val onboarding by viewModel.showOnboarding.collectAsStateWithLifecycle()
    when (onboarding) {
        null -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
        true -> OnboardingScreen()
        false -> AppContent(destination, onDestinationOpened)
    }
}

@Composable
private fun AppContent(destination: String?, onDestinationOpened: () -> Unit) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    LaunchedEffect(destination) {
        if (destination == MainActivity.DESTINATION_SUMMARY) {
            navController.navigate(InsightsRoute) { launchSingleTop = true }
            onDestinationOpened()
        }
    }
    val showBottomBar = TopLevelDestination.entries.any { currentDestination.isInHierarchy(it.routeClass) }

    Scaffold(
        // Cada pantalla gestiona sus propios insets (TopAppBar/FAB); aquí solo la barra inferior.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            AnimatedVisibility(visible = showBottomBar, enter = expandVertically(), exit = shrinkVertically()) {
                NavigationBar {
                    TopLevelDestination.entries.forEach { destination ->
                        val selected = currentDestination.isInHierarchy(destination.routeClass)
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navController.navigateToTopLevel(destination) },
                            icon = {
                                Icon(
                                    if (selected) destination.selectedIcon else destination.unselectedIcon,
                                    contentDescription = null,
                                )
                            },
                            label = { Text(stringResource(destination.label)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        val openDetail: (Long) -> Unit = { id -> navController.navigate(HabitDetailRoute(habitId = id)) }
        NavHost(
            navController = navController,
            startDestination = TodayRoute,
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding),
        ) {
            composable<TodayRoute> {
                TodayScreen(
                    onEditHabit = { id -> navController.navigate(HabitEditorRoute(habitId = id)) },
                    onOpenHabit = openDetail,
                    onNewHabitFull = { navController.navigate(HabitEditorRoute()) },
                    onOpenBackup = { navController.navigate(BackupRoute) },
                    onOpenPersonalization = { navController.navigate(PersonalizationRoute) },
                    onOpenMountain = { navController.navigate(MountainRoute) },
                )
            }
            composable<PersonalizationRoute> { PersonalizationScreen(onBack = { navController.popBackStack() }) }
            composable<BackupRoute> { BackupScreen(onBack = { navController.popBackStack() }) }
            composable<HabitsRoute> {
                HabitListScreen(
                    onOpenHabit = openDetail,
                    onNewHabit = { navController.navigate(HabitEditorRoute()) },
                )
            }
            composable<TasksRoute> {
                TaskListScreen(onOpenHabitEditor = { navController.navigate(HabitEditorRoute()) })
            }
            composable<ProgressRoute> {
                ProgressScreen(
                    onOpenHabit = openDetail,
                    onOpenMountain = { navController.navigate(MountainRoute) },
                    onOpenInsights = { navController.navigate(InsightsRoute) },
                    onOpenJournal = { navController.navigate(JournalRoute) },
                )
            }
            composable<MountainRoute> { MountainScreen(onBack = { navController.popBackStack() }) }
            composable<InsightsRoute> {
                InsightsScreen(onBack = { navController.popBackStack() }, onOpenHabit = openDetail)
            }
            composable<JournalRoute> {
                JournalScreen(onBack = { navController.popBackStack() }, onOpenHabit = openDetail)
            }
            composable<HabitDetailRoute> {
                HabitDetailScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(HabitEditorRoute(habitId = id)) },
                )
            }
            composable<HabitEditorRoute> {
                HabitEditorScreen(onBack = { navController.popBackStack() })
            }
        }
    }

    // Celebración de hitos, por encima de cualquier pantalla.
    MilestoneCelebrationHost()
}
