package com.constancia.app.widget

import android.content.Context
import android.os.Build
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import com.constancia.app.MainActivity
import com.constancia.app.R
import com.constancia.app.core.time.observeToday
import com.constancia.app.domain.model.ThemePreset
import com.constancia.app.domain.model.UserPreferences
import com.constancia.app.domain.stats.GlobalStreakCalculator
import com.constancia.app.domain.stats.WidgetPose
import com.constancia.app.domain.stats.widgetPose
import com.constancia.app.notification.notificationEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlin.math.roundToInt

/** Lo que se ve en el widget: postura, número y color. */
data class WidgetUi(val pose: WidgetPose, val days: Int, val color: Int)

/**
 * Widget de racha al estilo Duolingo: solo Sísifo y el número dentro de la roca.
 * - Sin racha: saluda. - Racha en juego: empuja (colores apagados y "!"). - Hoy completado: cima.
 * El color base es el de la zona "Widget" de Personalización. Tocarlo abre la app.
 */
class StreakWidget : GlanceAppWidget() {

    // Exact: se redibuja con el tamaño real al redimensionarlo, para que no se deforme.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = widgetState(context)
        val initial = state.first()
        val density = context.resources.displayMetrics.density

        provideContent {
            // Glance mantiene la sesión abierta un rato y en ese tiempo no repite provideGlance:
            // hay que observar los datos aquí dentro o el widget se queda con la racha anterior.
            val ui by state.collectAsState(initial)
            val size = LocalSize.current
            val bitmap = remember(size, ui) {
                WidgetRenderer.render(
                    widthPx = size.width.toPx(density),
                    heightPx = size.height.toPx(density),
                    pose = ui.pose,
                    streakDays = ui.days,
                    baseColor = ui.color,
                )
            }
            Image(
                provider = ImageProvider(bitmap),
                contentDescription = describe(context, ui),
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier
                    .fillMaxSize()
                    .clickable(actionStartActivity<MainActivity>()),
            )
        }
    }

    companion object {
        /** Refresca todas las instancias del widget. */
        suspend fun refresh(context: Context) = StreakWidget().updateAll(context)

        /** Lo que se ve, en vivo: cambia al marcar hábitos o al elegir otro color. */
        fun widgetState(context: Context): Flow<WidgetUi> {
            val deps = context.notificationEntryPoint()
            return combine(
                deps.habitRepository().observeActiveHistories(),
                deps.userPreferencesRepository().preferences,
                deps.timeProvider().observeToday(),
            ) { histories, prefs, today ->
                val streak = GlobalStreakCalculator.compute(histories, today)
                WidgetUi(streak.widgetPose(), streak.currentDays, widgetBaseColor(context, prefs))
            }.distinctUntilChanged().flowOn(Dispatchers.Default)
        }

        /** Color de la zona Widget; con Material You, el color principal del fondo de pantalla. */
        fun widgetBaseColor(context: Context, prefs: UserPreferences): Int =
            prefs.themeColors?.widget
                ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    dynamicLightColorScheme(context).primary.toArgb()
                } else {
                    ThemePreset.DEFAULT.colors!!.widget
                }

        private fun describe(context: Context, ui: WidgetUi): String {
            val res = context.resources
            val days = "${ui.days} " + res.getQuantityString(R.plurals.widget_streak_days, ui.days)
            return when (ui.pose) {
                WidgetPose.WAVING -> res.getString(R.string.a11y_widget_waving)
                WidgetPose.PUSHING -> res.getString(R.string.a11y_widget_pushing, days)
                WidgetPose.SUMMIT -> res.getString(R.string.a11y_widget_summit, days)
            }
        }
    }
}

private fun Dp.toPx(density: Float): Int = (value * density).roundToInt().coerceAtLeast(1)

class StreakWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StreakWidget()
}
