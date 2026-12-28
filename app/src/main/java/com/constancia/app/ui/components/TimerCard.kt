package com.constancia.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.constancia.app.R
import com.constancia.app.domain.model.Habit
import com.constancia.app.timer.TimerState
import kotlinx.coroutines.delay
import java.util.Locale

/** "24:59" o "1:05:00". Redondea hacia arriba para no enseñar 0:00 antes de tiempo. */
fun formatCountdown(ms: Long): String {
    val total = (ms.coerceAtLeast(0) + 999) / 1000
    val h = total / 3600
    val m = total % 3600 / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(Locale.ROOT, h, m, s) else "%d:%02d".format(Locale.ROOT, m, s)
}

/** Temporizador en marcha, arriba en Inicio. */
@Composable
fun TimerCard(
    habit: Habit,
    timer: TimerState,
    onPauseResume: () -> Unit,
    onStop: () -> Unit,
    onDue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var now by remember(timer) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timer) {
        while (timer.isRunning) {
            now = System.currentTimeMillis()
            if (timer.remaining(now) <= 0) {
                onDue()
                break
            }
            delay(250)
        }
    }
    val color = Color(habit.colorArgb)
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(color.copy(alpha = 0.16f))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    habit.name,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(formatCountdown(timer.remaining(now)), style = MaterialTheme.typography.displaySmall)
            }
            FilledTonalIconButton(onClick = onPauseResume) {
                Icon(
                    if (timer.isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(if (timer.isRunning) R.string.timer_pause else R.string.timer_resume),
                )
            }
            FilledTonalIconButton(onClick = onStop) {
                Icon(Icons.Filled.Stop, contentDescription = stringResource(R.string.timer_stop))
            }
        }
        ProgressBar(
            progress = { timer.elapsed(now).toFloat() / timer.targetMs },
            color = color,
            thickness = 8.dp,
        )
    }
}
