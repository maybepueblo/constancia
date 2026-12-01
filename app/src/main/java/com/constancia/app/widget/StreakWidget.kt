package com.constancia.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.constancia.app.MainActivity
import com.constancia.app.R
import com.constancia.app.domain.stats.DayState
import com.constancia.app.domain.stats.GlobalStreak
import com.constancia.app.domain.stats.GlobalStreakCalculator
import com.constancia.app.notification.notificationEntryPoint
import java.time.DayOfWeek
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

/**
 * Widget de racha "estilo Duolingo": número grande, mensaje que invita a entrar y la semana.
 * No marca nada: tocarlo abre la app. Tres variantes según el tamaño.
 */
class StreakWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val streak = loadStreak(context)
        provideContent { WidgetContent(streak) }
    }

    private suspend fun loadStreak(context: Context): GlobalStreak {
        val deps = context.notificationEntryPoint()
        return GlobalStreakCalculator.compute(
            deps.habitRepository().getActiveHistories(),
            deps.timeProvider().today(),
        )
    }

    companion object {
        val SMALL = DpSize(110.dp, 110.dp)
        val MEDIUM = DpSize(200.dp, 110.dp)
        val LARGE = DpSize(250.dp, 160.dp)

        /** Refresca todas las instancias del widget. */
        suspend fun refresh(context: Context) = StreakWidget().updateAll(context)
    }
}

class StreakWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StreakWidget()
}

// ------------------------------------------------------------------ Estado visual

private enum class Mood { SAFE, AT_RISK, START, REST, EMPTY }

private fun moodOf(s: GlobalStreak): Mood = when {
    !s.hasHabits -> Mood.EMPTY
    s.todayState == DayState.COMPLETE -> Mood.SAFE
    s.todayState == DayState.REST -> Mood.REST
    s.currentDays > 0 -> Mood.AT_RISK
    else -> Mood.START
}

private val White = ColorProvider(Color.White)
private val WhiteSoft = ColorProvider(Color.White.copy(alpha = 0.85f))

@Composable
private fun WidgetContent(streak: GlobalStreak) {
    val context = LocalContext.current
    val size = LocalSize.current
    val mood = moodOf(streak)
    val background = when (mood) {
        Mood.SAFE -> R.drawable.widget_bg_safe
        Mood.AT_RISK -> R.drawable.widget_bg_at_risk
        Mood.REST -> R.drawable.widget_bg_safe
        Mood.START, Mood.EMPTY -> R.drawable.widget_bg_start
    }
    val (title, body) = messages(context, streak, mood)
    val daysLabel = context.resources.getQuantityString(R.plurals.widget_streak_days, streak.currentDays)
    val description = "${streak.currentDays} $daysLabel. $title. $body"

    Box(
        contentAlignment = Alignment.Center,
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(background))
            .cornerRadius(24.dp)
            .clickable(actionStartActivity<MainActivity>())
            .semantics { contentDescription = description }
            .padding(12.dp),
    ) {
        when {
            size.width < MEDIUM_THRESHOLD -> Small(streak, daysLabel, title)
            size.height < LARGE_HEIGHT_THRESHOLD -> Medium(streak, daysLabel, title, body)
            else -> Large(streak, daysLabel, title, body)
        }
    }
}

private val MEDIUM_THRESHOLD = 180.dp
private val LARGE_HEIGHT_THRESHOLD = 150.dp

@Composable
private fun StreakNumber(streak: GlobalStreak, daysLabel: String, numberSize: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            provider = ImageProvider(R.drawable.ic_sisyphus),
            contentDescription = null,
            modifier = GlanceModifier.size((numberSize * 1.6f).dp),
        )
        Text(
            text = streak.currentDays.toString(),
            style = TextStyle(color = White, fontSize = numberSize.sp, fontWeight = FontWeight.Bold),
        )
        Text(
            text = daysLabel,
            style = TextStyle(color = WhiteSoft, fontSize = 12.sp, fontWeight = FontWeight.Medium),
        )
    }
}

@Composable
private fun Small(streak: GlobalStreak, daysLabel: String, title: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
        StreakNumber(streak, daysLabel, numberSize = 30)
        Spacer(GlanceModifier.height(2.dp))
        Text(
            text = title,
            maxLines = 2,
            style = TextStyle(color = White, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
        )
    }
}

@Composable
private fun Medium(streak: GlobalStreak, daysLabel: String, title: String, body: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StreakNumber(streak, daysLabel, numberSize = 34)
        Spacer(GlanceModifier.width(12.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(title, maxLines = 2, style = TextStyle(color = White, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.height(2.dp))
            Text(body, maxLines = 3, style = TextStyle(color = WhiteSoft, fontSize = 12.sp))
        }
    }
}

@Composable
private fun Large(streak: GlobalStreak, daysLabel: String, title: String, body: String) {
    Column {
        Medium(streak, daysLabel, title, body)
        Spacer(GlanceModifier.height(10.dp))
        WeekRow(streak.week)
    }
}

/** Lunes..domingo, como la fila de días de Duolingo. */
@Composable
private fun WeekRow(week: List<DayState>) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        DayOfWeek.entries.forEachIndexed { index, day ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = GlanceModifier.defaultWeight(),
            ) {
                Text(
                    day.getDisplayName(JavaTextStyle.NARROW, Locale.getDefault()),
                    style = TextStyle(color = WhiteSoft, fontSize = 10.sp),
                )
                Image(
                    provider = ImageProvider(
                        when (week.getOrNull(index)) {
                            DayState.COMPLETE -> R.drawable.widget_dot_done
                            DayState.PARTIAL, DayState.MISSED -> R.drawable.widget_dot_missed
                            DayState.PENDING -> R.drawable.widget_dot_today
                            DayState.REST -> R.drawable.widget_dot_rest
                            DayState.FUTURE, null -> R.drawable.widget_dot_future
                        },
                    ),
                    contentDescription = null,
                    modifier = GlanceModifier.size(18.dp),
                )
            }
        }
    }
}

private fun messages(context: Context, s: GlobalStreak, mood: Mood): Pair<String, String> {
    val res = context.resources
    return when (mood) {
        Mood.EMPTY -> res.getString(R.string.widget_empty_title) to res.getString(R.string.widget_empty_body)
        Mood.SAFE -> res.getString(R.string.widget_safe_title) to res.getString(R.string.widget_safe_body)
        Mood.REST -> res.getString(R.string.widget_rest_title) to res.getString(R.string.widget_rest_body)
        Mood.AT_RISK -> res.getString(R.string.widget_risk_title) to
            res.getQuantityString(R.plurals.widget_risk_body, s.todayRemaining, s.todayRemaining)
        Mood.START -> res.getString(R.string.widget_start_title) to
            res.getQuantityString(R.plurals.widget_start_body, s.todayRemaining, s.todayRemaining)
    }
}
