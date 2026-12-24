package com.nightstand.launcher.data

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import com.nightstand.launcher.core.ChargeLimits
import com.nightstand.launcher.core.City
import com.nightstand.launcher.core.NightHours
import com.nightstand.launcher.core.ScreenRest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the stand shows from across the room. Swiping the screen sideways changes it. */
enum class Face { ARCH, DIGITS, PHOTOS }

data class Settings(
    val city: City? = null,
    val fahrenheit: Boolean = true,
    val night: NightHours = NightHours(22 * 60, 7 * 60),
    val nightWhenDark: Boolean = true,
    val dawnGlow: Boolean = true,
    val photoFolder: Uri? = null,
    val face: Face = Face.ARCH,
    /** How long the clock stays lit after the last touch, or [ScreenRest.NEVER] to stay on. */
    val clockMinutes: Int = 10,
    val favorites: List<String> = emptyList(),
    val guardOn: Boolean = false,
    val plugOnUrl: String = "",
    val plugOffUrl: String = "",
    val limits: ChargeLimits = ChargeLimits(50, 80),
) {
    val guardReady get() = guardOn && plugOnUrl.isNotBlank() && plugOffUrl.isNotBlank()
}

class Prefs(context: Context) {
    private val store = context.getSharedPreferences("nightstand", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val settings: StateFlow<Settings> = state.asStateFlow()

    fun update(change: (Settings) -> Settings) {
        val s = change(state.value)
        state.value = s
        store.edit {
            putString("city", s.city?.name)
            putString("cityRegion", s.city?.region)
            putString("cityLat", s.city?.latitude?.toString())
            putString("cityLon", s.city?.longitude?.toString())
            putBoolean("fahrenheit", s.fahrenheit)
            putInt("nightStart", s.night.start)
            putInt("nightEnd", s.night.end)
            putBoolean("nightWhenDark", s.nightWhenDark)
            putBoolean("dawnGlow", s.dawnGlow)
            putString("photoFolder", s.photoFolder?.toString())
            putString("face", s.face.name)
            putInt("clockMinutes", s.clockMinutes)
            putString("favorites", s.favorites.joinToString("\n"))
            putBoolean("guardOn", s.guardOn)
            putString("plugOnUrl", s.plugOnUrl)
            putString("plugOffUrl", s.plugOffUrl)
            putInt("guardLow", s.limits.low)
            putInt("guardHigh", s.limits.high)
        }
    }

    private fun load(): Settings {
        val d = Settings()
        val name = store.getString("city", null)
        val lat = store.getString("cityLat", null)?.toDoubleOrNull()
        val lon = store.getString("cityLon", null)?.toDoubleOrNull()
        return Settings(
            city = if (name != null && lat != null && lon != null) {
                City(name, store.getString("cityRegion", "").orEmpty(), lat, lon)
            } else null,
            fahrenheit = store.getBoolean("fahrenheit", d.fahrenheit),
            night = NightHours(store.getInt("nightStart", d.night.start), store.getInt("nightEnd", d.night.end)),
            nightWhenDark = store.getBoolean("nightWhenDark", d.nightWhenDark),
            dawnGlow = store.getBoolean("dawnGlow", d.dawnGlow),
            photoFolder = store.getString("photoFolder", null)?.let(Uri::parse),
            // Before there were faces to choose from, picking a folder was choosing photos.
            face = Face.entries.find { it.name == store.getString("face", null) }
                ?: if (store.contains("photoFolder")) Face.PHOTOS else d.face,
            clockMinutes = store.getInt("clockMinutes", d.clockMinutes),
            favorites = store.getString("favorites", "").orEmpty().split("\n").filter { it.isNotBlank() },
            guardOn = store.getBoolean("guardOn", d.guardOn),
            plugOnUrl = store.getString("plugOnUrl", "").orEmpty(),
            plugOffUrl = store.getString("plugOffUrl", "").orEmpty(),
            limits = runCatching {
                ChargeLimits(store.getInt("guardLow", d.limits.low), store.getInt("guardHigh", d.limits.high))
            }.getOrDefault(d.limits),
        )
    }
}
