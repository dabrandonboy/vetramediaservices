package com.nightstand.launcher

import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.os.Looper
import com.nightstand.launcher.core.ChargeLimits
import com.nightstand.launcher.core.City
import com.nightstand.launcher.core.NightHours
import com.nightstand.launcher.core.Place
import com.nightstand.launcher.core.ScreenRest
import com.nightstand.launcher.data.Face
import com.nightstand.launcher.data.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Runs the real services and the real screen, as Android would start them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class WiringTest {
    private val app get() = RuntimeEnvironment.getApplication()

    private fun battery(plugged: Boolean, level: Int = 70) {
        app.sendStickyBroadcast(
            Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_LEVEL, level).putExtra(BatteryManager.EXTRA_SCALE, 100)
                .putExtra(BatteryManager.EXTRA_PLUGGED, if (plugged) 1 else 0).putExtra(BatteryManager.EXTRA_TEMPERATURE, 281),
        )
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun `docks and undocks with the power`() {
        battery(plugged = true)
        val service = Robolectric.buildService(DockService::class.java).create()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(Place.DOCKED, DockService.status.value.place)
        assertEquals(28.1f, DockService.status.value.tempC, 0.01f)
        battery(plugged = false, level = 69)
        assertEquals(Place.IN_HAND, DockService.status.value.place)
        assertEquals(69, DockService.status.value.level)
        service.destroy()
    }

    @Test fun `the launcher opens`() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(activity.get().window.decorView.isAttachedToWindow)
        activity.newIntent(MainActivity.ambient(app))
        shadowOf(Looper.getMainLooper()).idle()
        activity.pause().stop().destroy()
    }

    @Test fun `the screensaver draws`() {
        val dream = Robolectric.buildService(AmbientDream::class.java).create().get()
        assertNotNull(dream)
    }

    @Test fun `settings survive a restart`() {
        Prefs(app).update {
            it.copy(
                city = City("Springfield", "Illinois, US", 39.8, -89.6), fahrenheit = false, night = NightHours(1290, 390),
                photoFolder = Uri.parse("content://x/tree/1"), favorites = listOf("a/.A", "b/.B"), guardOn = true,
                plugOnUrl = "http://192.168.1.5/on", plugOffUrl = "http://192.168.1.5/off", limits = ChargeLimits(45, 75),
                face = Face.DIGITS, clockMinutes = ScreenRest.NEVER,
            )
        }
        val back = Prefs(app).settings.value
        assertEquals("Springfield", back.city?.name)
        assertEquals(ChargeLimits(45, 75), back.limits)
        assertEquals(listOf("a/.A", "b/.B"), back.favorites)
        assertEquals(NightHours(1290, 390), back.night)
        assertTrue(back.guardReady)
        assertEquals(Face.DIGITS, back.face)
        assertEquals(ScreenRest.NEVER, back.clockMinutes)
    }
}
