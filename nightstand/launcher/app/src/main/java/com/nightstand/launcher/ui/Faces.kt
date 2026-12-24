package com.nightstand.launcher.ui

import android.util.Size as PixelSize
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.nightstand.launcher.PowerStatus
import com.nightstand.launcher.R
import com.nightstand.launcher.core.Condition
import com.nightstand.launcher.core.Forecast
import com.nightstand.launcher.core.PixelDrift
import com.nightstand.launcher.core.Sky
import com.nightstand.launcher.core.SkyPosition
import com.nightstand.launcher.data.PhotoRepo
import kotlinx.coroutines.delay

fun Condition.icon(isDay: Boolean): Int = when (this) {
    Condition.CLEAR -> if (isDay) R.drawable.ic_clear_day else R.drawable.ic_bedtime
    Condition.PARTLY -> if (isDay) R.drawable.ic_partly_cloudy_day else R.drawable.ic_cloud
    Condition.CLOUDY -> R.drawable.ic_cloud
    Condition.FOG -> R.drawable.ic_foggy
    Condition.RAIN -> R.drawable.ic_rainy
    Condition.SNOW -> R.drawable.ic_weather_snowy
    Condition.STORM -> R.drawable.ic_thunderstorm
}

/** Black, through ember and amber, to a warm white. */
private val DawnSky = listOf(
    0f to Color.Black, 0.25f to Color(0xFF3A0E05), 0.5f to Color(0xFFB5441A),
    0.75f to Color(0xFFFFB36B), 1f to Color(0xFFFFF1DC),
)

fun dawnColor(progress: Float): Color {
    val p = progress.coerceIn(0f, 1f)
    val (from, to) = DawnSky.zipWithNext().first { (_, b) -> p <= b.first }
    return lerp(from.second, to.second, (p - from.first) / (to.first - from.first))
}

/** What every clock face is drawn with: white by day, ember at night, dark ink on the sunrise. */
private class FaceInk(moment: Moment, dawn: Float) {
    val asleep = moment.night && dawn == 0f
    val ink = when {
        asleep -> Look.Ember
        dawn > 0f -> lerp(Look.Ember, Color(0xFF2A1408), dawn)
        else -> Look.Ink
    }
    // The light sky needs firmer small print than the black one.
    val note = ink.copy(alpha = if (dawn > 0f) 0.85f else 0.62f)
}

@Composable
private fun glow(moment: Moment) = animateFloatAsState(moment.dawn, tween(8_000), label = "dawn")

/** Numerals as large as the screen allows, to read from across the room. */
@Composable
fun DigitsFace(moment: Moment, forecast: Forecast?, power: PowerStatus, modifier: Modifier = Modifier) {
    val dawn by glow(moment)
    val look = FaceInk(moment, dawn)
    val isDay = forecast?.let { Sky.position(moment.nowMs, it.sunrises, it.sunsets) }?.isDay != false
    BoxWithConstraints(modifier.fillMaxSize().background(dawnColor(dawn)), Alignment.Center) {
        // Sized for the widest time, so that the numerals don't change size on the hour.
        val size = with(LocalDensity.current) { min(maxWidth * 0.335f, maxHeight * 0.62f).toSp() }
        val (driftX, driftY) = PixelDrift.offsetDp(moment.epochMinute)
        val style = Look.clock(size, look.ink, if (look.asleep) 300 else 500)
        Column(Modifier.offset(driftX.dp, driftY.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(
                moment.time,
                style = if (look.asleep || dawn > 0f) style
                else style.copy(brush = Brush.verticalGradient(if (isDay) listOf(Look.Ink, Look.Sun) else listOf(Look.Ink, Look.Moon))),
            )
            Spacer(Modifier.height(24.dp))
            Notes(moment, forecast, power, look, isDay, withDate = true)
        }
    }
}

/**
 * The clock with the sky in it. One thin arch carries the sun from its left foot at sunrise to its right
 * foot at sunset, and then the moon.
 */
@Composable
fun ArchFace(moment: Moment, forecast: Forecast?, power: PowerStatus, modifier: Modifier = Modifier) {
    val dawn by glow(moment)
    val look = FaceInk(moment, dawn)
    val sky = if (dawn > 0f) SkyPosition(true, dawn * 0.5f)
    else forecast?.let { Sky.position(moment.nowMs, it.sunrises, it.sunsets) }

    BoxWithConstraints(modifier.fillMaxSize().background(dawnColor(dawn)), Alignment.Center) {
        val archWidth = min(maxWidth * 0.76f, maxHeight * 1.24f)
        val archHeight = archWidth * 0.56f
        val clockSize = with(LocalDensity.current) { (archWidth * if (look.asleep) 0.20f else 0.25f).toSp() }
        val (driftX, driftY) = PixelDrift.offsetDp(moment.epochMinute)

        Column(
            Modifier.offset(driftX.dp, driftY.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(archWidth, archHeight), Alignment.BottomCenter) {
                Arch(look.ink, sky, look.asleep, dawn > 0f, Modifier.fillMaxSize())
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!look.asleep) {
                        BasicText(moment.date, style = Look.text(22, color = look.note))
                        Spacer(Modifier.height(archHeight * 0.03f))
                    }
                    BasicText(moment.time, style = Look.clock(clockSize, look.ink))
                    Spacer(Modifier.height(archHeight * 0.04f))
                }
            }
            Spacer(Modifier.height(archHeight * 0.07f))
            Notes(moment, forecast, power, look, sky?.isDay != false)
        }
    }
}

@Composable
private fun Notes(moment: Moment, forecast: Forecast?, power: PowerStatus, look: FaceInk, isDay: Boolean, withDate: Boolean = false) {
    Row(
        Modifier.height(28.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (power.plugFault) {
            Note(R.drawable.ic_battery_alert, "Smart plug isn't answering. Battery ${power.level}%", look.note)
        } else {
            if (withDate && !look.asleep) BasicText(moment.date, style = Look.text(19, color = look.note))
            if (forecast != null && !look.asleep) {
                Note(forecast.condition.icon(isDay), "${forecast.temp}°  ${forecast.condition.label}", look.note)
            }
            moment.alarm?.let { Note(R.drawable.ic_alarm, it, look.note) }
        }
    }
}

@Composable
private fun Note(icon: Int, text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Image(painterResource(icon), null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(color))
        BasicText(text, style = Look.text(19, color = color))
    }
}

@Composable
private fun Arch(ink: Color, sky: SkyPosition?, asleep: Boolean, dawning: Boolean, modifier: Modifier) {
    val light = when {
        asleep -> Look.Ember
        dawning -> Look.Daybreak
        sky?.isDay == false -> Look.Moon
        else -> Look.Sun
    }
    Canvas(modifier) {
        val line = 1.5.dp.toPx()
        val radius = 7.dp.toPx()
        val inset = radius * 5
        val width = size.width - inset * 2
        val height = size.height - inset
        val box = Offset(inset, inset)
        val oval = Size(width, height * 2)
        val stroke = Stroke(line, cap = StrokeCap.Round)
        drawArc(ink.copy(alpha = 0.16f), 180f, 180f, false, box, oval, style = stroke)
        if (sky == null) return@Canvas

        drawArc(
            Brush.horizontalGradient(
                listOf(light.copy(alpha = 0f), light.copy(alpha = if (asleep) 0.5f else 0.9f)),
                startX = inset, endX = (inset + width * sky.onArch().x).coerceAtLeast(inset + 1f),
            ),
            180f, 180f * sky.fraction, false, box, oval, style = stroke,
        )
        val at = sky.onArch().let { Offset(inset + width * it.x, inset + height * (1 - it.y)) }
        if (!asleep) {
            drawCircle(Brush.radialGradient(listOf(light.copy(alpha = 0.45f), Color.Transparent), at, radius * 5), radius * 5, at)
        }
        drawCircle(light, if (asleep) radius * 0.6f else radius, at)
    }
}

/** The person's own photos, with the time kept small in a corner. */
@Composable
fun PhotoFace(moment: Moment, forecast: Forecast?, photos: PhotoRepo, folder: android.net.Uri, modifier: Modifier = Modifier) {
    var photo by remember(folder) { mutableStateOf<ImageBitmap?>(null) }
    BoxWithConstraints(modifier.fillMaxSize().background(Color.Black)) {
        val screen = with(LocalDensity.current) { PixelSize(maxWidth.roundToPx(), maxHeight.roundToPx()) }
        LaunchedEffect(folder, screen) {
            while (true) {
                for (next in photos.list(folder).shuffled()) {
                    photos.load(next, screen)?.let {
                        photo = it
                        delay(PHOTO_MS)
                    }
                }
                // Reached with an empty folder too, so never spin.
                delay(10_000)
            }
        }
        Crossfade(photo, animationSpec = tween(1_800), label = "photo") { shown ->
            if (shown != null) {
                Image(shown, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.62f)),
            ),
        )
        val (driftX, driftY) = PixelDrift.offsetDp(moment.epochMinute)
        Column(Modifier.align(Alignment.BottomStart).offset(driftX.dp, driftY.dp).padding(start = 56.dp, bottom = 44.dp)) {
            BasicText(moment.time, style = Look.clock(with(LocalDensity.current) { 112.dp.toSp() }))
            BasicText(
                listOfNotNull(moment.date, forecast?.let { "${it.temp}°" }).joinToString("   "),
                style = Look.text(21, color = Look.Ink.copy(alpha = 0.8f)),
            )
        }
    }
}

private const val PHOTO_MS = 5 * 60_000L
