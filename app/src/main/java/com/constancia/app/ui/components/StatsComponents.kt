package com.constancia.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.constancia.app.R
import com.constancia.app.domain.model.Milestone
import com.constancia.app.domain.model.MilestoneType
import com.constancia.app.domain.stats.HeatCell
import com.constancia.app.domain.stats.StreakInfo
import com.constancia.app.domain.stats.StreakUnit
import com.constancia.app.domain.stats.Trajectory
import kotlin.math.roundToInt

// ------------------------------------------------------------------ Textos

/** "Activo desde hace 3 meses y 12 días" / "Activo desde hace 45 días" / "Empieza el …". */
@Composable
@ReadOnlyComposable
fun trajectoryText(t: Trajectory): String {
    if (!t.started) return stringResource(R.string.trajectory_starts_on, t.startDate.formatMedium())
    if (t.totalDays == 0L) return stringResource(R.string.trajectory_starts_today)
    val p = t.period
    val amount = if (p.years == 0 && p.months == 0) {
        pluralStringResource(R.plurals.unit_days, t.totalDays.toInt(), t.totalDays.toInt())
    } else {
        val parts = buildList {
            if (p.years > 0) add(pluralStringResource(R.plurals.unit_years, p.years, p.years))
            if (p.months > 0) add(pluralStringResource(R.plurals.unit_months, p.months, p.months))
            if (p.days > 0) add(pluralStringResource(R.plurals.unit_days, p.days, p.days))
        }
        joinWithAnd(parts, stringResource(R.string.list_and))
    }
    return stringResource(R.string.trajectory_active, amount)
}

private fun joinWithAnd(parts: List<String>, and: String): String = when (parts.size) {
    0 -> ""
    1 -> parts[0]
    else -> parts.dropLast(1).joinToString(", ") + " $and " + parts.last()
}

@Composable
@ReadOnlyComposable
fun daysText(days: Int): String = pluralStringResource(R.plurals.unit_days, days, days)

/** Línea secundaria de la racha: "5 veces seguidas" / "3 semanas seguidas". */
@Composable
@ReadOnlyComposable
fun streakCountText(streak: StreakInfo, best: Boolean = false): String {
    val count = if (best) streak.bestCount else streak.currentCount
    return when (streak.unit) {
        StreakUnit.WEEKS -> pluralStringResource(R.plurals.streak_weeks, count, count)
        StreakUnit.OCCURRENCES -> pluralStringResource(R.plurals.streak_times, count, count)
    }
}

@Composable
@ReadOnlyComposable
fun milestoneLabel(type: MilestoneType): String = stringResource(
    when (type) {
        MilestoneType.DAYS_7 -> R.string.milestone_7
        MilestoneType.DAYS_21 -> R.string.milestone_21
        MilestoneType.DAYS_30 -> R.string.milestone_30
        MilestoneType.DAYS_90 -> R.string.milestone_90
        MilestoneType.MONTHS_6 -> R.string.milestone_180
        MilestoneType.YEAR_1 -> R.string.milestone_365
    },
)

@Composable
@ReadOnlyComposable
fun percentText(value: Float?): String =
    value?.let { "${(it * 100).roundToInt()} %" } ?: stringResource(R.string.percent_none)

// ------------------------------------------------------------------ Tarjetas

@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .semantics(mergeDescendants = true) {}
            .padding(14.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge, color = accent)
        if (supporting != null) {
            Text(
                supporting,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Anillo de fuerza 0..100 con animación de entrada. */
@Composable
fun StrengthRing(value: Int, color: Color, modifier: Modifier = Modifier, size: Dp = 72.dp) {
    val animated by animateFloatAsState(value / 100f, tween(if (LocalReduceMotion.current) 0 else 700), label = "strength")
    val description = stringResource(R.string.a11y_strength, value)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        CircularProgressIndicator(
            progress = { animated },
            color = color,
            trackColor = color.copy(alpha = 0.15f),
            strokeWidth = 7.dp,
            strokeCap = StrokeCap.Round,
            modifier = Modifier.size(size),
        )
        Text("${(animated * 100).roundToInt()}", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun MilestoneBadge(
    type: MilestoneType,
    unlocked: Milestone?,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val active = unlocked != null
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .width(76.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(if (active) color.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Icon(
                if (active) Icons.Filled.EmojiEvents else Icons.Outlined.Lock,
                contentDescription = null,
                tint = if (active) color else MaterialTheme.colorScheme.outline,
            )
        }
        Text(milestoneLabel(type), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        Text(
            unlocked?.achievedOn?.formatMedium() ?: stringResource(R.string.milestone_locked),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

// ------------------------------------------------------------------ Heatmap

/**
 * Cuadrícula tipo "contribuciones": columnas = semanas, filas = lunes..domingo.
 * [cells] debe empezar en lunes. Se desplaza sola hasta la semana actual.
 */
@Composable
fun HeatmapGrid(
    cells: List<HeatCell>,
    color: Color,
    modifier: Modifier = Modifier,
    /** Resumen para lectores de pantalla (el mapa en sí es solo visual). */
    contentDescription: String? = null,
    cellSize: Dp = 13.dp,
    gap: Dp = 3.dp,
) {
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val noData = MaterialTheme.colorScheme.surfaceContainerLow
    val weeks = (cells.size + 6) / 7
    val scroll = rememberScrollState()
    LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }

    Box(
        modifier
            .horizontalScroll(scroll)
            .then(
                if (contentDescription != null) {
                    Modifier.clearAndSetSemantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            ),
    ) {
        Canvas(
            Modifier
                .width(cellSize * weeks + gap * (weeks - 1))
                .height(cellSize * 7 + gap * 6),
        ) {
            val cs = cellSize.toPx()
            val gp = gap.toPx()
            val radius = CornerRadius(cs * 0.25f)
            cells.forEachIndexed { index, cell ->
                val col = index / 7
                val row = index % 7
                val fill = when (val level = cell.level) {
                    null -> noData
                    0f -> empty
                    else -> lerp(empty, color, 0.3f + 0.7f * level.coerceIn(0f, 1f))
                }
                drawRoundRect(
                    color = fill,
                    topLeft = Offset(col * (cs + gp), row * (cs + gp)),
                    size = Size(cs, cs),
                    cornerRadius = radius,
                )
            }
        }
    }
}

@Composable
fun HeatmapLegend(color: Color, modifier: Modifier = Modifier) {
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier,
    ) {
        Text(stringResource(R.string.heatmap_less), style = MaterialTheme.typography.labelSmall)
        listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { level ->
            Box(
                Modifier
                    .size(11.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (level == 0f) empty else lerp(empty, color, 0.3f + 0.7f * level)),
            )
        }
        Text(stringResource(R.string.heatmap_more), style = MaterialTheme.typography.labelSmall)
    }
}
