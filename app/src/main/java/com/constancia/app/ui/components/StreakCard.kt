package com.constancia.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.constancia.app.R
import com.constancia.app.core.color.ColorMath
import com.constancia.app.core.color.ThemePalette
import com.constancia.app.domain.stats.DayState
import com.constancia.app.domain.stats.GlobalStreak
import com.constancia.app.domain.stats.widgetPose
import com.constancia.app.ui.theme.LocalProgressColor
import com.constancia.app.ui.theme.LocalSceneColor
import java.time.DayOfWeek
import kotlin.math.roundToInt

/** Texto o icono legible (blanco o tinta) sobre un color elegido por el usuario. */
fun readableOn(background: Color): Color = Color(ColorMath.onColor(background.toArgb()))

/** Avance del día para la tarjeta principal. */
data class DayProgress(val completed: Int, val total: Int, val fraction: Float)

/**
 * Tarjeta principal: la misma escena y el mismo color que el widget, con la semana y, en Inicio, el
 * avance del día. Tocarla abre la montaña.
 */
@Composable
fun StreakCard(
    streak: GlobalStreak,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    day: DayProgress? = null,
    showBest: Boolean = false,
) {
    val accent = LocalProgressColor.current
    val pose = streak.widgetPose()
    val (start, end) = ThemePalette.widgetGradient(LocalSceneColor.current.toArgb(), pose)
    val onScene = readableOn(Color(ColorMath.mix(start, end, 0.3f)))

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(176.dp)
                .background(Brush.linearGradient(listOf(Color(start), Color(end)))),
        ) {
            SisyphusScene(pose, streak.currentDays, Modifier.matchParentSize())
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                modifier = Modifier
                    .fillMaxWidth(0.52f)
                    .fillMaxHeight()
                    .padding(start = 20.dp),
            ) {
                Text(
                    stringResource(R.string.streak_title, daysText(streak.currentDays)),
                    style = MaterialTheme.typography.labelLarge,
                    color = onScene,
                )
                Text(streakMessage(streak), style = MaterialTheme.typography.titleMedium, color = onScene)
                if (showBest) {
                    Text(
                        stringResource(R.string.streak_best, daysText(streak.bestDays)),
                        style = MaterialTheme.typography.labelMedium,
                        color = onScene,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (day != null && day.total > 0) DayProgressBar(day, accent)
            Row(Modifier.fillMaxWidth()) {
                DayOfWeek.entries.forEachIndexed { index, weekDay ->
                    WeekDay(weekDay, streak.week.getOrNull(index) ?: DayState.FUTURE, accent, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun DayProgressBar(day: DayProgress, color: Color, modifier: Modifier = Modifier) {
    val animated by animateFloatAsState(day.fraction, tween(durationMillis = 500), label = "dayProgress")
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text(
                if (day.completed == day.total) {
                    stringResource(R.string.today_all_done)
                } else {
                    stringResource(R.string.today_progress, day.completed, day.total)
                },
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text("${(animated * 100).roundToInt()} %", style = MaterialTheme.typography.titleSmall)
        }
        ProgressBar(
            progress = { animated },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
    }
}

@Composable
private fun streakMessage(streak: GlobalStreak): String {
    val left = streak.todayRemaining
    return when (streak.todayState) {
        DayState.COMPLETE -> stringResource(R.string.streak_safe)
        DayState.PARTIAL, DayState.MISSED -> stringResource(R.string.streak_relapsed)
        DayState.PENDING -> when {
            streak.currentDays == 0 -> pluralStringResource(R.plurals.streak_start, left, left)
            streak.atRisk -> pluralStringResource(R.plurals.streak_at_risk, left, left)
            else -> pluralStringResource(R.plurals.streak_weekly_left, left, left)
        }
        DayState.REST, DayState.FUTURE -> stringResource(R.string.streak_rest)
    }
}

@Composable
private fun WeekDay(day: DayOfWeek, state: DayState, accent: Color, modifier: Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier,
    ) {
        Text(
            day.narrowName(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val circle = Modifier
            .size(28.dp)
            .clip(CircleShape)
        Box(
            contentAlignment = Alignment.Center,
            modifier = when (state) {
                DayState.COMPLETE -> circle.background(accent)
                DayState.PENDING -> circle.border(2.5.dp, accent, CircleShape)
                DayState.PARTIAL -> circle.background(accent.copy(alpha = 0.35f))
                DayState.MISSED -> circle.background(MaterialTheme.colorScheme.surfaceContainerHighest)
                DayState.REST, DayState.FUTURE ->
                    circle.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            },
        ) {
            if (state == DayState.COMPLETE) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = stringResource(R.string.a11y_done),
                    tint = readableOn(accent),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
