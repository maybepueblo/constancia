package com.constancia.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.constancia.app.core.color.ThemePalette
import com.constancia.app.domain.stats.WidgetPose
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Dibuja el widget como una sola imagen: así el número queda siempre centrado dentro de la roca,
 * sea cual sea el tamaño. La escena está diseñada en un lienzo de 200×200 y se escala al centro;
 * el fondo y la ladera ocupan todo el ancho en widgets apaisados.
 */
object WidgetRenderer {

    private const val SCENE = 200f
    private const val MAX_SIDE_PX = 720 // límite de memoria de RemoteViews

    private val ROCK = 0xFFEED9B0.toInt()
    private val ROCK_DIM = 0xFFBFB7A6.toInt()
    private val ROCK_SHADE = 0xB3CDAE7A.toInt()
    private val NUMBER = 0xFF3A2A12.toInt()
    private val WHITE = 0xFFFFFFFF.toInt()
    private val ALERT = 0xFFFF5252.toInt()

    fun render(widthPx: Int, heightPx: Int, pose: WidgetPose, streakDays: Int, baseColor: Int): Bitmap {
        val scaleDown = min(1f, MAX_SIDE_PX / max(widthPx, heightPx).toFloat())
        val w = max(1, (widthPx * scaleDown).roundToInt())
        val h = max(1, (heightPx * scaleDown).roundToInt())
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Fondo redondeado con degradado según el estado.
        val (start, end) = ThemePalette.widgetGradient(baseColor, pose)
        val corner = min(w, h) * 0.17f
        val bounds = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val clip = Path().apply { addRoundRect(bounds, corner, corner, Path.Direction.CW) }
        canvas.clipPath(clip)
        canvas.drawRect(
            bounds,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), start, end, Shader.TileMode.CLAMP)
            },
        )

        // Escena centrada.
        val s = min(w, h) / SCENE
        canvas.save()
        canvas.translate((w - SCENE * s) / 2f, (h - SCENE * s) / 2f)
        canvas.scale(s, s)
        when (pose) {
            WidgetPose.WAVING -> drawWaving(canvas)
            WidgetPose.PUSHING -> drawPushing(canvas, streakDays)
            WidgetPose.SUMMIT -> drawSummit(canvas, streakDays)
        }
        canvas.restore()
        return bitmap
    }

    // ------------------------------------------------------------------ Escenas

    private fun slope(x: Float) = 175f - 0.45f * x

    private fun hillPaint() = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WHITE; alpha = 56 }

    private fun drawSlope(canvas: Canvas) {
        val hill = Path().apply {
            moveTo(-300f, slope(-300f))
            lineTo(500f, slope(500f))
            lineTo(500f, 600f)
            lineTo(-300f, 600f)
            close()
        }
        canvas.drawPath(hill, hillPaint())
    }

    private fun drawWaving(canvas: Canvas) {
        drawSlope(canvas)
        figure(canvas, "M80,88 L80,114 M80,114 L74,141.7 M80,114 L87,135.8 M80,90 L70,108 M80,90 L94,80 L99,60")
        head(canvas, 80f, 75f)
        // Líneas del saludo
        val wave = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = WHITE
            alpha = 204
            style = Paint.Style.STROKE
            strokeWidth = 3f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawPath(Path().apply { moveTo(108f, 58f); quadTo(113f, 63f, 110f, 70f) }, wave)
        canvas.drawPath(Path().apply { moveTo(114f, 52f); quadTo(122f, 59f, 118f, 71f) }, wave)
    }

    private fun drawPushing(canvas: Canvas, days: Int) {
        drawSlope(canvas)
        rock(canvas, 108.6f, 82.3f, 40f, days, dim = true)
        figure(canvas, "M71,97 L62,101 L47,118 M47,118 L41,133 L33,160 M47,118 L51,135 L45,154.7 M71,92 L62,101")
        head(canvas, 57f, 91f)
        // Aviso discreto: hoy falta algo
        val badge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ALERT }
        canvas.drawCircle(140f, 52f, 11f, badge)
        canvas.drawCircle(
            140f, 52f, 11f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WHITE; style = Paint.Style.STROKE; strokeWidth = 3f },
        )
        centeredText(canvas, "!", 140f, 52f, 15f, WHITE)
    }

    private fun drawSummit(canvas: Canvas, days: Int) {
        val top = 116.5f
        val hill = Path().apply {
            moveTo(-300f, slope(-300f))
            lineTo(130f, top)
            lineTo(500f, top)
            lineTo(500f, 600f)
            lineTo(-300f, 600f)
            close()
        }
        canvas.drawPath(hill, hillPaint())
        rock(canvas, 150f, top - 40f, 40f, days, dim = false)
        figure(canvas, "M97,106 L98,80 M98,82 L86,58 M98,84 L110,92 M97,106 L91,134 M97,106 L104,128.2")
        head(canvas, 98f, 67f)
        sparkle(canvas, 74f, 46f, 6f, 230)
        sparkle(canvas, 182f, 24f, 4f, 204)
    }

    // ------------------------------------------------------------------ Piezas

    private fun rock(canvas: Canvas, cx: Float, cy: Float, r: Float, days: Int, dim: Boolean) {
        canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dim) ROCK_DIM else ROCK })
        // Cara en sombra (media luna inferior derecha)
        canvas.save()
        canvas.clipPath(Path().apply { addCircle(cx, cy, r, Path.Direction.CW) })
        canvas.drawCircle(cx + r * 0.55f, cy + r * 0.55f, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ROCK_SHADE })
        canvas.restore()
        val text = days.toString()
        val size = r * when (text.length) {
            1, 2 -> 0.95f
            3 -> 0.72f
            else -> 0.56f
        }
        centeredText(canvas, text, cx, cy, size, NUMBER)
    }

    private fun centeredText(canvas: Canvas, text: String, cx: Float, cy: Float, size: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val metrics = paint.fontMetrics
        canvas.drawText(text, cx, cy - (metrics.ascent + metrics.descent) / 2f, paint)
    }

    private fun figure(canvas: Canvas, path: String) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = WHITE
            style = Paint.Style.STROKE
            strokeWidth = 7f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(parsePolyline(path), paint)
    }

    private fun head(canvas: Canvas, cx: Float, cy: Float) {
        canvas.drawCircle(cx, cy, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WHITE })
    }

    private fun sparkle(canvas: Canvas, cx: Float, cy: Float, r: Float, alpha: Int) {
        val p = Path().apply {
            moveTo(cx, cy - r)
            lineTo(cx + r * 0.3f, cy - r * 0.3f)
            lineTo(cx + r, cy)
            lineTo(cx + r * 0.3f, cy + r * 0.3f)
            lineTo(cx, cy + r)
            lineTo(cx - r * 0.3f, cy + r * 0.3f)
            lineTo(cx - r, cy)
            lineTo(cx - r * 0.3f, cy - r * 0.3f)
            close()
        }
        canvas.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WHITE; this.alpha = alpha })
    }

    /** Solo comandos M y L con coordenadas absolutas ("M10,20 L30,40 ..."). */
    private fun parsePolyline(data: String): Path {
        val path = Path()
        data.trim().split(" ").forEach { token ->
            val command = token.first()
            val (x, y) = token.drop(1).split(",").map { it.toFloat() }
            if (command == 'M') path.moveTo(x, y) else path.lineTo(x, y)
        }
        return path
    }
}
