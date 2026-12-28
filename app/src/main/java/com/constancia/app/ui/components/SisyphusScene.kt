package com.constancia.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.constancia.app.core.art.ArtRenderer
import com.constancia.app.core.art.SisyphusArt
import com.constancia.app.domain.stats.WidgetPose

/**
 * Sísifo a la derecha y el paisaje a todo lo ancho. Es decorativo: quien lo use describe la racha.
 * @param alignEnd si es falso, la escena se centra.
 */
@Composable
fun SisyphusScene(pose: WidgetPose, days: Int, modifier: Modifier = Modifier, alignEnd: Boolean = true) {
    Canvas(modifier) {
        val scale = size.height / SisyphusArt.SIZE
        val free = size.width - size.height
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            canvas.save()
            canvas.clipRect(0f, 0f, size.width, size.height)
            canvas.translate(if (alignEnd) free else free / 2f, 0f)
            canvas.scale(scale, scale)
            ArtRenderer.scene(canvas, pose, days)
            canvas.restore()
        }
    }
}
