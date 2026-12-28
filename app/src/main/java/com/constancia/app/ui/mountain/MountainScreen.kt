package com.constancia.app.ui.mountain

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.constancia.app.R
import com.constancia.app.core.art.ArtRenderer
import com.constancia.app.core.art.SisyphusArt
import com.constancia.app.core.color.ColorMath
import com.constancia.app.core.color.ThemePalette
import com.constancia.app.core.time.TimeProvider
import com.constancia.app.core.time.observeToday
import com.constancia.app.domain.model.MilestoneType
import com.constancia.app.domain.stats.GlobalStreak
import com.constancia.app.domain.stats.WidgetPose
import com.constancia.app.domain.stats.widgetPose
import com.constancia.app.domain.usecase.stats.ObserveGlobalStreakUseCase
import com.constancia.app.ui.components.daysText
import com.constancia.app.ui.components.milestoneLabel
import com.constancia.app.ui.components.readableOn
import com.constancia.app.ui.share.ShareCard
import com.constancia.app.ui.share.StreakSharer
import com.constancia.app.ui.theme.LocalSceneColor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MountainViewModel @Inject constructor(
    time: TimeProvider,
    observeStreak: ObserveGlobalStreakUseCase,
    private val sharer: StreakSharer,
) : ViewModel() {
    val streak: StateFlow<GlobalStreak?> = time.observeToday()
        .flatMapLatest { observeStreak(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun share(activityContext: android.content.Context, card: ShareCard) {
        viewModelScope.launch { sharer.share(activityContext, card) }
    }
}

private val MOUNTAIN_HEIGHT = 1080.dp

/** Tu racha global como una subida: un campamento en cada hito y Sísifo donde vas hoy. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MountainScreen(onBack: () -> Unit, viewModel: MountainViewModel = hiltViewModel()) {
    val state by viewModel.streak.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val sceneColor = LocalSceneColor.current
    val streak = state
    val shareText = streak?.let { pluralStringResource(R.plurals.share_streak, it.currentDays) }.orEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.mountain_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            streak?.let {
                                viewModel.share(context, ShareCard(it.currentDays, shareText, sceneColor.toArgb()))
                            }
                        },
                        enabled = (streak?.currentDays ?: 0) > 0,
                    ) { Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.action_share)) }
                },
            )
        },
    ) { padding ->
        if (streak == null) {
            LinearProgressIndicator(
                Modifier
                    .padding(padding)
                    .fillMaxWidth(),
            )
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
        ) {
            NextCamp(streak)
            Mountain(streak, sceneColor)
        }
    }
}

@Composable
private fun NextCamp(streak: GlobalStreak) {
    val next = MilestoneType.entries.firstOrNull { it.thresholdDays > streak.currentDays }
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
    ) {
        Text(daysText(streak.currentDays), style = MaterialTheme.typography.headlineMedium)
        Text(
            if (next == null) {
                stringResource(R.string.mountain_summit)
            } else {
                val left = next.thresholdDays - streak.currentDays
                stringResource(R.string.mountain_next, milestoneLabel(next), daysText(left))
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Mountain(streak: GlobalStreak, sceneColor: Color) {
    val days = streak.currentDays
    val (skyTop, skyBottom) = ThemePalette.widgetGradient(sceneColor.toArgb(), WidgetPose.SUMMIT)
    val ink = readableOn(Color(ColorMath.mix(skyTop, skyBottom, 0.5f)))
    val here = MountainPath.position(days)
    val scroll = rememberScrollState()

    // Al abrir, la vista va directa a donde estás.
    LaunchedEffect(scroll.maxValue, days) {
        if (scroll.maxValue in 1 until Int.MAX_VALUE) {
            scroll.scrollTo((scroll.maxValue * ((here.y - 0.2f) / 0.65f).coerceIn(0f, 1f)).toInt())
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .height(MOUNTAIN_HEIGHT)
            .background(Brush.verticalGradient(listOf(Color(skyTop), Color(skyBottom)))),
    ) {
        val width = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            drawMountain(ink)
            drawTrail(days, ink)
        }
        MilestoneType.entries.forEachIndexed { i, type ->
            val p = MountainPath.stop(i + 1)
            // El rótulo va hacia fuera, donde no pasa el camino; el de la cima, encima.
            val x = width * p.x
            val y = MOUNTAIN_HEIGHT * p.y
            val reached = days >= type.thresholdDays
            Camp(reached, ink, Modifier.offset(x = x - CAMP_SIZE / 2, y = y - CAMP_SIZE / 2))
            val left = p.x < 0.5f
            val summit = i == MilestoneType.entries.lastIndex
            Text(
                milestoneLabel(type),
                style = MaterialTheme.typography.labelLarge,
                color = ink,
                maxLines = 1,
                textAlign = when {
                    summit -> TextAlign.Center
                    left -> TextAlign.End
                    else -> TextAlign.Start
                },
                modifier = Modifier
                    .offset(
                        x = when {
                            summit -> x - LABEL_WIDTH / 2
                            left -> x - CAMP_SIZE / 2 - LABEL_WIDTH - 6.dp
                            else -> x + CAMP_SIZE / 2 + 6.dp
                        },
                        y = if (summit) y - CAMP_SIZE / 2 - 24.dp else y - 10.dp,
                    )
                    .width(LABEL_WIDTH),
            )
        }
        val size = 132.dp
        val mirrored = MountainPath.climbsLeft(days)
        Climber(
            streak = streak,
            mirrored = mirrored,
            modifier = Modifier
                // El punto del camino queda bajo los pies de la figura.
                .offset(x = width * here.x - size * (if (mirrored) 1 - FEET_X else FEET_X), y = MOUNTAIN_HEIGHT * here.y - size * FEET_Y)
                .size(size),
        )
    }
}

private val CAMP_SIZE = 30.dp
private val LABEL_WIDTH = 72.dp

/** Punto de apoyo de la figura dentro de su lienzo, en fracción. */
private const val FEET_X = 0.38f
private const val FEET_Y = 0.77f

@Composable
private fun Camp(reached: Boolean, ink: Color, modifier: Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(CAMP_SIZE)
            .clip(CircleShape)
            .background(if (reached) ink else ink.copy(alpha = 0.35f)),
    ) {
        Icon(
            Icons.Filled.Flag,
            contentDescription = stringResource(if (reached) R.string.mountain_camp_reached else R.string.mountain_camp_pending),
            tint = readableOn(ink),
            modifier = Modifier.size(18.dp),
        )
    }
}

/** Sísifo sin paisaje: el paisaje es la montaña. */
@Composable
private fun Climber(streak: GlobalStreak, mirrored: Boolean, modifier: Modifier) {
    // En el camino siempre empuja; la cima es solo para quien llega.
    val pose = when {
        streak.currentDays == 0 -> WidgetPose.WAVING
        streak.currentDays >= MountainPath.stops.last() -> streak.widgetPose()
        else -> WidgetPose.PUSHING
    }
    Canvas(modifier) {
        val scale = size.height / SisyphusArt.SIZE
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            canvas.save()
            canvas.scale(scale, scale)
            ArtRenderer.scene(canvas, pose, streak.currentDays, backdrop = false, mirrored = mirrored, alert = streak.atRisk)
            canvas.restore()
        }
    }
}

private fun DrawScope.point(p: MountainPath.Point) = Offset(p.x * size.width, p.y * size.height)

private fun DrawScope.drawMountain(ink: Color) {
    fun silhouette(vararg points: Pair<Float, Float>) = Path().apply {
        points.forEachIndexed { i, (x, y) ->
            if (i == 0) moveTo(x * size.width, y * size.height) else lineTo(x * size.width, y * size.height)
        }
        close()
    }
    drawPath(
        silhouette(-0.1f to 1f, -0.1f to 0.52f, 0.12f to 0.36f, 0.3f to 0.5f, 0.7f to 0.42f, 0.9f to 0.3f, 1.1f to 0.46f, 1.1f to 1f),
        ink.copy(alpha = 0.08f),
    )
    drawPath(
        silhouette(
            -0.1f to 1f, -0.1f to 0.86f, 0.06f to 0.72f, 0.13f to 0.56f, 0.24f to 0.44f, 0.29f to 0.31f, 0.4f to 0.22f,
            0.46f to 0.135f, 0.54f to 0.135f, 0.62f to 0.23f, 0.72f to 0.3f, 0.78f to 0.45f, 0.88f to 0.57f, 0.95f to 0.74f,
            1.1f to 0.88f, 1.1f to 1f,
        ),
        ink.copy(alpha = 0.16f),
    )
    // Nieve en la cima
    drawPath(
        silhouette(
            0.46f to 0.135f, 0.54f to 0.135f, 0.62f to 0.23f, 0.57f to 0.215f, 0.53f to 0.24f, 0.48f to 0.21f, 0.4f to 0.22f,
        ),
        ink.copy(alpha = 0.28f),
    )
}

private fun DrawScope.drawTrail(days: Int, ink: Color) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 12.dp.toPx()))
    val stroke = 5.dp.toPx()
    for (i in 0 until MountainPath.stops.lastIndex) {
        drawLine(
            color = ink.copy(alpha = 0.6f),
            start = point(MountainPath.stop(i)),
            end = point(MountainPath.stop(i + 1)),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
            pathEffect = dash,
        )
    }
    val (current, fraction) = MountainPath.segment(days)
    for (i in 0..current) {
        val end = if (i < current) point(MountainPath.stop(i + 1)) else point(MountainPath.position(days))
        if (i == current && fraction == 0f) continue
        drawLine(ink, point(MountainPath.stop(i)), end, strokeWidth = stroke * 1.4f, cap = StrokeCap.Round)
    }
}
