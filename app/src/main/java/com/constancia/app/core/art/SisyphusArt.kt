package com.constancia.app.core.art

import com.constancia.app.domain.stats.WidgetPose

/** Trazo de una ilustración: relleno y/o contorno, en ARGB. [path] usa la sintaxis de SVG. */
data class ArtShape(
    val path: String,
    val fill: Int? = null,
    val stroke: Int? = null,
    val width: Float = 0f,
)

/** Una escena en un lienzo de 200×200. La roca lleva dentro el número de la racha. */
data class ArtScene(
    /** Paisaje: se extiende a los lados para llenar formatos apaisados. */
    val backdrop: List<ArtShape>,
    val shapes: List<ArtShape>,
    val rock: Rock?,
    /** Delante de la roca (manos, sudor, saludo). */
    val front: List<ArtShape> = emptyList(),
    /** Aviso de que hoy falta algo. */
    val alert: List<ArtShape> = emptyList(),
) {
    data class Rock(val cx: Float, val cy: Float, val r: Float)
}

/**
 * Sísifo, dibujado una sola vez como datos (sin Android) para que el widget, la app, la montaña y la
 * tarjeta de compartir enseñen exactamente la misma figura.
 */
object SisyphusArt {
    /** Lado del lienzo en el que están dibujadas las escenas. */
    const val SIZE = 200f

    private fun c(argb: Long) = argb.toInt()

    private val SKIN = c(0xFFF2C196)
    private val SKIN_FAR = c(0xFFD9A071)
    private val HAIR = c(0xFF3B2A20)
    private val CLOTH = c(0xFFFFFFFF)
    private val CLOTH_SHADE = c(0xFFD9DEE4)
    private val BELT = c(0xFFE0A83A)
    private val ROCK = c(0xFFEBDCC3)
    private val ROCK_LIGHT = c(0xFFF8EFDF)
    private val ROCK_SHADE = c(0xFFCDB892)
    private val HILL = c(0x40FFFFFF)
    private val HILL_FAR = c(0x1FFFFFFF)
    private val HILL_EDGE = c(0x59FFFFFF)
    private val SUN = c(0x2EFFFFFF)
    private val ALERT = c(0xFFFF4D4D)
    private val WHITE = c(0xFFFFFFFF)
    val NUMBER = c(0xFF3A2A12)

    private fun limb(path: String, color: Int, width: Float) = ArtShape(path, stroke = color, width = width)
    private fun disc(cx: Float, cy: Float, r: Float, color: Int) = ArtShape(circle(cx, cy, r), fill = color)
    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r},$cy a$r,$r 0 1,0 ${2 * r},0 a$r,$r 0 1,0 ${-2 * r},0 Z"

    private fun ground(y: (Float) -> Float) = "M-400,${y(-400f)} L600,${y(600f)} L600,900 L-400,900 Z"
    private fun slope(x: Float) = 178f - 0.45f * x

    private val farHills = ArtShape(
        "M-400,150 L-300,96 L-220,140 L-130,84 L-40,136 L30,92 L96,132 L170,78 L250,134 L340,90 L430,140 L520,100 L600,140 L600,900 L-400,900 Z",
        fill = HILL_FAR,
    )

    fun scene(pose: WidgetPose): ArtScene = when (pose) {
        WidgetPose.WAVING -> waving
        WidgetPose.PUSHING -> pushing
        WidgetPose.SUMMIT -> summit
    }

    /** Roca con facetas; mantiene libre el centro para el número. */
    fun rockShapes(rock: ArtScene.Rock): List<ArtShape> {
        fun p(points: String) = points.trim().split(" ").mapIndexed { i, pt ->
            val (x, y) = pt.split(",").map { it.toFloat() }
            (if (i == 0) "M" else "L") + "${rock.cx + x * rock.r},${rock.cy + y * rock.r}"
        }.joinToString(" ") + " Z"

        val body = p("-0.36,-0.88 0.20,-0.92 0.66,-0.66 0.92,-0.16 0.86,0.40 0.50,0.82 -0.08,0.92 -0.62,0.70 -0.91,0.20 -0.80,-0.44")
        return listOf(
            ArtShape(body, fill = ROCK, stroke = ROCK, width = rock.r * 0.14f),
            ArtShape(p("-0.36,-0.88 0.20,-0.92 0.08,-0.70 -0.50,-0.46 -0.72,0.02 -0.91,0.20 -0.80,-0.44"), fill = ROCK_LIGHT, stroke = ROCK_LIGHT, width = rock.r * 0.10f),
            ArtShape(p("0.92,-0.16 0.86,0.40 0.50,0.82 -0.08,0.92 -0.62,0.70 -0.06,0.68 0.44,0.52 0.72,0.18"), fill = ROCK_SHADE, stroke = ROCK_SHADE, width = rock.r * 0.10f),
        )
    }

    // ------------------------------------------------------------------ Escenas

    /** Racha en juego: empuja con todo el cuerpo. */
    private val pushing = ArtScene(
        backdrop = listOf(
            disc(38f, 44f, 20f, SUN),
            farHills,
            ArtShape(ground(::slope), fill = HILL, stroke = HILL_EDGE, width = 2.5f),
        ),
        rock = ArtScene.Rock(122f, 74f, 42f),
        shapes = listOf(
            // Pierna y brazo del fondo
            limb("M43,121 L58,130 L55,150", SKIN_FAR, 9f),
            limb("M55,150 L62,149", SKIN_FAR, 6.5f),
            limb("M60,92 L72,82 L84,64", SKIN_FAR, 7f),
            // Pierna de apoyo, estirada
            limb("M41,121 L30,141 L15,167", SKIN, 10f),
            limb("M15,168 L23,166", SKIN, 6.5f),
            // Túnica y torso
            ArtShape(
                "M50,86 Q57,80 65,86 L68,95 Q62,106 57,114 L60,129 Q46,136 29,131 L35,112 Q40,98 50,86 Z",
                fill = CLOTH,
            ),
            ArtShape("M50,86 Q40,98 35,112 L29,131 Q36,134 43,134 Q42,112 54,92 Z", fill = CLOTH_SHADE),
            limb("M36,112 L57,116", BELT, 4f),
            // Cabeza agachada, pelo y barba
            disc(71f, 76f, 9.5f, SKIN),
            ArtShape("M62,80 Q58,66 69,64.5 Q80,64 81,73 Q73,70 70,75 Q69,80 65,82 Z", fill = HAIR),
            ArtShape("M72,82 Q78,82 80.5,77 Q83,86 75,90 Q69,89 68,83 Z", fill = HAIR),
        ),
        front = listOf(
            // Brazo de delante, con la mano sobre la roca
            limb("M59,93 L70,101 L85,91", SKIN, 8f),
            // Gotas de sudor
            ArtShape("M52,62 q-4,5 0,7.5 q4,-2.5 0,-7.5 Z", fill = WHITE),
            ArtShape("M43,70 q-3,4 0,6 q3,-2 0,-6 Z", fill = WHITE),
        ),
        alert = listOf(
            ArtShape(circle(158f, 38f, 12f), fill = ALERT, stroke = WHITE, width = 3.5f),
            limb("M158,31.5 L158,39.5", WHITE, 3.6f),
            disc(158f, 45f, 2.1f, WHITE),
        ),
    )

    private fun crest(x: Float) = if (x < 118f) slope(x) else slope(118f)

    /** Hoy completado: en la cima, con los brazos en alto. */
    private val summit = ArtScene(
        backdrop = listOf(
            disc(66f, 62f, 58f, c(0x1AFFFFFF)),
            disc(66f, 62f, 42f, SUN),
            farHills,
            ArtShape(
                "M-400,${crest(-400f)} L100,${crest(100f)} Q112,${crest(118f)} 126,${crest(118f)} L600,${crest(118f)} L600,900 L-400,900 Z",
                fill = HILL,
                stroke = HILL_EDGE,
                width = 2.5f,
            ),
        ),
        rock = ArtScene.Rock(146f, 80f, 43f),
        shapes = listOf(
            // Piernas
            limb("M69,112 L78,126 L78,142", SKIN_FAR, 9f),
            limb("M78,142 L85,140.5", SKIN_FAR, 6.5f),
            limb("M63,112 L58,130 L53,152", SKIN, 10f),
            limb("M53,153.5 L61,151", SKIN, 6.5f),
            // Brazos en alto
            limb("M73,78 L86,66 L87,47", SKIN_FAR, 7.5f),
            limb("M59,78 L46,66 L44,47", SKIN, 8f),
            // Túnica
            ArtShape("M57,72 Q66,68 75,72 L78,98 L83,119 Q67,127 50,120 L56,98 Z", fill = CLOTH),
            ArtShape("M57,72 L56,98 L50,120 Q56,123 62,124 L63,98 L63,70 Z", fill = CLOTH_SHADE),
            limb("M56,98 L78,98", BELT, 4f),
            // Cabeza
            limb("M66,70 L66,64", SKIN, 8f),
            disc(66f, 55f, 10.5f, SKIN),
            ArtShape("M55.5,57 Q53,43 66,42.5 Q79,43 76.5,57 Q75,50 70,49 Q61,48.500 58,51 Q56,53 55.5,57 Z", fill = HAIR),
            ArtShape("M57,58 Q58,70 66,71 Q74,70 75,58 Q71,61.500 66,61 Q61,61.500 57,58 Z", fill = HAIR),
            limb("M62.5,55 L62.5,55.2", HAIR, 2.6f),
            limb("M69.5,55 L69.5,55.2", HAIR, 2.6f),
            limb("M63.200,63.500 Q66,66 68.800,63.500", WHITE, 1.8f),
        ),
        front = listOf(
            ArtShape(star(28f, 34f, 8f), fill = WHITE),
            ArtShape(star(108f, 28f, 6f), fill = WHITE),
            ArtShape(star(18f, 74f, 5f), fill = WHITE),
        ),
    )

    /** Sin racha: saluda al pie de la cuesta, invitando a empezar. */
    private val waving = ArtScene(
        backdrop = listOf(
            disc(152f, 48f, 22f, SUN),
            farHills,
            ArtShape("M-400,158 L60,158 Q104,158 130,136 L200,76 L600,-270 L600,900 L-400,900 Z", fill = HILL, stroke = HILL_EDGE, width = 2.5f),
        ),
        rock = null,
        shapes = listOf(
            // Piernas
            limb("M88,112 L92,132 L92,152", SKIN_FAR, 10f),
            limb("M92,154 L99,154", SKIN_FAR, 6.5f),
            limb("M78,112 L75,132 L74,152", SKIN, 10.5f),
            limb("M74,154 L81,154", SKIN, 6.5f),
            // Brazo en jarras
            limb("M74,79 L59,92 L70,103", SKIN, 8f),
            // Brazo que saluda
            limb("M93,79 L111,72 L116,51", SKIN_FAR, 8f),
            disc(116.5f, 47f, 6f, SKIN_FAR),
            // Túnica
            ArtShape("M73,72 Q83,68 93,72 L95,99 L101,121 Q84,129 65,121 L72,99 Z", fill = CLOTH),
            ArtShape("M73,72 L72,99 L65,121 Q71,124 78,125 L79,99 L79,70 Z", fill = CLOTH_SHADE),
            limb("M72,99 L95,99", BELT, 4f),
            // Cabeza
            limb("M83,70 L83,64", SKIN, 8.5f),
            disc(83f, 53f, 12f, SKIN),
            ArtShape("M71,55 Q68,39 83,38.500 Q98,39 95,55 Q93.500,47.500 88,46.500 Q78,45.500 74,49 Q71.500,51 71,55 Z", fill = HAIR),
            ArtShape("M72.500,56 Q74,70 83,71.500 Q92,70 93.500,56 Q89,60.500 83,60 Q77,60.500 72.500,56 Z", fill = HAIR),
            limb("M79,53 L79,53.2", HAIR, 2.9f),
            limb("M87.500,53 L87.500,53.2", HAIR, 2.9f),
            limb("M79.500,62.800 Q83,66 86.500,62.800", WHITE, 2f),
        ),
        front = listOf(
            limb("M128,40 Q132,46 129,53", c(0xCCFFFFFF), 3f),
            limb("M135,34 Q142,45 137,57", c(0xCCFFFFFF), 3f),
        ),
    )

    private fun star(x: Float, y: Float, r: Float): String {
        val k = r * 0.26f
        return "M$x,${y - r} L${x + k},${y - k} L${x + r},$y L${x + k},${y + k} L$x,${y + r} L${x - k},${y + k} L${x - r},$y L${x - k},${y - k} Z"
    }
}
