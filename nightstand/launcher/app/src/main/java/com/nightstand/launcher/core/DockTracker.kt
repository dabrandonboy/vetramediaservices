package com.nightstand.launcher.core

import kotlin.math.acos
import kotlin.math.sqrt

/** Where the tablet is. Everything on screen follows from this. */
enum class Place { DOCKED, IN_HAND }

/**
 * Works out whether the tablet is on the stand.
 *
 * Power alone is not enough: when the battery guard switches the smart plug off, the tablet is
 * unplugged but still sitting on the stand. In that state it counts as docked until it is moved.
 */
class DockTracker {
    var place: Place = Place.IN_HAND
        private set

    private var restingGravity: FloatArray? = null
    private var tiltedSince: Long? = null

    fun onPower(plugged: Boolean, guardHoldsPowerOff: Boolean): Place {
        if (plugged) {
            place = Place.DOCKED
            clearRest()
        } else if (!guardHoldsPowerOff) {
            place = Place.IN_HAND
            clearRest()
        }
        return place
    }

    /** Feed gravity readings only while the guard holds the power off. */
    fun onGravity(x: Float, y: Float, z: Float, nowMs: Long): Place {
        if (place != Place.DOCKED) return place
        val rest = restingGravity
        if (rest == null) {
            restingGravity = floatArrayOf(x, y, z)
            return place
        }
        if (angleDegrees(rest, x, y, z) < LIFT_DEGREES) {
            tiltedSince = null
            return place
        }
        val since = tiltedSince ?: nowMs.also { tiltedSince = it }
        if (nowMs - since >= LIFT_MS) {
            place = Place.IN_HAND
            clearRest()
        }
        return place
    }

    private fun clearRest() {
        restingGravity = null
        tiltedSince = null
    }

    private fun angleDegrees(a: FloatArray, x: Float, y: Float, z: Float): Double {
        val dot = a[0] * x + a[1] * y + a[2] * z
        val lengths = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]) * sqrt(x * x + y * y + z * z)
        if (lengths == 0f) return 0.0
        return Math.toDegrees(acos((dot / lengths).coerceIn(-1f, 1f).toDouble()))
    }

    companion object {
        /** More than a screen tap can rock the stand, less than any real pick-up. */
        const val LIFT_DEGREES = 12.0
        const val LIFT_MS = 700L
    }
}
