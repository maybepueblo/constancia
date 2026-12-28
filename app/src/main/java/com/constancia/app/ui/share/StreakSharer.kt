package com.constancia.app.ui.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import com.constancia.app.R
import com.constancia.app.core.art.ArtRenderer
import com.constancia.app.core.art.SisyphusArt
import com.constancia.app.core.color.ColorMath
import com.constancia.app.core.color.ThemePalette
import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.stats.WidgetPose
import com.constancia.app.ui.backup.BackupFiles
import com.constancia.app.ui.components.formatMedium
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject

/**
 * @param text frase bajo la escena ("días de constancia").
 * @param title nombre del hábito; null para la racha global.
 */
data class ShareCard(val days: Int, val text: String, val color: Int, val title: String? = null)

/** Imagen vertical con la racha y los colores del tema. Solo sale del móvil si el usuario la comparte. */
class StreakSharer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val files: BackupFiles,
    private val time: TimeProvider,
) {
    suspend fun share(activityContext: Context, card: ShareCard) {
        val bytes = withContext(Dispatchers.Default) {
            val bitmap = render(card)
            ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }
        val file = files.prepare(FILE_NAME, MIME, bytes)
        val send = Intent(Intent.ACTION_SEND)
            .setType(MIME)
            .putExtra(Intent.EXTRA_STREAM, file.uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .apply { clipData = ClipData.newRawUri(file.name, file.uri) }
        activityContext.startActivity(Intent.createChooser(send, context.getString(R.string.action_share)))
    }

    private fun render(card: ShareCard): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val (start, end) = ThemePalette.widgetGradient(card.color, WidgetPose.SUMMIT)
        canvas.drawPaint(
            Paint().apply {
                shader = LinearGradient(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), start, end, Shader.TileMode.CLAMP)
            },
        )
        canvas.save()
        canvas.translate(0f, SCENE_TOP)
        canvas.scale(WIDTH / SisyphusArt.SIZE, WIDTH / SisyphusArt.SIZE)
        ArtRenderer.scene(canvas, WidgetPose.SUMMIT, card.days)
        canvas.restore()

        // La ladera aclara la mitad de abajo: el texto se elige para ese fondo, no para el degradado.
        val hill = ColorMath.mix(end, ColorMath.WHITE, 0.25f)
        val ink = ColorMath.onColor(hill)
        val center = WIDTH / 2f
        line(canvas, card.days.toString(), center, 1010f, 210f, ink)
        line(canvas, card.text, center, 1090f, 60f, ink)
        card.title?.let { line(canvas, it, center, 1165f, 50f, ink) }
        line(
            canvas,
            "${context.getString(R.string.app_name)} · ${time.today().formatMedium()}",
            center,
            HEIGHT - 60f,
            36f,
            ink,
        )
        return bitmap
    }

    private fun line(canvas: Canvas, text: String, x: Float, y: Float, size: Float, color: Int) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            textAlign = Paint.Align.CENTER
            typeface = context.resources.getFont(R.font.nunito_extrabold)
        }
        val fitted = TextUtils.ellipsize(text, paint, WIDTH - 120f, TextUtils.TruncateAt.END)
        canvas.drawText(fitted.toString(), x, y, paint)
    }

    private companion object {
        const val WIDTH = 1080
        const val HEIGHT = 1350
        const val SCENE_TOP = -20f
        const val FILE_NAME = "mi-racha.png"
        const val MIME = "image/png"
    }
}
