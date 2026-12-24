package com.nightstand.launcher

import com.nightstand.launcher.core.ChargeGuard
import com.nightstand.launcher.core.ChargeLimits
import com.nightstand.launcher.core.GuardLoop
import com.nightstand.launcher.core.Place
import com.nightstand.launcher.core.PlugCommand
import com.nightstand.launcher.core.PlugCommand.OFF
import com.nightstand.launcher.core.PlugCommand.ON
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ROOM = 25f

/** A stand, a plug and a tablet that behave like the real ones. */
private class Bench(low: Int = 50, high: Int = 80) {
    var level = 60.0
    var plugOn = true
    var onStand = true
    var plugAnswers = true
    var tempC = ROOM
    var now = 0L
    val sent = mutableListOf<PlugCommand>()
    val loop = GuardLoop(ChargeLimits(low, high)) {
        sent += it
        if (plugAnswers) plugOn = it == ON
        plugAnswers
    }
    val plugged get() = plugOn && onStand

    suspend fun minutes(count: Int, each: () -> Unit = {}) = repeat(count) {
        level = (level + if (plugged) 0.5 else -0.15).coerceIn(0.0, 100.0)
        now += 60_000
        loop.step(level.toInt(), plugged, tempC, now)
        each()
    }

    fun lift() {
        // Resting at 20 degrees, then held flat.
        loop.onGravity(0f, 9.2f, 3.3f, now)
        loop.onGravity(0f, 0f, 9.8f, now + 100)
        loop.onGravity(0f, 0f, 9.8f, now + 900)
        onStand = false
    }
}

class GuardTest {
    @Test fun `holds the battery between the limits for three days`() = runTest {
        val bench = Bench()
        var lowest = 100.0
        var highest = 0.0
        bench.minutes(3 * 24 * 60) {
            lowest = minOf(lowest, bench.level)
            highest = maxOf(highest, bench.level)
            assertEquals(Place.DOCKED, bench.loop.place)
        }
        assertTrue("lowest $lowest", lowest >= 49)
        assertTrue("highest $highest", highest <= 81)
        assertFalse(bench.loop.fault)
        // One switch per half cycle, with no chatter.
        assertEquals(bench.sent, bench.sent.zipWithNext().filter { (a, b) -> a != b }.map { it.first } + bench.sent.last())
        assertTrue("${bench.sent.size} switches", bench.sent.size < 40)
    }

    @Test fun `picking it up while resting makes the stand live again`() = runTest {
        val bench = Bench()
        bench.level = 85.0
        bench.minutes(5)
        assertFalse(bench.plugOn)
        assertTrue(bench.loop.holding)
        assertEquals(Place.DOCKED, bench.loop.place)

        bench.lift()
        assertEquals(Place.IN_HAND, bench.loop.place)
        bench.minutes(1)
        assertTrue(bench.plugOn)

        val before = bench.sent.size
        bench.minutes(60)
        assertEquals("one command is enough", before, bench.sent.size)

        bench.onStand = true
        bench.minutes(1)
        assertEquals(Place.DOCKED, bench.loop.place)
    }

    @Test fun `a tap on the screen is not a pick up`() = runTest {
        val bench = Bench()
        bench.level = 85.0
        bench.minutes(3)
        bench.loop.onGravity(0f, 9.2f, 3.3f, 0)
        bench.loop.onGravity(0f, 9.4f, 2.4f, 1_000)
        bench.loop.onGravity(0f, 9.4f, 2.4f, 5_000)
        assertEquals(Place.DOCKED, bench.loop.place)
        // One hard knock, over at once.
        bench.loop.onGravity(0f, 2f, 9.5f, 6_000)
        bench.loop.onGravity(0f, 9.2f, 3.3f, 6_100)
        bench.loop.onGravity(0f, 2f, 9.5f, 9_000)
        assertEquals(Place.DOCKED, bench.loop.place)
    }

    @Test fun `says so when the plug stops answering, and recovers`() = runTest {
        val bench = Bench()
        bench.level = 55.0
        bench.plugOn = true
        bench.minutes(60)
        assertFalse(bench.plugOn)
        bench.plugAnswers = false
        bench.minutes(4 * 60)
        assertTrue(bench.loop.fault)
        assertEquals("still on the stand", Place.DOCKED, bench.loop.place)

        bench.plugAnswers = true
        bench.minutes(3)
        assertFalse(bench.loop.fault)
        assertTrue(bench.plugged)
    }

    @Test fun `leaves the plug on when the guard is turned off`() = runTest {
        val bench = Bench()
        bench.level = 85.0
        bench.minutes(3)
        assertFalse(bench.plugOn)
        bench.loop.release()
        assertTrue(bench.plugOn)
        assertFalse(bench.loop.holding)
    }

    @Test fun `stops charging when hot, unless nearly empty`() {
        val guard = ChargeGuard(ChargeLimits(50, 80))
        assertEquals(OFF, guard.decide(60, true, 43f, Place.DOCKED))
        assertNull("still cooling", guard.decide(45, false, 40f, Place.DOCKED))
        assertEquals(ON, guard.decide(45, false, 36f, Place.DOCKED))
        guard.decide(60, true, 43f, Place.DOCKED)
        assertEquals(ON, guard.decide(12, false, 43f, Place.DOCKED))
        assertNull(guard.decide(12, true, 43f, Place.DOCKED))
    }
}
