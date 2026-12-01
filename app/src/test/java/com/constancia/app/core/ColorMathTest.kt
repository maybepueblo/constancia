package com.constancia.app.core

import com.constancia.app.core.color.ColorMath
import com.constancia.app.core.color.ThemePalette
import com.constancia.app.domain.model.ThemeColors
import com.constancia.app.domain.model.ThemePreset
import com.constancia.app.domain.stats.DayState
import com.constancia.app.domain.stats.GlobalStreak
import com.constancia.app.domain.stats.WidgetPose
import com.constancia.app.domain.stats.widgetPose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ColorMathTest {

    private fun hex(s: String) = ColorMath.parseHex(s)!!

    @Test fun `contraste wcag de referencia`() {
        assertEquals(21.0, ColorMath.contrast(ColorMath.WHITE, 0xFF000000.toInt()), 0.01)
        assertEquals(1.0, ColorMath.contrast(hex("#777777"), hex("#777777")), 0.001)
    }

    @Test fun `texto blanco sobre oscuro y tinta sobre claro`() {
        assertEquals(ColorMath.WHITE, ColorMath.onColor(hex("#0E4D4F")))
        assertEquals(ColorMath.INK, ColorMath.onColor(hex("#FFF7F0")))
    }

    @Test fun `hsl y hsv ida y vuelta`() {
        listOf("#C2410C", "#2F80C9", "#17121B", "#ECE7E0", "#00FF00").forEach { h ->
            val c = hex(h)
            val hsl = ColorMath.toHsl(c)
            val back = ColorMath.fromHsl(hsl[0], hsl[1], hsl[2])
            assertTrue(h, channelsClose(c, back))
            val hsv = ColorMath.toHsv(c)
            assertTrue(h, channelsClose(c, ColorMath.fromHsv(hsv[0], hsv[1], hsv[2])))
        }
    }

    @Test fun `hex valido e invalido`() {
        assertEquals("#2F80C9", ColorMath.toHex(hex("2f80c9")))
        assertNull(ColorMath.parseHex("#12345"))
        assertNull(ColorMath.parseHex("#GG0000"))
    }

    @Test fun `ensureContrast aclara sobre oscuro y oscurece sobre claro`() {
        val dark = hex("#121212")
        val adjusted = ColorMath.ensureContrast(hex("#3A1C71"), dark, 3.0)
        assertTrue(ColorMath.contrast(adjusted, dark) >= 3.0)
        val light = hex("#FFFFFF")
        val adjusted2 = ColorMath.ensureContrast(hex("#FFD54F"), light, 3.0)
        assertTrue(ColorMath.contrast(adjusted2, light) >= 3.0)
    }

    @Test fun `todos los temas son legibles en claro y oscuro`() {
        ThemePreset.entries.mapNotNull { it.colors }.forEach { colors ->
            listOf(false, true).forEach { dark ->
                val p = ThemePalette.build(colors, dark)
                assertTrue(ColorMath.contrast(p.onBackground, p.background) >= 4.5)
                assertTrue(ColorMath.contrast(p.onPrimary, p.primary) >= 3.0)
                assertTrue(ColorMath.contrast(p.primary, p.background) >= 3.0)
                assertTrue(ColorMath.contrast(p.progress, p.background) >= 3.0)
                assertTrue(ColorMath.contrast(p.onSurfaceVariant, p.surfaceContainerLow) >= 4.5)
                if (dark) assertTrue(ColorMath.luminance(p.background) < 0.12)
            }
        }
    }

    @Test fun `colores imposibles del usuario se corrigen`() {
        // Todo amarillo pálido: el sistema debe seguir siendo legible y las tarjetas distinguirse.
        val pale = hex("#FFF59D")
        val p = ThemePalette.build(ThemeColors(pale, pale, pale, pale, pale), dark = false)
        assertTrue(ColorMath.contrast(p.primary, p.background) >= 3.0)
        assertTrue(ColorMath.contrast(p.surfaceContainerLow, p.background) >= 1.05)
        assertTrue(ColorMath.contrast(p.onBackground, p.background) >= 4.5)
    }

    @Test fun `modo oscuro conserva el tono`() {
        val egeo = ThemePreset.EGEO.colors!!
        val bgDark = ThemePalette.build(egeo, dark = true).background
        val hueLight = ColorMath.toHsl(egeo.background)[0]
        val hueDark = ColorMath.toHsl(bgDark)[0]
        assertTrue(abs(hueLight - hueDark) < 12f)
    }

    @Test fun `degradado del widget mas vivo en la cima que empujando`() {
        val base = hex("#FF7A1A")
        val summit = ThemePalette.widgetGradient(base, WidgetPose.SUMMIT).first
        val pushing = ThemePalette.widgetGradient(base, WidgetPose.PUSHING).first
        assertTrue(ColorMath.toHsl(summit)[1] > ColorMath.toHsl(pushing)[1])
        assertTrue(ColorMath.luminance(summit) > ColorMath.luminance(pushing))
    }

    @Test fun `postura del widget segun la racha`() {
        fun s(days: Int, today: DayState, has: Boolean = true) =
            GlobalStreak(days, days, 0, 1, today, emptyList(), has)
        assertEquals(WidgetPose.WAVING, s(0, DayState.PENDING).widgetPose())
        assertEquals(WidgetPose.WAVING, s(0, DayState.PENDING, has = false).widgetPose())
        assertEquals(WidgetPose.PUSHING, s(5, DayState.PENDING).widgetPose())
        assertEquals(WidgetPose.SUMMIT, s(6, DayState.COMPLETE).widgetPose())
        assertEquals(WidgetPose.SUMMIT, s(6, DayState.REST).widgetPose())
    }

    private fun channelsClose(a: Int, b: Int) =
        abs(ColorMath.red(a) - ColorMath.red(b)) <= 2 &&
            abs(ColorMath.green(a) - ColorMath.green(b)) <= 2 &&
            abs(ColorMath.blue(a) - ColorMath.blue(b)) <= 2
}
