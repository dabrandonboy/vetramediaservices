package com.nightstand.launcher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nightstand.launcher.MediaListener
import com.nightstand.launcher.NowPlaying
import com.nightstand.launcher.PowerStatus
import com.nightstand.launcher.R
import com.nightstand.launcher.core.Forecast
import com.nightstand.launcher.core.Place
import com.nightstand.launcher.core.Sky
import com.nightstand.launcher.data.AppEntry
import com.nightstand.launcher.data.AppsRepo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HomeActions(
    val open: (AppEntry) -> Unit = {},
    val allApps: () -> Unit = {},
    val settings: () -> Unit = {},
    val talk: () -> Unit = {},
    val alarms: () -> Unit = {},
)

@Composable
fun Home(
    moment: Moment, forecast: Forecast?, power: PowerStatus, playing: NowPlaying?,
    shelf: List<AppEntry>, actions: HomeActions, modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight
        Column(Modifier.fillMaxSize().padding(horizontal = if (wide) 64.dp else 40.dp, vertical = 36.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(batteryLine(power), Modifier.weight(1f), style = Look.text(17, color = if (power.plugFault) Look.Warning else Look.Quiet))
                Glyph(R.drawable.ic_settings, "Settings", actions.settings, Modifier.atRightEdge(), tint = Look.Quiet)
            }
            if (wide) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Clock(moment, 148, actions.alarms, Modifier.weight(1.1f))
                    Spacer(Modifier.width(56.dp))
                    Side(moment, forecast, playing, actions, Modifier.weight(1f))
                }
            } else {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
                    Clock(moment, 148, actions.alarms, Modifier.fillMaxWidth())
                    Side(moment, forecast, playing, actions, Modifier.fillMaxWidth())
                }
            }
            Shelf(shelf, actions, Modifier.fillMaxWidth())
        }
    }
}

private fun batteryLine(power: PowerStatus) = when {
    power.plugFault -> "Smart plug isn't answering. Battery ${power.level}%"
    power.guardHolding -> "${power.level}%, resting"
    power.plugged -> "${power.level}%, plugged in"
    else -> "${power.level}%"
}

@Composable
private fun Clock(moment: Moment, size: Int, onAlarms: () -> Unit, modifier: Modifier) {
    Column(modifier) {
        BasicText(moment.date, style = Look.text(24, color = Look.Quiet))
        BasicText(moment.time, style = Look.clock(with(LocalDensity.current) { size.dp.toSp() }))
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.press("Open alarms", onAlarms).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Image(painterResource(R.drawable.ic_alarm), null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(Look.Sun))
            BasicText(moment.alarm ?: "No alarm set", style = Look.text(20))
        }
    }
}

@Composable
private fun Side(moment: Moment, forecast: Forecast?, playing: NowPlaying?, actions: HomeActions, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(44.dp)) {
        if (forecast != null) Weather(moment, forecast) else {
            BasicText("Set your city for the weather", Modifier.press(onClick = actions.settings).padding(vertical = 12.dp), style = Look.text(20, color = Look.Quiet))
        }
        if (playing != null) Player(playing)
    }
}

@Composable
private fun Weather(moment: Moment, forecast: Forecast) {
    val isDay = Sky.position(moment.nowMs, forecast.sunrises, forecast.sunsets)?.isDay != false
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Image(painterResource(forecast.condition.icon(isDay)), null, Modifier.size(44.dp), colorFilter = ColorFilter.tint(Look.Ink))
            BasicText("${forecast.temp}°", style = Look.text(52, 300))
            Column {
                BasicText(forecast.condition.label, style = Look.text(18))
                BasicText("${forecast.high}° high, ${forecast.low}° low", style = Look.text(16, color = Look.Quiet))
            }
        }
        val label = SimpleDateFormat("ha", Locale.getDefault())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (hour in forecast.hours.filter { it.timeMs > moment.nowMs }.take(6)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BasicText(label.format(Date(hour.timeMs)).lowercase(), style = Look.text(14, color = Look.Quiet))
                    val day = Sky.position(hour.timeMs, forecast.sunrises, forecast.sunsets)?.isDay != false
                    Image(painterResource(hour.condition.icon(day)), hour.condition.label, Modifier.size(22.dp), colorFilter = ColorFilter.tint(Look.Quiet))
                    BasicText("${hour.temp}°", style = Look.text(17))
                }
            }
        }
    }
}

@Composable
private fun Player(playing: NowPlaying) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        playing.art?.let {
            Image(
                it.asImageBitmap(), null,
                Modifier.padding(end = 20.dp).size(88.dp).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop,
            )
        }
        Column(Modifier.weight(1f)) {
            BasicText(playing.title, style = Look.text(20, 500), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(playing.artist, style = Look.text(17, color = Look.Quiet), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Glyph(R.drawable.ic_skip_previous, "Previous", MediaListener::previous)
        Glyph(
            if (playing.playing) R.drawable.ic_pause else R.drawable.ic_play_arrow,
            if (playing.playing) "Pause" else "Play", MediaListener::playPause, glyph = 34.dp,
        )
        Glyph(R.drawable.ic_skip_next, "Next", MediaListener::next, Modifier.atRightEdge())
    }
}

@Composable
private fun Shelf(shelf: List<AppEntry>, actions: HomeActions, modifier: Modifier) {
    Row(modifier.height(84.dp), verticalAlignment = Alignment.CenterVertically) {
        Glyph(R.drawable.ic_apps, "All apps", actions.allApps, fill = Look.Surface)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally)) {
            for (app in shelf) {
                Image(app.icon, app.label, Modifier.size(60.dp).press { actions.open(app) })
            }
        }
        Glyph(R.drawable.ic_mic, "Talk to the assistant", actions.talk, fill = Look.Ink, tint = Color.Black)
    }
}

class AppActions(
    val open: (AppEntry) -> Unit = {},
    val toggleShelf: (AppEntry) -> Unit = {},
    val info: (AppEntry) -> Unit = {},
    val uninstall: (AppEntry) -> Unit = {},
    val close: () -> Unit = {},
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AllApps(apps: List<AppEntry>, shelf: List<AppEntry>, actions: AppActions, modifier: Modifier = Modifier) {
    var query by remember { mutableStateOf("") }
    var held by remember { mutableStateOf<AppEntry?>(null) }
    val found = remember(apps, query) { apps.filter { it.label.contains(query.trim(), ignoreCase = true) } }

    Column(modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 32.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Field(query, "Search apps", { query = it }, Modifier.weight(1f).wrapContentWidth(Alignment.Start).width(420.dp)) {
                found.firstOrNull()?.let(actions.open)
            }
            Glyph(R.drawable.ic_close, "Close", actions.close, Modifier.atRightEdge())
        }
        // Held in a fixed strip, so that the grid never jumps under the finger.
        Row(Modifier.height(76.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val app = held
            if (app == null) {
                BasicText("Hold an app to keep it on the shelf", style = Look.text(16, color = Look.Quiet))
            } else {
                BasicText(app.label, Modifier.padding(end = 8.dp), style = Look.text(18, 500))
                val kept = shelf.any { it.id == app.id }
                Pill(if (kept) "Take off shelf" else "Keep on shelf", { actions.toggleShelf(app); held = null }, strong = true)
                Pill("App info", { actions.info(app); held = null })
                Pill("Uninstall", { actions.uninstall(app); held = null })
            }
        }
        LazyVerticalGrid(
            GridCells.Adaptive(118.dp), Modifier.fillMaxWidth().fillMaxHeight(),
            contentPadding = PaddingValues(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            items(found, key = { it.id }) { app ->
                Column(
                    Modifier.clip(RoundedCornerShape(20.dp))
                        .combinedClickable(onLongClickLabel = "More", onLongClick = { held = app }) { actions.open(app) }
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Image(app.icon, null, Modifier.size(62.dp))
                    BasicText(
                        app.label, Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                        style = Look.text(14, color = Look.Ink.copy(alpha = 0.8f)).copy(textAlign = TextAlign.Center),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (apps.isNotEmpty() && found.isEmpty()) {
            Box(Modifier.fillMaxWidth(), Alignment.Center) { BasicText("No app matches", style = Look.text(18, color = Look.Quiet)) }
        }
    }
}

/** Adds or removes one app, keeping what the shelf already shows. */
fun toggledShelf(app: AppEntry, shown: List<AppEntry>): List<String> {
    val ids = shown.map { it.id }
    return if (app.id in ids) ids - app.id else (ids + app.id).takeLast(AppsRepo.SHELF_SIZE)
}

fun homeBrightness(moment: Moment, power: PowerStatus): Float =
    if (moment.night && power.place == Place.DOCKED) 0.08f else AUTO_BRIGHTNESS
