package com.constancia.app.core.art

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.PathParser
import com.constancia.app.domain.stats.WidgetPose
import java.util.concurrent.ConcurrentHashMap

/** Dibuja las ilustraciones de [SisyphusArt] en cualquier Canvas: widget, pantallas e imagen compartida. */
object ArtRenderer {

    private val paths = ConcurrentHashMap<String, Path>()

    /** Una ruta no cambia nunca: se interpreta una sola vez. */
    private fun path(data: String): Path = paths.getOrPut(data) { PathParser().parsePathString(data).toPath().asAndroidPath() }

    fun shapes(canvas: Canvas, shapes: List<ArtShape>) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (shape in shapes) {
            val p = path(shape.path)
            if (shape.fill != null) {
                paint.style = Paint.Style.FILL
                paint.color = shape.fill
                canvas.drawPath(p, paint)
            }
            if (shape.stroke != null) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = shape.width
                paint.color = shape.stroke
                canvas.drawPath(p, paint)
            }
        }
    }

    /**
     * Escena en su lienzo de [SisyphusArt.SIZE]×[SisyphusArt.SIZE]; quien llama ya ha escalado el canvas.
     * @param backdrop dibujar también el paisaje.
     * @param mirrored mirando a la izquierda (el número no se invierte).
     * @param alert enseñar el aviso "!" de lo que falta hoy.
     */
    fun scene(
        canvas: Canvas,
        pose: WidgetPose,
        days: Int,
        backdrop: Boolean = true,
        mirrored: Boolean = false,
        alert: Boolean = true,
    ) {
        val scene = SisyphusArt.scene(pose)
        canvas.save()
        if (mirrored) canvas.scale(-1f, 1f, SisyphusArt.SIZE / 2, 0f)
        if (backdrop) shapes(canvas, scene.backdrop)
        shapes(canvas, scene.shapes)
        scene.rock?.let { shapes(canvas, SisyphusArt.rockShapes(it)) }
        shapes(canvas, scene.front)
        if (alert) shapes(canvas, scene.alert)
        canvas.restore()
        scene.rock?.let { rock ->
            number(canvas, days.toString(), if (mirrored) SisyphusArt.SIZE - rock.cx else rock.cx, rock.cy, rock.r)
        }
    }

    private fun number(canvas: Canvas, text: String, cx: Float, cy: Float, r: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SisyphusArt.NUMBER
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            textSize = r * when (text.length) {
                1, 2 -> 0.98f
                3 -> 0.74f
                else -> 0.56f
            }
        }
        val m = paint.fontMetrics
        canvas.drawText(text, cx, cy - (m.ascent + m.descent) / 2f, paint)
    }
}
