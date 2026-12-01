package com.constancia.app.core.color

import com.constancia.app.core.color.ColorMath.contrast
import com.constancia.app.core.color.ColorMath.ensureContrast
import com.constancia.app.core.color.ColorMath.fromHsl
import com.constancia.app.core.color.ColorMath.isDark
import com.constancia.app.core.color.ColorMath.luminance
import com.constancia.app.core.color.ColorMath.mix
import com.constancia.app.core.color.ColorMath.onColor
import com.constancia.app.core.color.ColorMath.toHsl
import com.constancia.app.domain.model.ThemeColors
import com.constancia.app.domain.stats.WidgetPose
import kotlin.math.max
import kotlin.math.min

/** Roles de color completos (equivalentes a los de Material 3), en ARGB. */
data class Palette(
    val primary: Int,
    val onPrimary: Int,
    val primaryContainer: Int,
    val onPrimaryContainer: Int,
    val secondary: Int,
    val onSecondary: Int,
    val secondaryContainer: Int,
    val onSecondaryContainer: Int,
    val tertiary: Int,
    val onTertiary: Int,
    val tertiaryContainer: Int,
    val onTertiaryContainer: Int,
    val background: Int,
    val onBackground: Int,
    val surfaceVariant: Int,
    val onSurfaceVariant: Int,
    val surfaceContainerLowest: Int,
    val surfaceContainerLow: Int,
    val surfaceContainer: Int,
    val surfaceContainerHigh: Int,
    val surfaceContainerHighest: Int,
    val outline: Int,
    val outlineVariant: Int,
    /** Zona "Rachas y progreso". */
    val progress: Int,
)

/**
 * Construye la paleta completa a partir de las cinco zonas.
 * - El texto se calcula siempre para ser legible (contraste WCAG).
 * - En modo oscuro, los fondos claros se oscurecen conservando el tono; los acentos se aclaran
 *   lo justo para seguir viéndose sobre el fondo.
 */
object ThemePalette {

    private const val ACCENT_CONTRAST = 3.0 // elementos gráficos y botones (WCAG 1.4.11)
    private const val TEXT_CONTRAST = 4.5
    private const val MIN_CARD_CONTRAST = 1.10

    fun build(colors: ThemeColors, dark: Boolean): Palette {
        val background = if (dark) darkSurface(colors.background, 0.09f) else colors.background
        var cards = if (dark) darkSurface(colors.cards, 0.15f) else colors.cards
        cards = separate(cards, background)

        val onBackground = onColor(background)
        val primary = ensureContrast(colors.primary, background, ACCENT_CONTRAST)
        val progress = ensureContrast(colors.progress, background, ACCENT_CONTRAST)
        val bgIsDark = isDark(background)

        val primaryContainer = mix(primary, background, if (bgIsDark) 0.62f else 0.80f)
        val secondaryBase = toHsl(primary).let { fromHsl(it[0], it[1] * 0.35f, it[2]) }
        val secondary = ensureContrast(secondaryBase, background, ACCENT_CONTRAST)
        val secondaryContainer = mix(secondary, cards, if (bgIsDark) 0.65f else 0.80f)
        val tertiaryContainer = mix(progress, background, if (bgIsDark) 0.62f else 0.80f)

        return Palette(
            primary = primary,
            onPrimary = onColor(primary),
            primaryContainer = primaryContainer,
            onPrimaryContainer = ensureContrast(primary, primaryContainer, TEXT_CONTRAST),
            secondary = secondary,
            onSecondary = onColor(secondary),
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = ensureContrast(onBackground, secondaryContainer, TEXT_CONTRAST),
            tertiary = progress,
            onTertiary = onColor(progress),
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = ensureContrast(progress, tertiaryContainer, TEXT_CONTRAST),
            background = background,
            onBackground = onBackground,
            surfaceVariant = mix(cards, onBackground, 0.06f),
            onSurfaceVariant = ensureContrast(mix(onBackground, background, 0.30f), cards, TEXT_CONTRAST),
            surfaceContainerLowest = mix(cards, background, 0.5f),
            surfaceContainerLow = cards,
            surfaceContainer = mix(cards, onBackground, 0.04f),
            surfaceContainerHigh = mix(cards, onBackground, 0.08f),
            surfaceContainerHighest = mix(cards, onBackground, 0.12f),
            outline = mix(onBackground, background, 0.50f),
            outlineVariant = mix(onBackground, background, 0.78f),
            progress = progress,
        )
    }

    /** Oscurece un fondo claro conservando su tono (un fondo ya oscuro se respeta). */
    private fun darkSurface(color: Int, lightness: Float): Int {
        if (luminance(color) < 0.10) return color
        val hsl = toHsl(color)
        return fromHsl(hsl[0], min(hsl[1], 0.22f), lightness)
    }

    /** Las tarjetas deben distinguirse del fondo aunque el usuario elija colores casi iguales. */
    private fun separate(cards: Int, background: Int): Int {
        if (contrast(cards, background) >= MIN_CARD_CONTRAST) return cards
        val hsl = toHsl(cards)
        val step = if (isDark(background)) 0.02f else -0.02f
        var l = hsl[2]
        repeat(25) {
            l = (l + step).coerceIn(0f, 1f)
            val candidate = fromHsl(hsl[0], hsl[1], l)
            if (contrast(candidate, background) >= MIN_CARD_CONTRAST) return candidate
        }
        return fromHsl(hsl[0], hsl[1], l)
    }

    // ------------------------------------------------------------ Widget

    /**
     * Degradado del widget (inicio, fin) según el estado, a partir del color elegido:
     * en la cima = vivo; empujando = apagado (invita a entrar); saludando = neutro.
     */
    fun widgetGradient(base: Int, pose: WidgetPose): Pair<Int, Int> {
        val hsl = toHsl(base)
        val (h, s, l) = Triple(hsl[0], hsl[1], hsl[2])
        return when (pose) {
            WidgetPose.SUMMIT -> fromHsl(h, min(s * 1.1f, 1f), min(l * 1.08f, 0.62f)) to
                fromHsl(h, s, max(l * 0.75f, 0.22f))
            WidgetPose.PUSHING -> fromHsl(h, s * 0.45f, l * 0.55f) to fromHsl(h, s * 0.35f, l * 0.35f)
            WidgetPose.WAVING -> fromHsl(h, s * 0.25f, max(l * 0.8f, 0.25f)) to fromHsl(h, s * 0.2f, max(l * 0.6f, 0.18f))
        }
    }
}
