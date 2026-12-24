package com.nightstand.launcher

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.performTouchInput
import com.nightstand.launcher.core.NightHours
import com.nightstand.launcher.core.ScreenRest
import com.nightstand.launcher.core.untilLabel
import com.nightstand.launcher.data.Face
import com.nightstand.launcher.ui.Ambient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val MIN = 60_000L

class ScreenRestTest {
    private fun lit(now: Long, wokeAt: Long?, minutes: Int = 10, dawning: Boolean = false, urgent: Boolean = false) =
        ScreenRest.lit(now, wokeAt, minutes, dawning, urgent)

    @Test fun `goes dark once nobody has touched it for the set time`() {
        assertTrue(lit(now = 9 * MIN, wokeAt = 0))
        assertFalse(lit(now = 10 * MIN, wokeAt = 0))
    }

    @Test fun `a touch between two ticks of the clock counts`() = assertTrue(lit(now = 0, wokeAt = 8_000))

    @Test fun `never means never, until it is sent dark by hand`() {
        assertTrue(lit(now = 9_000 * MIN, wokeAt = 0, minutes = ScreenRest.NEVER))
        assertFalse(lit(now = 0, wokeAt = null, minutes = ScreenRest.NEVER))
    }

    @Test fun `sunrise and a dead plug come through the dark`() {
        assertTrue(lit(now = 0, wokeAt = null, dawning = true))
        assertTrue(lit(now = 0, wokeAt = null, urgent = true))
    }

    @Test fun `the setting stops at both ends`() {
        assertEquals(1, ScreenRest.step(1, -1))
        assertEquals(30, ScreenRest.step(10, 1))
        assertEquals(ScreenRest.NEVER, ScreenRest.step(60, 1))
        assertEquals(ScreenRest.NEVER, ScreenRest.step(ScreenRest.NEVER, 1))
        assertEquals(60, ScreenRest.step(ScreenRest.NEVER, -1))
    }

    @Test fun `says how long until the alarm`() {
        assertEquals("in 8 hr 21 min", untilLabel(0, 501 * MIN))
        assertEquals("in 2 hr", untilLabel(0, 120 * MIN))
        assertEquals("in 1 min", untilLabel(0, 20_000))
        assertEquals("now", untilLabel(5, 0))
    }
}

/** Taps the real screen, in the dark and in the light. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], qualifiers = "w1205dp-h753dp-land-340dpi")
class TapTest {
    @get:Rule val compose = createComposeRule()

    private val app get() = RuntimeEnvironment.getApplication() as NightstandApp
    private val clock = hasText(":", substring = true)
    private var opened = 0

    private fun show(night: Boolean, startDark: Boolean) {
        app.prefs.update { it.copy(night = if (night) NightHours(0, 24 * 60) else NightHours(0, 0), nightWhenDark = false, face = Face.ARCH) }
        compose.setContent { Ambient(app, {}, startDark) { opened++ } }
        compose.waitForIdle()
    }

    private fun clocks() = compose.onAllNodes(clock).fetchSemanticsNodes().size
    private fun tap(label: String) {
        compose.onNode(SemanticsMatcher("tap to $label") { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }).performClick()
        compose.waitForIdle()
    }

    @Test fun `at night a tap in the dark shows the clock, and a second one opens home`() {
        show(night = true, startDark = true)
        assertEquals("the dark screen should be empty", 0, clocks())
        tap("Wake the screen")
        assertEquals(1, clocks())
        assertEquals(0, opened)
        tap("Open home")
        assertEquals(1, opened)
    }

    @Test fun `by day a tap in the dark goes straight home`() {
        show(night = false, startDark = true)
        assertEquals(0, clocks())
        tap("Wake the screen")
        assertEquals(1, opened)
    }

    @Test fun `a swipe changes the clock and is remembered`() {
        show(night = false, startDark = false)
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(Face.DIGITS, app.prefs.settings.value.face)
        assertEquals("a swipe isn't a tap", 0, opened)
    }
}
