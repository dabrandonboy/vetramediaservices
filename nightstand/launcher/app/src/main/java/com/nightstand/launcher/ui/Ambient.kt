package com.nightstand.launcher.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nightstand.launcher.DockService
import com.nightstand.launcher.NightstandApp

/** Lets Android choose the brightness from the room's light. */
const val AUTO_BRIGHTNESS = -1f
const val NIGHT_BRIGHTNESS = 0.01f

fun ambientBrightness(moment: Moment): Float = when {
    moment.dawn > 0f -> NIGHT_BRIGHTNESS + (1f - NIGHT_BRIGHTNESS) * moment.dawn
    moment.night -> NIGHT_BRIGHTNESS
    else -> AUTO_BRIGHTNESS
}

/** The resting picture, shared by the launcher and the screensaver. */
@Composable
fun Ambient(app: NightstandApp, onBrightness: (Float) -> Unit, modifier: Modifier = Modifier) {
    val settings by app.prefs.settings.collectAsStateWithLifecycle()
    val forecast by app.weather.forecast.collectAsStateWithLifecycle()
    val power by DockService.status.collectAsStateWithLifecycle()
    val dark by rememberDarkRoom(app)
    val moment = rememberMoment(app, dark, settings)
    val brightness = ambientBrightness(moment)
    LaunchedEffect(brightness) { onBrightness(brightness) }

    val folder = settings.photoFolder
    if (folder != null && !moment.night && moment.dawn == 0f && !power.plugFault) {
        PhotoFace(moment, forecast, app.photos, folder, modifier)
    } else {
        ArchFace(moment, forecast, power, modifier)
    }
}
