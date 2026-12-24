package com.nightstand.launcher.data

import android.util.Log
import com.nightstand.launcher.core.City
import com.nightstand.launcher.core.Forecast
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Weather from Open-Meteo, which needs no account or key. Only the chosen city's position is sent. */
class WeatherRepo {
    private val state = MutableStateFlow<Forecast?>(null)
    val forecast: StateFlow<Forecast?> = state.asStateFlow()

    suspend fun search(name: String): List<City> {
        val query = URLEncoder.encode(name.trim(), "UTF-8")
        return City.parseList(Http.request("https://geocoding-api.open-meteo.com/v1/search?name=$query&count=6"))
    }

    /** Refreshes until cancelled. Call again when the city or the units change. */
    suspend fun keepFresh(city: City?, fahrenheit: Boolean) {
        state.value = null
        if (city == null) return
        while (true) {
            val worked = try {
                state.value = fetch(city, fahrenheit)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("Weather", "Refresh failed: ${e.message}")
                false
            }
            val now = System.currentTimeMillis()
            // Better no weather than yesterday's.
            state.value?.let { if (now - it.fetchedMs > STALE_MS) state.value = null }
            delay(if (worked) REFRESH_MS else RETRY_MS)
        }
    }

    private suspend fun fetch(city: City, fahrenheit: Boolean): Forecast {
        val unit = if (fahrenheit) "fahrenheit" else "celsius"
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=${city.latitude}&longitude=${city.longitude}" +
            "&current=temperature_2m,weather_code" +
            "&hourly=temperature_2m,weather_code" +
            "&daily=temperature_2m_max,temperature_2m_min,sunrise,sunset" +
            "&temperature_unit=$unit&timeformat=unixtime&timezone=auto&forecast_days=2"
        return Forecast.parse(Http.request(url), System.currentTimeMillis())
    }

    private companion object {
        const val REFRESH_MS = 30 * 60_000L
        const val RETRY_MS = 2 * 60_000L
        const val STALE_MS = 6 * 60 * 60_000L
    }
}
