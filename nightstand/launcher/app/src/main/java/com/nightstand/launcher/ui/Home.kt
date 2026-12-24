package com.nightstand.launcher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nightstand.launcher.NowPlaying
import com.nightstand.launcher.PowerStatus
import com.nightstand.launcher.R
import com.nightstand.launcher.core.Forecast
import com.nightstand.launcher.core.Place
import com.nightstand.launcher.data.AppEntry
import com.nightstand.launcher.data.AppsRepo

class HomeActions(
    val open: (AppEntry) -> Unit = {},
    val allApps: () -> Unit = {},
    val settings: () -> Unit = {},
    val talk: () -> Unit = {},
    val alarms: () -> Unit = {},
    val music: () -> Unit = {},
    /** Sends the screen dark. Only offered on the stand: in the hand there is a power button. */
    val goDark: () -> Unit = {},
)

/** The close-up view: the time, four square widgets, and the apps in a dock. */
@Composable
fun Home(
    moment: Moment, forecast: Forecast?, power: PowerStatus, playing: NowPlaying?,
    shelf: List<AppEntry>, actions: HomeActions, modifier: Modifier = Modifier,
) = OnBackdrop(Backdrop.at(moment)) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight
        val margin = if (wide) 48.dp else 36.dp
        val square = (maxHeight - margin * 2 - DOCK - RISE - GAP) / 2
        Column(Modifier.fillMaxSize().padding(margin)) {
            if (wide) {
                Row(Modifier.weight(1f)) {
                    Clock(moment, power, 172, actions, Modifier.weight(1f).fillMaxHeight())
                    Widgets(moment, forecast, power, playing, actions, Modifier.size(square * 2 + GAP, square * 2 + GAP))
                }
            } else {
                Clock(moment, power, 172, actions, Modifier.fillMaxWidth().padding(vertical = 24.dp))
                Widgets(moment, forecast, power, playing, actions, Modifier.fillMaxWidth().weight(1f))
            }
            Spacer(Modifier.height(RISE))
            Dock(shelf, actions, Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

private val DOCK = 96.dp
private val RISE = 28.dp

@Composable
private fun Clock(moment: Moment, power: PowerStatus, size: Int, actions: HomeActions, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.Center) {
        BasicText(moment.date, style = Look.text(25, 500, Look.Ink.copy(alpha = 0.78f)))
        BasicText(moment.time, style = Look.clock(with(LocalDensity.current) { size.dp.toSp() }, weight = 400))
        Spacer(Modifier.height(26.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassPill(R.drawable.ic_mic, "Ask", actions.talk)
            if (power.place == Place.DOCKED) GlassPill(R.drawable.ic_bedtime, "Screen off", actions.goDark)
            Glyph(R.drawable.ic_settings, "Settings", actions.settings, Modifier.glass(CircleShape))
        }
    }
}

@Composable
private fun GlassPill(icon: Int, text: String, onClick: () -> Unit) {
    Row(
        Modifier.press(onClick = onClick).glass(CircleShape).height(56.dp).padding(start = 18.dp, end = 24.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(painterResource(icon), null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(Look.Ink))
        BasicText(text, style = Look.text(17, 500))
    }
}

@Composable
private fun Dock(shelf: List<AppEntry>, actions: HomeActions, modifier: Modifier) {
    Row(
        modifier.glass(RoundedCornerShape(34.dp)).height(DOCK).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        for (app in shelf) {
            Image(app.icon, app.label, Modifier.size(60.dp).press { actions.open(app) })
        }
        if (shelf.isNotEmpty()) Box(Modifier.size(1.dp, 44.dp).background(Look.Ink.copy(alpha = 0.22f)))
        Glyph(R.drawable.ic_apps, "All apps", actions.allApps, glyph = 30.dp)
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
fun AllApps(
    apps: List<AppEntry>, shelf: List<AppEntry>, actions: AppActions, modifier: Modifier = Modifier, backdrop: Backdrop = Backdrop.NIGHT,
) = OnBackdrop(backdrop, veil = 0.30f) {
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
                BasicText("Hold an app to keep it in the dock", style = Look.text(16, color = Look.Quiet))
            } else {
                BasicText(app.label, Modifier.padding(end = 8.dp), style = Look.text(18, 500))
                val kept = shelf.any { it.id == app.id }
                Pill(if (kept) "Take out of dock" else "Keep in dock", { actions.toggleShelf(app); held = null }, strong = true)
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
