package com.nightstand.launcher

import com.nightstand.launcher.core.City
import com.nightstand.launcher.core.Condition
import com.nightstand.launcher.core.ChargeLimits
import com.nightstand.launcher.core.DarkRoom
import com.nightstand.launcher.core.Dawn
import com.nightstand.launcher.core.Forecast
import com.nightstand.launcher.core.NightHours
import com.nightstand.launcher.core.PixelDrift
import com.nightstand.launcher.core.PlugAddress
import com.nightstand.launcher.core.Sky
import com.nightstand.launcher.ui.moved
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val MIN = 60_000L
private const val HOUR = 60 * MIN

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class ClockTest {
    @Test fun `night hours run past midnight`() {
        val night = NightHours(22 * 60, 7 * 60)
        assertTrue(night.contains(23 * 60))
        assertTrue(night.contains(0))
        assertTrue(night.contains(6 * 60 + 59))
        assertFalse(night.contains(7 * 60))
        assertFalse(night.contains(12 * 60))
        assertFalse(NightHours(60, 60).contains(60))
    }

    @Test fun `the room is only dark after a full minute without light`() {
        val room = DarkRoom()
        assertFalse(room.onLux(0f, 0))
        assertFalse(room.onLux(0f, 30_000))
        assertFalse(room.onLux(50f, 31_000))
        assertFalse(room.onLux(0f, 32_000))
        assertFalse(room.onLux(0f, 91_000))
        assertTrue(room.onLux(0f, 92_000))
        assertTrue("the screen's own glow", room.onLux(6f, 200_000))
        room.onLux(80f, 201_000)
        assertFalse(room.onLux(80f, 205_000))
    }

    @Test fun `dawn climbs for twenty minutes, holds, then ends`() {
        val alarm = 100 * HOUR
        assertEquals(0f, Dawn.progress(alarm - 21 * MIN, alarm), 0f)
        assertEquals(0.5f, Dawn.progress(alarm - 10 * MIN, alarm), 0.01f)
        assertEquals(1f, Dawn.progress(alarm + 5 * MIN, alarm), 0f)
        assertEquals(0f, Dawn.progress(alarm + 11 * MIN, alarm), 0f)
        assertEquals(0f, Dawn.progress(alarm, null), 0f)
    }

    @Test fun `the glow survives Android forgetting the alarm that just rang`() {
        val alarm = 100 * HOUR
        val tomorrow = alarm + 24 * HOUR
        assertEquals(alarm, Dawn.track(alarm, tomorrow, alarm + MIN))
        assertEquals(tomorrow, Dawn.track(alarm, tomorrow, alarm + 11 * MIN))
        assertNull("cancelled beforehand", Dawn.track(alarm, null, alarm - 5 * MIN))
    }

    @Test fun `the sun crosses the arch by day and the moon by night`() {
        val rises = listOf(7 * HOUR, 31 * HOUR)
        val sets = listOf(17 * HOUR, 41 * HOUR)
        val noon = Sky.position(12 * HOUR, rises, sets)!!
        assertTrue(noon.isDay)
        assertEquals(0.5f, noon.onArch().x, 0.001f)
        assertEquals(1f, noon.onArch().y, 0.001f)
        val sunrise = Sky.position(7 * HOUR, rises, sets)!!.onArch()
        assertEquals(0f, sunrise.x, 0.001f)
        assertEquals(0f, sunrise.y, 0.001f)
        val midnight = Sky.position(24 * HOUR, rises, sets)!!
        assertFalse(midnight.isDay)
        assertEquals(0.5f, midnight.fraction, 0.001f)
        val early = Sky.position(0, rises, sets)!!
        assertEquals(0.5f, early.fraction, 0.001f)
        assertNull(Sky.position(0, emptyList(), emptyList()))
    }

    @Test fun `no edge rests on the same pixels through the night`() {
        val night = (0L until 9 * 60).map { PixelDrift.offsetDp(29_000_000 + it) }
        assertTrue(night.all { abs(it.first) <= PixelDrift.MAX_X_DP && abs(it.second) <= PixelDrift.MAX_Y_DP })
        assertTrue("steps are too small to notice", night.zipWithNext().all { (a, b) -> abs(a.first - b.first) < 2 && abs(a.second - b.second) < 2 })
        val busiest = night.groupingBy { it.first.toInt() to it.second.toInt() }.eachCount().values.max()
        assertTrue("longest on one spot: $busiest min", busiest < 540 / 20)
    }

    @Test fun `plain http stays inside the home`() {
        for (ok in listOf(
            "http://192.168.1.50/relay/0?turn=on", "http://10.0.0.4/cm?cmnd=Power%20On", "http://shelly.local/x",
            "http://homeassistant:8123/api/webhook/abc", "https://example.com/hook",
        )) assertNull(ok, PlugAddress.problem(ok))
        for (bad in listOf(
            "http://example.com/on", "http://172.32.0.1/", "http://192.168.1.50.example.com/", "192.168.1.50", "", "ftp://10.0.0.1/", "http://10.0.0.999/",
        )) assertNotNull(bad, PlugAddress.problem(bad))
        assertTrue(PlugAddress.needsPost("http://homeassistant.local:8123/api/webhook/plug_on"))
    }

    @Test fun `limits never cross`() {
        val limits = ChargeLimits(50, 55)
        assertEquals(limits, limits.moved(low = 5))
        assertEquals(ChargeLimits(50, 60), limits.moved(high = 5))
        assertEquals(ChargeLimits(20, 100), ChargeLimits(20, 100).moved(high = 5))
    }

    @Test fun `reads a forecast with gaps`() {
        val f = Forecast.parse(FORECAST, 5)
        assertEquals(68, f.temp)
        assertEquals(Condition.PARTLY, f.condition)
        assertEquals(74, f.high)
        assertEquals(2, f.hours.size)
        assertEquals(1_800_000_000_000, f.hours[0].timeMs)
        assertEquals(1_800_010_000_000, f.sunrises[0])
    }

    @Test fun `reads cities, or none`() {
        val found = City.parseList("""{"results":[{"name":"Springfield","latitude":1.5,"longitude":-2.0,"admin1":"Illinois","country_code":"US"}]}""")
        assertEquals(City("Springfield", "Illinois, US", 1.5, -2.0), found.single())
        assertTrue(City.parseList("""{"generationtime_ms":0.5}""").isEmpty())
    }
}

private const val FORECAST = """{
 "current":{"time":1800000000,"temperature_2m":67.6,"weather_code":2},
 "hourly":{"time":[1800000000,1800003600,1800007200],"temperature_2m":[67.6,null,70.1],"weather_code":[2,3,61]},
 "daily":{"temperature_2m_max":[74.2,70.0],"temperature_2m_min":[55.1,50.0],"sunrise":[1800010000,1800096400],"sunset":[1800050000,1800136400]}
}"""
