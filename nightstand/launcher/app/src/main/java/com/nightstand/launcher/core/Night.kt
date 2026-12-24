package com.nightstand.launcher.core

/** The night hours, as minutes since midnight. The window can run past midnight. */
data class NightHours(val start: Int, val end: Int) {
    fun contains(minuteOfDay: Int): Boolean = when {
        start == end -> false
        start < end -> minuteOfDay in start until end
        else -> minuteOfDay >= start || minuteOfDay < end
    }
}

/** Says when the room has really gone dark, ignoring a hand or a shadow passing the sensor. */
class DarkRoom {
    var dark = false
        private set
    private var changingSince: Long? = null

    fun onLux(lux: Float, nowMs: Long): Boolean {
        val wantsChange = if (dark) lux > BRIGHT_LUX else lux < DARK_LUX
        if (!wantsChange) {
            changingSince = null
            return dark
        }
        val since = changingSince ?: nowMs.also { changingSince = it }
        val wait = if (dark) TO_BRIGHT_MS else TO_DARK_MS
        if (nowMs - since >= wait) {
            dark = !dark
            changingSince = null
        }
        return dark
    }

    companion object {
        const val DARK_LUX = 3f
        const val BRIGHT_LUX = 12f
        const val TO_DARK_MS = 60_000L
        const val TO_BRIGHT_MS = 4_000L
    }
}

/** The slow glow before an alarm: 0 is night, 1 is full daylight. */
object Dawn {
    const val RISE_MS = 20 * 60_000L
    const val HOLD_MS = 10 * 60_000L

    fun progress(nowMs: Long, alarmMs: Long?): Float {
        if (alarmMs == null) return 0f
        val untilAlarm = alarmMs - nowMs
        return when {
            untilAlarm > RISE_MS -> 0f
            untilAlarm > 0 -> 1f - untilAlarm.toFloat() / RISE_MS
            untilAlarm > -HOLD_MS -> 1f
            else -> 0f
        }
    }

    /**
     * Android forgets an alarm the moment it rings, so hold on to the last one until its glow ends.
     */
    fun track(remembered: Long?, next: Long?, nowMs: Long): Long? {
        val stillGlowing = remembered != null && remembered <= nowMs && nowMs - remembered < HOLD_MS
        return if (stillGlowing) remembered else next
    }
}
