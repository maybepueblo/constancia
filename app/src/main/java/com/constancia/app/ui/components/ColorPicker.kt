package com.constancia.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.constancia.app.R
import com.constancia.app.core.color.ColorMath
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private val HUES = listOf(
    Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red,
)

/**
 * Rueda de color: el ángulo es el tono y la distancia al centro, la saturación.
 * El brillo (value) se elige aparte y oscurece la rueda para que se vea el resultado real.
 */
@Composable
fun ColorWheel(
    hue: Float,
    saturation: Float,
    value: Float,
    onChange: (hue: Float, saturation: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.color_picker_wheel)
    val currentOnChange by rememberUpdatedState(onChange)
    val current = ColorMath.toHex(ColorMath.fromHsv(hue, saturation, value))

    fun pick(position: Offset, width: Float, height: Float) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(cx, cy)
        val dx = position.x - cx
        val dy = position.y - cy
        val distance = sqrt(dx * dx + dy * dy)
        var angle = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
        if (angle < 0) angle += 360f
        currentOnChange(angle, (distance / radius).coerceIn(0f, 1f))
    }

    Canvas(
        modifier = modifier
            .aspectRatio(1f)
            .semantics {
                contentDescription = description
                stateDescription = current
            }
            .pointerInput(Unit) {
                detectTapGestures { pick(it, size.width.toFloat(), size.height.toFloat()) }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    pick(change.position, size.width.toFloat(), size.height.toFloat())
                }
            },
    ) {
        val radius = min(size.width, size.height) / 2f
        val c = center
        drawCircle(brush = Brush.sweepGradient(HUES, center = c), radius = radius, center = c)
        drawCircle(
            brush = Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), center = c, radius = radius),
            radius = radius,
            center = c,
        )
        drawCircle(color = Color.Black.copy(alpha = 1f - value), radius = radius, center = c)

        val angle = Math.toRadians(hue.toDouble())
        val thumb = Offset(
            c.x + (cos(angle) * saturation * radius).toFloat(),
            c.y + (sin(angle) * saturation * radius).toFloat(),
        )
        drawCircle(Color(ColorMath.fromHsv(hue, saturation, value)), radius = 14.dp.toPx(), center = thumb)
        drawCircle(Color.White, radius = 14.dp.toPx(), center = thumb, style = Stroke(3.dp.toPx()))
        drawCircle(Color.Black.copy(alpha = 0.4f), radius = 15.5.dp.toPx(), center = thumb, style = Stroke(1.dp.toPx()))
    }
}

/** Diálogo de selección: rueda + brillo + código hexadecimal, con "antes / ahora". */
@Composable
fun ColorPickerDialog(
    title: String,
    initial: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val start = remember(initial) { ColorMath.toHsv(initial) }
    var hue by remember(initial) { mutableFloatStateOf(start[0]) }
    var saturation by remember(initial) { mutableFloatStateOf(start[1]) }
    var value by remember(initial) { mutableFloatStateOf(start[2]) }
    var hexText by remember(initial) { mutableStateOf(ColorMath.toHex(initial)) }
    val selected = ColorMath.fromHsv(hue, saturation, value)

    fun syncHex() {
        hexText = ColorMath.toHex(ColorMath.fromHsv(hue, saturation, value))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                ColorWheel(
                    hue = hue,
                    saturation = saturation,
                    value = value,
                    onChange = { h, s ->
                        hue = h
                        saturation = s
                        if (value < 0.15f) value = 0.85f // si estaba casi negro, que se vea el cambio
                        syncHex()
                    },
                    modifier = Modifier.widthIn(max = 260.dp).fillMaxWidth(),
                )
                Column(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.color_picker_brightness), style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = value,
                        onValueChange = {
                            value = it
                            syncHex()
                        },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Swatch(initial, stringResource(R.string.color_picker_before))
                    Swatch(selected, stringResource(R.string.color_picker_after))
                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { text ->
                            hexText = text.take(7)
                            ColorMath.parseHex(text)?.let { parsed ->
                                val hsv = ColorMath.toHsv(parsed)
                                hue = hsv[0]
                                saturation = hsv[1]
                                value = hsv[2]
                            }
                        },
                        label = { Text(stringResource(R.string.color_picker_hex)) },
                        singleLine = true,
                        isError = ColorMath.parseHex(hexText) == null,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(selected) }) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun Swatch(color: Int, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(color))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
        )
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

/** Círculo de color para listas. */
@Composable
fun ColorDot(color: Int, modifier: Modifier = Modifier, size: Int = 28) {
    Box(
        modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(Color(color))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
    )
}
