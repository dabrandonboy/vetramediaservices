package com.nightstand.launcher.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nightstand.launcher.MediaListener
import com.nightstand.launcher.NowPlaying
import com.nightstand.launcher.PowerStatus
import com.nightstand.launcher.R
import com.nightstand.launcher.core.Forecast
import com.nightstand.launcher.core.Sky
import com.nightstand.launcher.core.untilLabel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val GAP = 18.dp

private val Calm = Color(0xFF8FE3B0)

/** Four equal widgets. Each opens something deeper when it is tapped. */
@Composable
fun Widgets(moment: Moment, forecast: Forecast?, power: PowerStatus, playing: NowPlaying?, actions: HomeActions, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(GAP)) {
        val cell = Modifier.weight(1f).fillMaxHeight()
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(GAP)) {
            WeatherWidget(moment, forecast, actions.settings, cell)
            MusicWidget(playing, actions.music, cell)
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(GAP)) {
            Widget("Open alarms", actions.alarms, cell) {
                Badge(R.drawable.ic_alarm, if (moment.alarm == null) Look.Quiet else Look.Sun)
                val until = moment.alarmMs?.let { untilLabel(moment.nowMs, it) }
                Figures(moment.alarm ?: "Alarm", if (moment.alarm == null) "None set" else until ?: "Set")
            }
            Widget("Battery settings", actions.settings, cell) {
                val tint = if (power.plugFault) Look.Warning else Calm
                Ring(power.level / 100f, tint, if (power.plugFault) R.drawable.ic_battery_alert else R.drawable.ic_bolt)
                Figures("${power.level}%", batteryLine(power))
            }
        }
    }
}

private fun batteryLine(power: PowerStatus) = when {
    power.plugFault -> "Plug isn't answering"
    power.guardHolding -> "Resting"
    power.plugged -> "Plugged in"
    else -> "On battery"
}

@Composable
private fun Widget(label: String, onClick: () -> Unit, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.press(label, onClick).glass(RoundedCornerShape(36.dp)).padding(24.dp), content = content)
}

/** The number to read at a glance, with what it means under it. */
@Composable
private fun BoxScope.Figures(value: String, caption: String, detail: String? = null) {
    Column(Modifier.align(Alignment.BottomStart)) {
        BasicText(value, style = Look.text(42, 400, spacing = (-1).sp), maxLines = 1)
        BasicText(caption, style = Look.text(18, 500, Look.Ink.copy(alpha = 0.86f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (detail != null) BasicText(detail, style = Look.text(16, color = Look.Ink.copy(alpha = 0.70f)), maxLines = 1)
    }
}

@Composable
private fun Badge(icon: Int, tint: Color) {
    Box(Modifier.size(52.dp).background(Look.Ink.copy(alpha = 0.13f), CircleShape), Alignment.Center) {
        Image(painterResource(icon), null, Modifier.size(28.dp), colorFilter = ColorFilter.tint(tint))
    }
}

@Composable
private fun Ring(share: Float, tint: Color, icon: Int) {
    Box(Modifier.size(52.dp), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val line = 5.dp.toPx()
            val box = Size(size.width - line, size.height - line)
            val at = Offset(line / 2, line / 2)
            drawArc(Look.Ink.copy(alpha = 0.16f), 0f, 360f, false, at, box, style = Stroke(line))
            drawArc(tint, -90f, 360f * share.coerceIn(0f, 1f), false, at, box, style = Stroke(line, cap = StrokeCap.Round))
        }
        Image(painterResource(icon), null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(tint))
    }
}

@Composable
private fun WeatherWidget(moment: Moment, forecast: Forecast?, onSetUp: () -> Unit, modifier: Modifier) {
    if (forecast == null) {
        Widget("Set your city", onSetUp, modifier) {
            Badge(R.drawable.ic_partly_cloudy_day, Look.Ink)
            Figures("Weather", "Tap to set your city")
        }
        return
    }
    var hourly by remember { mutableStateOf(false) }
    fun isDay(at: Long) = Sky.position(at, forecast.sunrises, forecast.sunsets)?.isDay != false
    Widget(if (hourly) "Show the weather now" else "Show the next hours", { hourly = !hourly }, modifier) {
        Crossfade(hourly, label = "weather") { hours ->
            Box(Modifier.fillMaxSize()) {
                if (hours) {
                    val clock = SimpleDateFormat("ha", Locale.getDefault())
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                        for (hour in forecast.hours.filter { it.timeMs > moment.nowMs }.take(5)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                BasicText(clock.format(Date(hour.timeMs)).lowercase(), Modifier.width(66.dp), style = Look.text(18, color = Look.Ink.copy(alpha = 0.78f)))
                                Image(painterResource(hour.condition.icon(isDay(hour.timeMs))), hour.condition.label, Modifier.size(24.dp), colorFilter = ColorFilter.tint(Look.Ink))
                                Spacer(Modifier.weight(1f))
                                BasicText("${hour.temp}°", style = Look.text(19, 500))
                            }
                        }
                    }
                } else {
                    Badge(forecast.condition.icon(isDay(moment.nowMs)), Look.Ink)
                    Figures("${forecast.temp}°", forecast.condition.label, "High ${forecast.high}°, low ${forecast.low}°")
                }
            }
        }
    }
}

/** The cover fills the widget. Its lower half is darkened, so that the words stay readable on any picture. */
@Composable
private fun MusicWidget(playing: NowPlaying?, onOpen: () -> Unit, modifier: Modifier) {
    if (playing == null) {
        Widget("Open music", onOpen, modifier) {
            Badge(R.drawable.ic_music_note, Look.Ink)
            Figures("Music", "Nothing playing")
        }
        return
    }
    Box(modifier.press("Open the player", onOpen).glass(RoundedCornerShape(36.dp))) {
        playing.art?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.15f to Color.Transparent, 0.62f to Color.Black.copy(alpha = 0.52f), 1f to Color.Black.copy(alpha = 0.70f))))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 24.dp, end = 24.dp, bottom = 10.dp)) {
            BasicText(playing.title, style = Look.text(20, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(playing.artist, style = Look.text(17, color = Look.Ink.copy(alpha = 0.80f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Glyph(R.drawable.ic_skip_previous, "Previous", MediaListener::previous, Modifier.atLeftEdge(30.dp), glyph = 30.dp)
                Glyph(
                    if (playing.playing) R.drawable.ic_pause else R.drawable.ic_play_arrow,
                    if (playing.playing) "Pause" else "Play", MediaListener::playPause, glyph = 38.dp,
                )
                Glyph(R.drawable.ic_skip_next, "Next", MediaListener::next, Modifier.atRightEdge(30.dp), glyph = 30.dp)
            }
        }
    }
}
