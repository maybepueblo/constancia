package com.constancia.app.ui.celebration

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.constancia.app.R
import com.constancia.app.domain.model.MilestoneCelebration
import com.constancia.app.domain.usecase.stats.MarkMilestonesCelebratedUseCase
import com.constancia.app.domain.usecase.stats.ObservePendingCelebrationsUseCase
import com.constancia.app.ui.components.HabitColors
import com.constancia.app.ui.components.LocalReduceMotion
import com.constancia.app.ui.components.milestoneLabel
import com.constancia.app.ui.components.rememberHaptics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.sin
import kotlin.random.Random

@HiltViewModel
class CelebrationViewModel @Inject constructor(
    observePending: ObservePendingCelebrationsUseCase,
    private val markCelebrated: MarkMilestonesCelebratedUseCase,
) : ViewModel() {

    /** Se celebra de uno en uno. */
    val current: StateFlow<MilestoneCelebration?> = observePending()
        .map { it.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun dismiss(celebration: MilestoneCelebration) {
        viewModelScope.launch { markCelebrated(celebration.pendingIds) }
    }
}

/** Montado en la raíz de la app: aparece sobre cualquier pantalla cuando se desbloquea un hito. */
@Composable
fun MilestoneCelebrationHost(viewModel: CelebrationViewModel = hiltViewModel()) {
    val celebration by viewModel.current.collectAsStateWithLifecycle()
    celebration?.let { MilestoneCelebrationDialog(it, onDismiss = { viewModel.dismiss(it) }) }
}

@Composable
private fun MilestoneCelebrationDialog(celebration: MilestoneCelebration, onDismiss: () -> Unit) {
    val haptics = rememberHaptics()
    val reduceMotion = LocalReduceMotion.current
    val habitColor = Color(celebration.habit.colorArgb)
    val trophyScale = remember(celebration.milestone.id) { Animatable(0.3f) }
    val confetti = remember(celebration.milestone.id) { Animatable(0f) }

    LaunchedEffect(celebration.milestone.id) {
        haptics.success()
        if (reduceMotion) {
            trophyScale.snapTo(1f)
            return@LaunchedEffect
        }
        launch {
            trophyScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        }
        confetti.animateTo(1f, tween(durationMillis = 2600, easing = LinearEasing))
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = true)) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface) {
            Box {
                Confetti(progress = confetti.value, modifier = Modifier.matchParentSize())
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(96.dp)
                            .scale(trophyScale.value)
                            .clip(CircleShape)
                            .background(habitColor.copy(alpha = 0.18f)),
                    ) {
                        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = habitColor, modifier = Modifier.size(56.dp))
                    }
                    Text(
                        stringResource(R.string.celebration_title),
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        stringResource(
                            R.string.celebration_body,
                            celebration.habit.name,
                            milestoneLabel(celebration.milestone.type),
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                    Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.celebration_action))
                    }
                }
            }
        }
    }
}

private data class Particle(
    val x: Float,
    val delay: Float,
    val speed: Float,
    val drift: Float,
    val size: Float,
    val rotation: Float,
    val color: Color,
)

@Composable
private fun Confetti(progress: Float, modifier: Modifier = Modifier) {
    val particles = remember {
        val random = Random(42)
        List(70) {
            Particle(
                x = random.nextFloat(),
                delay = random.nextFloat() * 0.35f,
                speed = 0.7f + random.nextFloat() * 0.6f,
                drift = (random.nextFloat() - 0.5f) * 0.25f,
                size = 6f + random.nextFloat() * 8f,
                rotation = random.nextFloat() * 360f,
                color = Color(HabitColors.all[it % HabitColors.all.size]),
            )
        }
    }
    if (progress <= 0f || progress >= 1f) return
    Canvas(modifier) {
        particles.forEach { p ->
            val t = ((progress - p.delay) / (1f - p.delay)).coerceIn(0f, 1f) * p.speed
            if (t <= 0f || t >= 1f) return@forEach
            val x = (p.x + p.drift * t + 0.03f * sin(t * 12f + p.rotation)) * size.width
            val y = -20f + t * (size.height + 40f)
            val alpha = if (t > 0.8f) (1f - t) / 0.2f else 1f
            rotate(degrees = p.rotation + t * 540f, pivot = Offset(x, y)) {
                drawRect(
                    color = p.color.copy(alpha = alpha),
                    topLeft = Offset(x - p.size / 2, y - p.size / 4),
                    size = Size(p.size, p.size / 2),
                )
            }
        }
    }
}
