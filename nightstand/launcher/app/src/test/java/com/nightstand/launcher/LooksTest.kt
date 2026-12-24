package com.nightstand.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import com.nightstand.launcher.core.City
import com.nightstand.launcher.core.Condition
import com.nightstand.launcher.core.Forecast
import com.nightstand.launcher.core.Hour
import com.nightstand.launcher.core.Place
import com.nightstand.launcher.data.AppEntry
import com.nightstand.launcher.data.Settings
import com.nightstand.launcher.ui.AllApps
import com.nightstand.launcher.ui.AppActions
import com.nightstand.launcher.ui.ArchFace
import com.nightstand.launcher.ui.Backdrop
import com.nightstand.launcher.ui.DigitsFace
import com.nightstand.launcher.ui.Home
import com.nightstand.launcher.ui.HomeActions
import com.nightstand.launcher.ui.Moment
import com.nightstand.launcher.ui.SettingsActions
import com.nightstand.launcher.ui.SettingsPage
import com.nightstand.launcher.ui.toggledShelf
import java.io.File
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val HOUR = 3_600_000L
private const val DAY0 = 1_798_070_400_000L // a midnight, UTC

/** Draws each screen at the Tab S6's own size, into build/looks. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], qualifiers = "w1205dp-h753dp-land-340dpi", application = android.app.Application::class)
class LooksTest {
    @get:Rule val compose = createComposeRule()

    @Before fun utc() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

    private val forecast = Forecast(
        68, Condition.PARTLY, 74, 55,
        (0..30).map { Hour(DAY0 + it * HOUR, 60 + it % 12, Condition.entries[it % 3]) },
        listOf(DAY0 + 7 * HOUR, DAY0 + 31 * HOUR), listOf(DAY0 + 17 * HOUR, DAY0 + 41 * HOUR), DAY0,
    )
    private val docked = PowerStatus(Place.DOCKED, 72, plugged = false, guardHolding = true)
    private val playing = NowPlaying("Song title", "Artist name", art(), true)

    private fun moment(hour: Double, time: String, alarm: String? = "6:30 AM", night: Boolean = false, dawn: Float = 0f) =
        Moment(DAY0 + (hour * HOUR).toLong(), time, "Thursday, December 24", alarm, dawn, night, alarm?.let { DAY0 + (30.5 * HOUR).toLong() })

    private val apps = listOf("Browser", "Calendar", "Camera", "Clock", "Files", "Mail", "Maps", "Music", "Notes", "Photos", "Radio", "Video")
        .mapIndexed { i, name -> AppEntry("pkg.$i/.Main", "pkg.$i", name, icon(i)) }

    private fun look(name: String, content: @Composable () -> Unit) {
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            Box(Modifier.fillMaxSize().background(Color.Black)) { content() }
        }
        compose.waitForIdle()
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { view.draw(Canvas(picture)) }
        val file = File("build/looks/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue("nothing was drawn", picture.getPixels().distinct().size > 20)
    }

    private fun Bitmap.getPixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    @Test fun day() = look("1-day") { ArchFace(moment(10.15, "10:09"), forecast, docked) }
    @Test fun evening() = look("2-evening") { ArchFace(moment(20.5, "8:30"), forecast, docked) }
    @Test fun night() = look("3-night") { ArchFace(moment(26.7, "2:42", night = true), forecast, docked) }
    @Test fun dawn() = look("4-sunrise") { ArchFace(moment(6.35, "6:21", night = true, dawn = 0.62f), forecast, docked) }
    @Test fun fault() = look("8-plug-fault") { ArchFace(moment(10.15, "10:09"), forecast, docked.copy(plugFault = true, level = 31)) }
    @Test fun digits() = look("11-digits") { DigitsFace(moment(12.8, "12:48"), forecast, docked) }
    @Test fun digitsAtNight() = look("12-digits-night") { DigitsFace(moment(26.7, "2:42", night = true), forecast, docked) }
    @Test fun eveningHome() = look("13-home-evening") { Home(moment(20.5, "8:30"), forecast, docked, playing.copy(art = null), apps.take(6), HomeActions()) }
    @Test fun nightHome() = look("14-home-night") { Home(moment(26.7, "2:42", night = true), forecast, docked, null, apps.take(6), HomeActions()) }

    @Test fun weatherOpensTheNextHours() {
        look("15-home-morning") { Home(moment(8.2, "8:12"), forecast, docked.copy(plugFault = true), playing, apps.take(6), HomeActions()) }
        compose.onNodeWithText("68°").performClick()
        compose.onNodeWithText("9am").assertExists()
        compose.onNodeWithText("1pm").performClick()
        compose.onNodeWithText("Partly cloudy").assertExists()
    }

    @Test fun home() = look("5-home") { Home(moment(10.15, "10:09"), forecast, docked, playing, apps.take(6), HomeActions()) }
    @Test fun bareHome() = look("9-home-first-run") { Home(moment(10.15, "10:09", null), null, PowerStatus(level = 64), null, emptyList(), HomeActions()) }

    @Test @Config(qualifiers = "w753dp-h1205dp-port-340dpi") fun inHand() =
        look("10-in-hand") { Home(moment(10.15, "10:09"), forecast, PowerStatus(level = 64), playing, apps.take(5), HomeActions()) }

    @Test fun drawer() {
        var kept: List<String>? = null
        look("6-apps") { AllApps(apps, apps.take(5), AppActions(toggleShelf = { kept = toggledShelf(it, apps.take(5)) }), backdrop = Backdrop.DAY) }
        compose.onNodeWithText("Music").performTouchInput { longClick() }
        compose.onNodeWithText("Keep in dock").performClick()
        assertEquals(apps.take(5).map { it.id } + "pkg.7/.Main", kept)
    }

    @Test fun settings() {
        var closed = false
        look("7-settings") {
            SettingsPage(
                Settings(city = City("Springfield", "Illinois, US", 0.0, 0.0), guardOn = true), docked,
                SettingsActions(mediaAccess = {}, close = { closed = true }), backdrop = Backdrop.DAY,
            )
        }
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(true, closed)
    }

    private fun art(): Bitmap = gradient(400, 0xFFE8A27C.toInt(), 0xFF5B3A6E.toInt(), 0f)
    private fun icon(i: Int) = gradient(144, android.graphics.Color.HSVToColor(floatArrayOf(i * 47f % 360, 0.45f, 0.95f)), android.graphics.Color.HSVToColor(floatArrayOf((i * 47f + 30) % 360, 0.6f, 0.7f)), 40f).asImageBitmap()

    private fun gradient(size: Int, from: Int, to: Int, corner: Float): Bitmap =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), from, to, Shader.TileMode.CLAMP) }
            Canvas(it).drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), corner, corner, paint)
        }
}
