package com.constancia.app.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.constancia.app.core.color.Palette
import com.constancia.app.core.color.ThemePalette
import com.constancia.app.domain.model.ThemeColors
import com.constancia.app.domain.model.ThemePreset

/** Color de la zona "Rachas y progreso" (barra del día, mapa de calor y evolución mensual). */
val LocalProgressColor = staticCompositionLocalOf { Color(0xFF00897B) }

/** Color base de la escena de Sísifo: el de la zona "Widget", para que app y widget vayan a juego. */
val LocalSceneColor = staticCompositionLocalOf { Color(0xFF00897B) }

/**
 * @param themeColors colores de las cinco zonas; null = Material You (Android 12+). En versiones
 *  anteriores Material You no existe y se usa el tema Constancia.
 */
@Composable
fun ConstanciaTheme(
    darkTheme: Boolean,
    themeColors: ThemeColors?,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val dynamicAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val (scheme, progress) = remember(themeColors, darkTheme, dynamicAvailable) {
        if (themeColors == null && dynamicAvailable) {
            val dynamic = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            dynamic to dynamic.tertiary
        } else {
            val palette = ThemePalette.build(themeColors ?: ThemePreset.DEFAULT.colors!!, darkTheme)
            palette.toColorScheme(darkTheme) to Color(palette.progress)
        }
    }
    val scene = themeColors?.widget?.let { Color(it) }
        ?: if (dynamicAvailable) scheme.primary else Color(ThemePreset.DEFAULT.colors!!.widget)
    CompositionLocalProvider(LocalProgressColor provides progress, LocalSceneColor provides scene) {
        MaterialTheme(colorScheme = scheme, typography = ConstanciaTypography, shapes = ConstanciaShapes, content = content)
    }
}

private fun Palette.toColorScheme(dark: Boolean): ColorScheme {
    val c = { argb: Int -> Color(argb) }
    return if (dark) {
        darkColorScheme(
            primary = c(primary), onPrimary = c(onPrimary),
            primaryContainer = c(primaryContainer), onPrimaryContainer = c(onPrimaryContainer),
            secondary = c(secondary), onSecondary = c(onSecondary),
            secondaryContainer = c(secondaryContainer), onSecondaryContainer = c(onSecondaryContainer),
            tertiary = c(tertiary), onTertiary = c(onTertiary),
            tertiaryContainer = c(tertiaryContainer), onTertiaryContainer = c(onTertiaryContainer),
            background = c(background), onBackground = c(onBackground),
            surface = c(background), onSurface = c(onBackground),
            surfaceVariant = c(surfaceVariant), onSurfaceVariant = c(onSurfaceVariant),
            surfaceContainerLowest = c(surfaceContainerLowest), surfaceContainerLow = c(surfaceContainerLow),
            surfaceContainer = c(surfaceContainer), surfaceContainerHigh = c(surfaceContainerHigh),
            surfaceContainerHighest = c(surfaceContainerHighest),
            outline = c(outline), outlineVariant = c(outlineVariant),
        )
    } else {
        lightColorScheme(
            primary = c(primary), onPrimary = c(onPrimary),
            primaryContainer = c(primaryContainer), onPrimaryContainer = c(onPrimaryContainer),
            secondary = c(secondary), onSecondary = c(onSecondary),
            secondaryContainer = c(secondaryContainer), onSecondaryContainer = c(onSecondaryContainer),
            tertiary = c(tertiary), onTertiary = c(onTertiary),
            tertiaryContainer = c(tertiaryContainer), onTertiaryContainer = c(onTertiaryContainer),
            background = c(background), onBackground = c(onBackground),
            surface = c(background), onSurface = c(onBackground),
            surfaceVariant = c(surfaceVariant), onSurfaceVariant = c(onSurfaceVariant),
            surfaceContainerLowest = c(surfaceContainerLowest), surfaceContainerLow = c(surfaceContainerLow),
            surfaceContainer = c(surfaceContainer), surfaceContainerHigh = c(surfaceContainerHigh),
            surfaceContainerHighest = c(surfaceContainerHighest),
            outline = c(outline), outlineVariant = c(outlineVariant),
        )
    }
}
