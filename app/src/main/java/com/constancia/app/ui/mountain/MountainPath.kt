package com.constancia.app.ui.mountain

import com.constancia.app.domain.model.MilestoneType

/** Geometría de la subida, en fracciones del lienzo (0,0 = arriba a la izquierda). Sin Android: testeable. */
object MountainPath {
    /** Días de cada parada: la base y un campamento por hito. */
    val stops: List<Int> = listOf(0) + MilestoneType.entries.map { it.thresholdDays }

    data class Point(val x: Float, val y: Float)

    private const val BASE_Y = 0.93f
    private const val SUMMIT_Y = 0.13f

    /** En zigzag y cada vez más estrecho; la cima queda en el centro. */
    fun stop(index: Int): Point {
        val last = stops.lastIndex
        val t = index.toFloat() / last
        val side = if (index % 2 == 0) -1 else 1
        val x = if (index == last) 0.5f else 0.5f + side * 0.29f * (1 - 0.55f * t)
        return Point(x, BASE_Y + (SUMMIT_Y - BASE_Y) * t)
    }

    /** Tramo en el que se está y cuánto se lleva de él (0..1). Pasado el año, en la cima. */
    fun segment(days: Int): Pair<Int, Float> {
        val i = stops.indexOfLast { it <= days.coerceAtLeast(0) }
        if (i == stops.lastIndex) return stops.lastIndex - 1 to 1f
        return i to (days.coerceAtLeast(0) - stops[i]).toFloat() / (stops[i + 1] - stops[i])
    }

    fun position(days: Int): Point {
        val (i, f) = segment(days)
        val a = stop(i)
        val b = stop(i + 1)
        return Point(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)
    }

    /** ¿El tramo actual sube hacia la izquierda? (Sísifo se dibuja en espejo.) */
    fun climbsLeft(days: Int): Boolean {
        val i = segment(days).first
        return stop(i + 1).x < stop(i).x
    }
}
