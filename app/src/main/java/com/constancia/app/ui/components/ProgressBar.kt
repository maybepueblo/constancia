package com.constancia.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Barra maciza y redondeada, sin los huecos ni el punto final de la de Material. */
@Composable
fun ProgressBar(
    progress: () -> Float,
    color: Color,
    modifier: Modifier = Modifier,
    trackColor: Color = color.copy(alpha = 0.18f),
    thickness: Dp = 10.dp,
) {
    Canvas(
        modifier
            .fillMaxWidth()
            .height(thickness),
    ) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(trackColor, Offset.Zero, size, radius)
        val value = progress().coerceIn(0f, 1f)
        // Un avance mínimo se ve como un punto, no como una astilla.
        if (value > 0f) drawRoundRect(color, Offset.Zero, Size(maxOf(size.width * value, size.height), size.height), radius)
    }
}

/** Anillo de avance para las burbujas de cantidad y tiempo. */
@Composable
fun ProgressRing(progress: () -> Float, color: Color, trackColor: Color, thickness: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = thickness.toPx()
        val topLeft = Offset(stroke / 2, stroke / 2)
        val arc = Size(size.width - stroke, size.height - stroke)
        drawArc(trackColor, 0f, 360f, useCenter = false, topLeft = topLeft, size = arc, style = Stroke(stroke))
        val value = progress().coerceIn(0f, 1f)
        if (value > 0f) {
            drawArc(
                color, -90f, 360f * value, useCenter = false, topLeft = topLeft, size = arc,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
    }
}
