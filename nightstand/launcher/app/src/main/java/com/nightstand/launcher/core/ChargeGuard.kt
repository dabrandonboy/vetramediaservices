package com.nightstand.launcher.core

enum class PlugCommand { ON, OFF }

data class ChargeLimits(val low: Int, val high: Int) {
    init {
        require(low in 20..90 && high in 30..100 && high - low >= 5) { "Bad limits $low-$high" }
    }
}

/**
 * Keeps the battery between two levels by switching a smart plug.
 *
 * It is a plain decision function, so the caller can retry a failed switch just by asking again.
 */
class ChargeGuard(private val limits: ChargeLimits) {
    private var coolingDown = false

    /**
     * @param plugged what the tablet itself sees, which is the truth about the plug
     * @return the switch to make now, or null if the plug is already right
     */
    fun decide(level: Int, plugged: Boolean, tempC: Float, place: Place): PlugCommand? {
        if (tempC >= HOT_C) coolingDown = true
        if (tempC <= COOL_C) coolingDown = false

        // Off the stand, always leave the plug live, so that it charges when it is put back.
        if (place == Place.IN_HAND) return PlugCommand.ON

        // A nearly empty battery beats every other rule.
        if (level <= FLOOR) return if (plugged) null else PlugCommand.ON
        if (coolingDown) return if (plugged) PlugCommand.OFF else null
        return when {
            plugged && level >= limits.high -> PlugCommand.OFF
            !plugged && level <= limits.low -> PlugCommand.ON
            else -> null
        }
    }

    companion object {
        const val HOT_C = 42f
        const val COOL_C = 37f
        const val FLOOR = 15
    }
}
