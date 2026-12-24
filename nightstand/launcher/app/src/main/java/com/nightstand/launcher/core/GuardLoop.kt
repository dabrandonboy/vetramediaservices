package com.nightstand.launcher.core

/**
 * Runs the battery guard: works out where the tablet is, switches the plug when needed, and
 * notices when the plug has stopped listening.
 *
 * @param switchPlug sends the command, and returns whether the plug accepted it
 */
class GuardLoop(limits: ChargeLimits, private val switchPlug: suspend (PlugCommand) -> Boolean) {
    private val guard = ChargeGuard(limits)
    private val tracker = DockTracker()

    /** True while the power is off because the guard switched it off. */
    var holding = false
        private set

    /** True when the plug keeps ignoring a command that matters. */
    var fault = false
        private set

    private var last: PlugCommand? = null
    private var lastAtMs = 0L
    private var attempts = 0
    private var liveInHand = false

    val place get() = tracker.place

    suspend fun step(level: Int, plugged: Boolean, tempC: Float, nowMs: Long): Place {
        val place = tracker.onPower(plugged, holding)
        var want = guard.decide(level, plugged, tempC, place)
        if (place == Place.IN_HAND) {
            holding = false
            if (liveInHand) want = null
        } else {
            liveInHand = false
            if (plugged && want != PlugCommand.OFF) holding = false
        }
        if (want == null) {
            last = null
            attempts = 0
            fault = false
            return place
        }
        if (want == last && nowMs - lastAtMs < RETRY_MS) return place

        attempts = if (want == last) attempts + 1 else 1
        last = want
        lastAtMs = nowMs
        // Set before sending: the power can drop before the plug's answer arrives.
        if (want == PlugCommand.OFF) holding = true
        val accepted = switchPlug(want)
        if (place == Place.IN_HAND) liveInHand = accepted
        // In hand it may just be out of Wi-Fi range, which is no fault.
        fault = place == Place.DOCKED && attempts >= FAULT_AFTER
        return place
    }

    fun onGravity(x: Float, y: Float, z: Float, nowMs: Long): Place = tracker.onGravity(x, y, z, nowMs)

    /** Leaves the plug on, for when the guard is turned off. */
    suspend fun release() {
        if (holding) switchPlug(PlugCommand.ON)
        holding = false
        fault = false
    }

    companion object {
        const val RETRY_MS = 45_000L
        const val FAULT_AFTER = 3
    }
}
