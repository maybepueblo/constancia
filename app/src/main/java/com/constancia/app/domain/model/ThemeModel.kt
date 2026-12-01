package com.constancia.app.domain.model

/** Las cinco zonas personalizables de la app. */
enum class ColorZone { PRIMARY, BACKGROUND, CARDS, PROGRESS, WIDGET }

/** Colores base (ARGB) elegidos para cada zona. Son los de modo claro; el oscuro se deriva solo. */
data class ThemeColors(
    val primary: Int,
    val background: Int,
    val cards: Int,
    val progress: Int,
    val widget: Int,
) {
    operator fun get(zone: ColorZone): Int = when (zone) {
        ColorZone.PRIMARY -> primary
        ColorZone.BACKGROUND -> background
        ColorZone.CARDS -> cards
        ColorZone.PROGRESS -> progress
        ColorZone.WIDGET -> widget
    }

    fun with(zone: ColorZone, argb: Int): ThemeColors = when (zone) {
        ColorZone.PRIMARY -> copy(primary = argb)
        ColorZone.BACKGROUND -> copy(background = argb)
        ColorZone.CARDS -> copy(cards = argb)
        ColorZone.PROGRESS -> copy(progress = argb)
        ColorZone.WIDGET -> copy(widget = argb)
    }

    fun toList(): List<Int> = listOf(primary, background, cards, progress, widget)

    companion object {
        fun fromList(values: List<Int>): ThemeColors? =
            if (values.size == 5) ThemeColors(values[0], values[1], values[2], values[3], values[4]) else null
    }
}

private fun c(hex: Long): Int = hex.toInt()

/**
 * Temas de partida. MATERIAL_YOU toma los colores del fondo de pantalla (Android 12+).
 * CUSTOM = el usuario ha cambiado alguna zona; sus colores se guardan aparte.
 */
enum class ThemePreset(val colors: ThemeColors?) {
    CONSTANCIA(ThemeColors(c(0xFF00696B), c(0xFFF5FBF8), c(0xFFE4EFEC), c(0xFF00897B), c(0xFF1F8A86))),
    MARMOL(ThemeColors(c(0xFF6B5B4A), c(0xFFF8F6F2), c(0xFFECE7E0), c(0xFF8C7458), c(0xFF9C8B73))),
    OCASO(ThemeColors(c(0xFFC2410C), c(0xFFFFF7F0), c(0xFFFDE8D7), c(0xFFF08C00), c(0xFFFF7A1A))),
    EGEO(ThemeColors(c(0xFF1B5FA8), c(0xFFF4F8FC), c(0xFFE1ECF7), c(0xFF2F80C9), c(0xFF2F80C9))),
    INFRAMUNDO(ThemeColors(c(0xFFE5484D), c(0xFF17121B), c(0xFF241C2A), c(0xFFFF6B3D), c(0xFF8E1B2C))),
    MATERIAL_YOU(null),
    CUSTOM(null),
    ;

    companion object {
        val DEFAULT = CONSTANCIA
        val selectable: List<ThemePreset> = listOf(CONSTANCIA, MARMOL, OCASO, EGEO, INFRAMUNDO, MATERIAL_YOU)
    }
}
