package com.constancia.app.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.constancia.app.MainActivity
import com.constancia.app.R
import com.constancia.app.core.color.ColorMath
import com.constancia.app.core.color.ThemePalette
import com.constancia.app.core.time.observeToday
import com.constancia.app.domain.model.HabitDayItem
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.ThemeMode
import com.constancia.app.domain.model.ThemePreset
import com.constancia.app.domain.model.UserPreferences
import com.constancia.app.domain.usecase.today.ObserveDayOverviewUseCase
import com.constancia.app.notification.notificationEntryPoint
import com.constancia.app.ui.components.countsByTap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn

/** Lo que enseña una fila; si nada de esto cambia, el widget no se redibuja. */
data class HabitWidgetRow(
    val id: Long,
    val name: String,
    val detail: String?,
    val color: Int,
    val done: Boolean,
    val progress: Float,
    /** Se resuelve con un toque aquí mismo; si no, el toque abre la app. */
    val actsHere: Boolean,
    val symbol: Symbol,
) {
    enum class Symbol { NONE, PLUS, PLAY, PAUSE }
}

data class HabitsWidgetUi(
    val rows: List<HabitWidgetRow>,
    val done: Int,
    val background: Int,
    val card: Int,
    val text: Int,
    val subtle: Int,
)

/** Segundo widget: los hábitos de hoy, para marcarlos sin abrir la app. */
class HabitsWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = widgetState(context)
        val initial = state.first()
        provideContent {
            val ui by state.collectAsState(initial)
            Content(context, ui)
        }
    }

    @Composable
    private fun Content(context: Context, ui: HabitsWidgetUi) {
        val open = actionStartActivity<MainActivity>()
        Column(
            GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .background(ColorProvider(Color(ui.background)))
                .cornerRadius(24.dp)
                .padding(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, bottom = 8.dp)
                    .clickable(open),
            ) {
                Text(context.getString(R.string.date_today), style = style(ui.text, 16, bold = true), modifier = GlanceModifier.defaultWeight())
                Text(
                    context.getString(R.string.task_subtasks_progress, ui.done, ui.rows.size),
                    style = style(ui.subtle, 14, bold = true),
                )
            }
            if (ui.rows.isEmpty()) {
                Text(
                    context.getString(R.string.widget_habits_empty),
                    style = style(ui.subtle, 14),
                    modifier = GlanceModifier.fillMaxWidth().padding(4.dp).clickable(open),
                )
            } else {
                LazyColumn {
                    items(ui.rows, itemId = { it.id }) { row -> HabitRow(context, ui, row, open) }
                }
            }
        }
    }

    @Composable
    private fun HabitRow(context: Context, ui: HabitsWidgetUi, row: HabitWidgetRow, open: Action) {
        val action = if (row.actsHere) {
            actionRunCallback<TapHabitAction>(actionParametersOf(TapHabitAction.HABIT_ID to row.id))
        } else {
            open
        }
        // La separación va dentro de la fila: las listas de los widgets no tienen espaciado propio.
        Column(GlanceModifier.fillMaxWidth().padding(bottom = 6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(ColorProvider(Color(ui.card)))
                    .cornerRadius(18.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clickable(action),
            ) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(row.name, style = style(ui.text, 14, bold = true), maxLines = 1)
                    if (row.detail != null) Text(row.detail, style = style(ui.subtle, 12), maxLines = 1)
                }
                Spacer(GlanceModifier.width(8.dp))
                Image(
                    provider = ImageProvider(bubble(row, ui.subtle)),
                    contentDescription = context.getString(if (row.done) R.string.a11y_done else R.string.a11y_pending),
                    modifier = GlanceModifier.size(32.dp),
                )
            }
        }
    }

    private fun style(color: Int, size: Int, bold: Boolean = false) = TextStyle(
        color = ColorProvider(Color(color)),
        fontSize = size.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    )

    companion object {
        fun widgetState(context: Context): Flow<HabitsWidgetUi> {
            val deps = context.notificationEntryPoint()
            return combine(
                deps.habitRepository().observeActiveHistories(),
                deps.userPreferencesRepository().preferences,
                deps.timeProvider().observeToday(),
                deps.habitTimer().state,
            ) { histories, prefs, today, timer ->
                // Mismo criterio que Inicio: lo que cuenta hoy, con lo pendiente primero.
                val items = ObserveDayOverviewUseCase.items(histories, today, today).filter { it.countsTowardsDay }
                val running = timer?.takeIf { it.isRunning }?.habitId
                colors(context, prefs).copy(
                    rows = items.sortedBy { it.isDone }.map { row(context, it, running == it.habit.id) },
                    done = items.count { it.isDone },
                )
            }.distinctUntilChanged().flowOn(Dispatchers.Default)
        }

        private fun row(context: Context, item: HabitDayItem, timing: Boolean): HabitWidgetRow {
            val habit = item.habit
            val week = item.weekProgress
            return HabitWidgetRow(
                id = habit.id,
                name = habit.name,
                detail = when {
                    habit.kind == HabitKind.COUNT ->
                        context.getString(R.string.amount_of, item.amount, habit.targetOrOne, habit.unit.orEmpty()).trim()
                    habit.kind == HabitKind.TIME ->
                        context.getString(R.string.amount_of, item.amount, habit.targetOrOne, context.getString(R.string.unit_minutes))
                    week != null -> context.getString(R.string.habit_week_progress, week.done, week.target)
                    else -> null
                },
                color = habit.colorArgb,
                done = item.isDone,
                progress = item.amountProgress,
                actsHere = when (habit.kind) {
                    HabitKind.CHECK -> true
                    HabitKind.COUNT -> habit.countsByTap && !item.isDone
                    HabitKind.TIME -> !item.isDone
                    HabitKind.AVOID -> false
                },
                symbol = when {
                    item.isDone -> HabitWidgetRow.Symbol.NONE
                    habit.kind == HabitKind.COUNT -> HabitWidgetRow.Symbol.PLUS
                    habit.kind == HabitKind.TIME && timing -> HabitWidgetRow.Symbol.PAUSE
                    habit.kind == HabitKind.TIME -> HabitWidgetRow.Symbol.PLAY
                    else -> HabitWidgetRow.Symbol.NONE
                },
            )
        }

        private fun colors(context: Context, prefs: UserPreferences): HabitsWidgetUi {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            val dark = when (prefs.themeMode) {
                ThemeMode.SYSTEM -> night == Configuration.UI_MODE_NIGHT_YES
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val zones = prefs.themeColors
            if (zones == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val s = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                return HabitsWidgetUi(
                    emptyList(), 0, s.background.toArgb(), s.surfaceContainerLow.toArgb(),
                    s.onBackground.toArgb(), s.onSurfaceVariant.toArgb(),
                )
            }
            val p = ThemePalette.build(zones ?: ThemePreset.DEFAULT.colors!!, dark)
            return HabitsWidgetUi(emptyList(), 0, p.background, p.surfaceContainerLow, p.onBackground, p.onSurfaceVariant)
        }

        /** Burbuja de marcar: vacía, con anillo de avance o llena con su visto. */
        private fun bubble(row: HabitWidgetRow, outline: Int): Bitmap {
            val size = 96
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val c = size / 2f
            val r = c - 8f
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = 8f
            }
            if (row.done) {
                paint.color = row.color
                canvas.drawCircle(c, c, c, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 10f
                paint.color = ColorMath.onColor(row.color)
                canvas.drawPath(
                    Path().apply {
                        moveTo(28f, 50f)
                        lineTo(42f, 64f)
                        lineTo(68f, 34f)
                    },
                    paint,
                )
                return bitmap
            }
            paint.style = Paint.Style.STROKE
            paint.color = outline
            paint.alpha = if (row.symbol == HabitWidgetRow.Symbol.NONE) 255 else 90
            canvas.drawCircle(c, c, r, paint)
            paint.color = row.color
            if (row.progress > 0f) canvas.drawArc(c - r, c - r, c + r, c + r, -90f, 360f * row.progress, false, paint)
            when (row.symbol) {
                HabitWidgetRow.Symbol.NONE -> Unit
                HabitWidgetRow.Symbol.PLUS -> {
                    canvas.drawLine(c - 14, c, c + 14, c, paint)
                    canvas.drawLine(c, c - 14, c, c + 14, paint)
                }
                HabitWidgetRow.Symbol.PAUSE -> {
                    canvas.drawLine(c - 9, c - 13, c - 9, c + 13, paint)
                    canvas.drawLine(c + 9, c - 13, c + 9, c + 13, paint)
                }
                HabitWidgetRow.Symbol.PLAY -> {
                    paint.style = Paint.Style.FILL
                    canvas.drawPath(
                        Path().apply {
                            moveTo(c - 10, c - 17)
                            lineTo(c + 18, c)
                            lineTo(c - 10, c + 17)
                            close()
                        },
                        paint,
                    )
                }
            }
            return bitmap
        }
    }
}

/** Toque en una fila del widget. Se relee el hábito: el widget podía llevar un rato sin actualizarse. */
class TapHabitAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[HABIT_ID] ?: return
        val deps = context.notificationEntryPoint()
        val habit = deps.habitRepository().getHabit(id) ?: return
        val today = deps.timeProvider().today()
        when (habit.kind) {
            HabitKind.CHECK -> deps.toggleHabit()(id, today)
            HabitKind.COUNT -> deps.logAmount().add(id, today, 1)
            HabitKind.TIME -> {
                val timer = deps.habitTimer()
                val current = timer.state.first()
                when {
                    current?.habitId != id -> timer.start(id)
                    current.isRunning -> timer.pause()
                    else -> timer.resume()
                }
            }
            HabitKind.AVOID -> Unit
        }
        refreshWidgets(context)
    }

    companion object {
        val HABIT_ID = ActionParameters.Key<Long>("habit_id")
    }
}

class HabitsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HabitsWidget()
}

suspend fun refreshWidgets(context: Context) {
    StreakWidget.refresh(context)
    HabitsWidget().updateAll(context)
}
