package com.nightstand.launcher.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nightstand.launcher.DockService
import com.nightstand.launcher.NightstandApp
import com.nightstand.launcher.core.ScreenRest
import com.nightstand.launcher.data.Face

/** Lets Android choose the brightness from the room's light. */
const val AUTO_BRIGHTNESS = -1f
const val NIGHT_BRIGHTNESS = 0.01f

fun ambientBrightness(moment: Moment, lit: Boolean): Float = when {
    moment.dawn > 0f -> NIGHT_BRIGHTNESS + (1f - NIGHT_BRIGHTNESS) * moment.dawn
    moment.night || !lit -> NIGHT_BRIGHTNESS
    else -> AUTO_BRIGHTNESS
}

/**
 * The view from across the room, shared by the launcher and the screensaver. It goes black when
 * nobody has touched it for a while, and comes back at a tap, when the lights go on or for sunrise.
 *
 * @param startDark for when the person has just asked for the screen to go off
 * @param onOpen a tap that asks for the close-up view
 */
@Composable
fun Ambient(app: NightstandApp, onBrightness: (Float) -> Unit, startDark: Boolean = false, onOpen: () -> Unit) {
    val settings by app.prefs.settings.collectAsStateWithLifecycle()
    val forecast by app.weather.forecast.collectAsStateWithLifecycle()
    val power by DockService.status.collectAsStateWithLifecycle()
    val dark by rememberDarkRoom(app)
    val moment = rememberMoment(app, dark, settings)
    val dawning = moment.dawn > 0f

    var wokeAt by remember { mutableStateOf(if (startDark) null else System.currentTimeMillis()) }
    fun wake() { wokeAt = System.currentTimeMillis() }
    OnChange(dark) { if (!dark) wake() }
    // Also when the sunrise ends, so that the screen doesn't go black the moment it does.
    OnChange(dawning) { wake() }

    val lit = ScreenRest.lit(moment.nowMs, wokeAt, settings.clockMinutes, dawning, urgent = power.plugFault && !moment.night)
    val brightness = ambientBrightness(moment, lit)
    LaunchedEffect(brightness) { onBrightness(brightness) }

    val folder = settings.photoFolder
    val faces = remember(folder) { Face.entries.filter { it != Face.PHOTOS || folder != null } }
    val pager = rememberPagerState(faces.indexOf(settings.face).coerceAtLeast(0)) { faces.size }
    OnChange(pager.settledPage) {
        faces.getOrNull(pager.settledPage)?.let { face -> app.prefs.update { it.copy(face = face) } }
        wake()
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).clickable(null, null, onClickLabel = if (lit) "Open home" else "Wake the screen") {
            // Out of the dark at night, only the dim clock: the home view would dazzle.
            if (!lit && moment.night) wake() else onOpen()
        },
    ) {
        Crossfade(lit, animationSpec = tween(if (lit) 350 else 1_600), label = "rest") { shown ->
            if (!shown) {
                Box(Modifier.fillMaxSize())
            } else {
                HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                    val face = faces[page]
                    when {
                        face == Face.DIGITS -> DigitsFace(moment, forecast, power)
                        face == Face.PHOTOS && folder != null && !moment.night && !dawning && !power.plugFault ->
                            PhotoFace(moment, forecast, app.photos, folder)
                        else -> ArchFace(moment, forecast, power)
                    }
                }
            }
        }
        AnimatedVisibility(pager.isScrollInProgress, Modifier.align(Alignment.BottomCenter), fadeIn(), fadeOut(tween(900))) {
            Row(Modifier.padding(bottom = 28.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                for (page in faces.indices) {
                    val color = if (moment.night) Look.Ember else Look.Ink
                    Box(Modifier.size(8.dp).background(color.copy(alpha = if (page == pager.currentPage) 1f else 0.35f), CircleShape))
                }
            }
        }
    }
}

/** Runs [then] when [value] changes, but not for the value it starts with. */
@Composable
private fun <T> OnChange(value: T, then: () -> Unit) {
    var last by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (last != value) {
            last = value
            then()
        }
    }
}
