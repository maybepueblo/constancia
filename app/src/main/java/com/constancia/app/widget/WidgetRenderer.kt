package com.constancia.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.constancia.app.core.art.ArtRenderer
import com.constancia.app.core.art.SisyphusArt
import com.constancia.app.core.color.ThemePalette
import com.constancia.app.domain.stats.WidgetPose
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Dibuja el widget como una sola imagen: así el número queda siempre centrado dentro de la roca,
 * sea cual sea el tamaño. La escena (SisyphusArt) se escala al centro.
 */
object WidgetRenderer {

    private const val MAX_SIDE_PX = 720 // límite de memoria de RemoteViews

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

        // Escena centrada; el paisaje sigue hacia los lados en widgets apaisados.
        val s = min(w, h) / SisyphusArt.SIZE
        canvas.translate((w - SisyphusArt.SIZE * s) / 2f, (h - SisyphusArt.SIZE * s) / 2f)
        canvas.scale(s, s)
        ArtRenderer.scene(canvas, pose, streakDays)
        return bitmap
    }
}
