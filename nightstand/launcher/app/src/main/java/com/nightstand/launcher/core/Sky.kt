package com.nightstand.launcher.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A point on the arch. x runs 0 (left foot) to 1 (right foot), y runs 0 (feet) to 1 (crown). */
data class ArchPoint(val x: Float, val y: Float)

/** Where the sun or moon sits on the arch. */
data class SkyPosition(val isDay: Boolean, val fraction: Float) {
    fun onArch(): ArchPoint {
        val angle = PI * (1.0 - fraction)
        return ArchPoint(((cos(angle) + 1) / 2).toFloat(), sin(angle).toFloat())
    }
}

object Sky {
    private const val DAY_MS = 86_400_000L

    /** @param sunrises, sunsets one per day in time order, starting today */
    fun position(nowMs: Long, sunrises: List<Long>, sunsets: List<Long>): SkyPosition? {
        val rise = sunrises.firstOrNull() ?: return null
        val set = sunsets.firstOrNull() ?: return null
        // Midnight sun and polar night have no useful arc.
        if (set <= rise) return null
        if (nowMs in rise until set) return SkyPosition(true, fraction(nowMs, rise, set))

        return if (nowMs < rise) {
            SkyPosition(false, fraction(nowMs, set - DAY_MS, rise))
        } else {
            SkyPosition(false, fraction(nowMs, set, sunrises.getOrNull(1) ?: (rise + DAY_MS)))
        }
    }

    private fun fraction(now: Long, from: Long, to: Long): Float =
        ((now - from).toFloat() / (to - from)).coerceIn(0f, 1f)
}

/**
 * Moves the whole always-on picture a little each minute, so that no pixel of the OLED panel
 * shows the same edge all night. The two periods share no factor, so the path takes days to repeat.
 */
object PixelDrift {
    const val MAX_X_DP = 22f
    const val MAX_Y_DP = 14f

    fun offsetDp(epochMinute: Long): Pair<Float, Float> {
        val x = MAX_X_DP * sin(2 * PI * (epochMinute % 97) / 97)
        val y = MAX_Y_DP * sin(2 * PI * (epochMinute % 61) / 61)
        return x.toFloat() to y.toFloat()
    }
}
