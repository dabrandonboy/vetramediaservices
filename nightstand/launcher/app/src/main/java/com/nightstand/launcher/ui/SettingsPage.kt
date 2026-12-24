package com.nightstand.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nightstand.launcher.PowerStatus
import com.nightstand.launcher.R
import com.nightstand.launcher.core.ChargeLimits
import com.nightstand.launcher.core.City
import com.nightstand.launcher.core.NightHours
import com.nightstand.launcher.core.PlugAddress
import com.nightstand.launcher.core.PlugCommand
import com.nightstand.launcher.core.ScreenRest
import com.nightstand.launcher.data.Face
import com.nightstand.launcher.data.Settings
import kotlinx.coroutines.launch

class SettingsActions(
    val update: ((Settings) -> Settings) -> Unit = {},
    val searchCity: suspend (String) -> List<City> = { emptyList() },
    val pickPhotos: () -> Unit = {},
    val switchPlug: suspend (Settings, PlugCommand) -> Boolean = { _, _ -> false },
    val mediaAccess: (() -> Unit)? = null,
    val makeHome: (() -> Unit)? = null,
    val close: () -> Unit = {},
)

@Composable
fun SettingsPage(
    settings: Settings, power: PowerStatus, actions: SettingsActions, modifier: Modifier = Modifier, backdrop: Backdrop = Backdrop.NIGHT,
) = OnBackdrop(backdrop, veil = 0.42f) {
    Box(modifier.fillMaxSize().imePadding(), Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 32.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText("Settings", Modifier.weight(1f), style = Look.text(38, 300))
                Glyph(R.drawable.ic_close, "Close", actions.close, Modifier.atRightEdge())
            }
            actions.makeHome?.let { Line("Home screen", "Another launcher opens when you press Home.") { Pill("Use Nightstand", it, strong = true) } }
            actions.mediaAccess?.let { Line("Music", "Let Nightstand see what is playing. It never reads your notifications.") { Pill("Allow", it, strong = true) } }
            ClockSection(settings, actions)
            WeatherSection(settings, actions)
            NightSection(settings, actions)
            BatterySection(settings, power, actions)
            Spacer(Modifier.height(40.dp))
            BasicText("Weather data by Open-Meteo.com", style = Look.text(14, color = Look.Quiet))
        }
    }
}

@Composable
private fun ClockSection(settings: Settings, actions: SettingsActions) {
    Section("Clock")
    Hint("Swipe the clock sideways to change how it looks.")
    Stepper(
        "Go dark after",
        if (settings.clockMinutes == ScreenRest.NEVER) "Never" else "${settings.clockMinutes} min",
        "Fully black, so the screen rests and doesn't wear. Tap it or turn on the light to bring it back.",
    ) { step -> actions.update { it.copy(clockMinutes = ScreenRest.step(it.clockMinutes, step)) } }
    Line("Photos", if (settings.photoFolder == null) "Pick a folder to swipe to by day." else "Swipe the clock sideways to reach your photos.") {
        if (settings.photoFolder == null) Pill("Pick folder", actions.pickPhotos)
        else Pill("Remove", { actions.update { it.copy(photoFolder = null, face = Face.ARCH) } })
    }
}

@Composable
private fun WeatherSection(settings: Settings, actions: SettingsActions) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<City>?>(null) }
    var failed by remember { mutableStateOf(false) }

    Section("Weather")
    val search = {
        if (query.isNotBlank()) scope.launch {
            val result = runCatching { actions.searchCity(query) }
            failed = result.isFailure
            found = result.getOrNull()
        }
        Unit
    }
    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val hint = settings.city?.let { listOf(it.name, it.region).filter(String::isNotBlank).joinToString(", ") } ?: "Your city"
        Field(query, hint, { query = it }, Modifier.weight(1f), KeyboardOptions(imeAction = ImeAction.Search), search)
        Pill("Search", search)
    }
    when {
        failed -> Hint("Couldn't search. Check the Wi-Fi and try again.")
        found?.isEmpty() == true -> Hint("No city by that name.")
        else -> found?.forEach { city ->
            Row(Modifier.fillMaxWidth().press { actions.update { it.copy(city = city) }; found = null; query = "" }.padding(vertical = 13.dp)) {
                BasicText(city.name, style = Look.text(18))
                BasicText("  ${city.region}", style = Look.text(18, color = Look.Quiet))
            }
        }
    }
    Toggle("Fahrenheit", null, settings.fahrenheit) { on -> actions.update { it.copy(fahrenheit = on) } }
}

@Composable
private fun NightSection(settings: Settings, actions: SettingsActions) {
    Section("Night")
    Stepper("Dims at", clockLabel(settings.night.start)) { step ->
        actions.update { it.copy(night = NightHours(wrap(it.night.start + step * 30), it.night.end)) }
    }
    Stepper("Wakes at", clockLabel(settings.night.end)) { step ->
        actions.update { it.copy(night = NightHours(it.night.start, wrap(it.night.end + step * 30))) }
    }
    Toggle("Dim when the room is dark", "At any hour, a minute after the lights go out.", settings.nightWhenDark) { on ->
        actions.update { it.copy(nightWhenDark = on) }
    }
    Toggle("Sunrise before alarms", "The screen brightens slowly for 20 minutes before your next alarm.", settings.dawnGlow) { on ->
        actions.update { it.copy(dawnGlow = on) }
    }
}

@Composable
private fun BatterySection(settings: Settings, power: PowerStatus, actions: SettingsActions) {
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<String?>(null) }

    Section("Battery")
    Hint("Now ${power.level}% and ${power.tempC.toInt()} °C. With a smart plug, Nightstand can let the battery rest between two levels instead of sitting full.")
    Toggle("Battery guard", null, settings.guardOn) { on -> actions.update { it.copy(guardOn = on) } }
    if (!settings.guardOn) return

    Stepper("Charge again at", "${settings.limits.low}%") { step -> actions.update { it.copy(limits = it.limits.moved(low = step * 5)) } }
    Stepper("Stop charging at", "${settings.limits.high}%") { step -> actions.update { it.copy(limits = it.limits.moved(high = step * 5)) } }
    PlugField("Address that turns the plug on", settings.plugOnUrl) { url -> actions.update { it.copy(plugOnUrl = url) } }
    PlugField("Address that turns the plug off", settings.plugOffUrl) { url -> actions.update { it.copy(plugOffUrl = url) } }
    Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        fun test(command: PlugCommand) = scope.launch {
            result = "Trying…"
            val name = if (command == PlugCommand.ON) "on" else "off"
            result = if (actions.switchPlug(settings, command)) "The plug accepted “$name”." else "No answer. Check the address and the Wi-Fi."
        }
        Pill("Test off", { test(PlugCommand.OFF) })
        Pill("Test on", { test(PlugCommand.ON) })
        result?.let { BasicText(it, style = Look.text(16, color = Look.Quiet)) }
    }
}

/** Moves a limit by a step, or leaves both alone if that would make them meet. */
fun ChargeLimits.moved(low: Int = 0, high: Int = 0): ChargeLimits =
    runCatching { ChargeLimits(this.low + low, this.high + high) }.getOrDefault(this)

@Composable
private fun PlugField(label: String, value: String, onChange: (String) -> Unit) {
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText(label, style = Look.text(16, color = Look.Quiet))
        Field(value, "http://192.168.1.50/…", onChange, Modifier.fillMaxWidth(), KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done))
        if (value.isNotBlank()) PlugAddress.problem(value)?.let { BasicText(it, style = Look.text(15, color = Look.Warning)) }
    }
}

@Composable
private fun Section(title: String) =
    BasicText(title, Modifier.padding(top = 44.dp, bottom = 8.dp), style = Look.text(22, 500))

@Composable
private fun Hint(text: String) = BasicText(text, Modifier.padding(vertical = 8.dp), style = Look.text(16, color = Look.Quiet))

@Composable
private fun Line(title: String, detail: String?, control: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 24.dp)) {
            BasicText(title, style = Look.text(18))
            if (detail != null) BasicText(detail, Modifier.padding(top = 3.dp), style = Look.text(15, color = Look.Quiet))
        }
        control()
    }
}

@Composable
private fun Toggle(title: String, detail: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    Box(Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange)) {
        Line(title, detail) {
            val knob by animateDpAsState(if (on) 24.dp else 0.dp, label = "knob")
            Box(
                Modifier.size(56.dp, 32.dp).clip(CircleShape).background(if (on) Look.Sun else Look.Ink.copy(alpha = 0.18f)).padding(3.dp),
            ) {
                Box(Modifier.offset(x = knob).size(26.dp).clip(CircleShape).background(Color.White))
            }
        }
    }
}

@Composable
private fun Stepper(title: String, value: String, detail: String? = null, onStep: (Int) -> Unit) {
    Line(title, detail) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Pill("−", { onStep(-1) })
            BasicText(value, style = Look.text(18, 500))
            Pill("+", { onStep(1) })
        }
    }
}

private const val DAY_MINUTES = 24 * 60
private fun wrap(minutes: Int) = Math.floorMod(minutes, DAY_MINUTES)

private fun clockLabel(minutes: Int): String {
    val hour = (minutes / 60).let { if (it % 12 == 0) 12 else it % 12 }
    return "%d:%02d %s".format(hour, minutes % 60, if (minutes < DAY_MINUTES / 2) "am" else "pm")
}
