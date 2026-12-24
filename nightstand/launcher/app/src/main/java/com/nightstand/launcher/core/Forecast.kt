package com.nightstand.launcher.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

enum class Condition(val label: String) {
    CLEAR("Clear"), PARTLY("Partly cloudy"), CLOUDY("Cloudy"), FOG("Fog"),
    RAIN("Rain"), SNOW("Snow"), STORM("Thunderstorms");

    companion object {
        /** WMO weather codes, as Open-Meteo sends them. */
        fun fromCode(code: Int): Condition = when (code) {
            0, 1 -> CLEAR
            2 -> PARTLY
            45, 48 -> FOG
            in 51..67, in 80..82 -> RAIN
            in 71..77, 85, 86 -> SNOW
            in 95..99 -> STORM
            else -> CLOUDY
        }
    }
}

data class Hour(val timeMs: Long, val temp: Int, val condition: Condition)

data class Forecast(
    val temp: Int,
    val condition: Condition,
    val high: Int,
    val low: Int,
    val hours: List<Hour>,
    val sunrises: List<Long>,
    val sunsets: List<Long>,
    val fetchedMs: Long,
) {
    companion object {
        fun parse(text: String, fetchedMs: Long): Forecast {
            val root = JSONObject(text)
            val current = root.getJSONObject("current")
            val hourly = root.getJSONObject("hourly")
            val daily = root.getJSONObject("daily")
            val times = hourly.getJSONArray("time")
            val temps = hourly.getJSONArray("temperature_2m")
            val codes = hourly.getJSONArray("weather_code")
            return Forecast(
                temp = current.getDouble("temperature_2m").roundToInt(),
                condition = Condition.fromCode(current.getInt("weather_code")),
                high = daily.getJSONArray("temperature_2m_max").getDouble(0).roundToInt(),
                low = daily.getJSONArray("temperature_2m_min").getDouble(0).roundToInt(),
                hours = (0 until times.length()).filterNot { temps.isNull(it) || codes.isNull(it) }.map {
                    Hour(times.getLong(it) * 1000, temps.getDouble(it).roundToInt(), Condition.fromCode(codes.getInt(it)))
                },
                sunrises = daily.getJSONArray("sunrise").millis(),
                sunsets = daily.getJSONArray("sunset").millis(),
                fetchedMs = fetchedMs,
            )
        }

        private fun JSONArray.millis() = (0 until length()).map { getLong(it) * 1000 }
    }
}

data class City(val name: String, val region: String, val latitude: Double, val longitude: Double) {
    companion object {
        fun parseList(text: String): List<City> {
            val results = JSONObject(text).optJSONArray("results") ?: return emptyList()
            return (0 until results.length()).map { i ->
                val r = results.getJSONObject(i)
                City(
                    name = r.getString("name"),
                    region = listOf(r.optString("admin1"), r.optString("country_code"))
                        .filter { it.isNotBlank() }.joinToString(", "),
                    latitude = r.getDouble("latitude"),
                    longitude = r.getDouble("longitude"),
                )
            }
        }
    }
}
