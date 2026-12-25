package com.morvel.squareme

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

internal data class WeatherPlace(
    val name: String,
    val admin1: String,
    val country: String,
    val latitude: Double,
    val longitude: Double
) {
    val displayName: String
        get() = listOf(name, admin1, country).filter { it.isNotBlank() }.distinct().joinToString(", ")
}

internal data class WeatherInfo(
    val temperature: String,
    val icon: String
)

internal object WeatherRepository {
    fun searchLocations(query: String): List<WeatherPlace> {
        val value = query.trim()
        if (value.length < 2) return emptyList()

        val encoded = URLEncoder.encode(value, "UTF-8")
        val url =
            "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=8&language=${Locale.getDefault().language.takeIf { it == "tr" || it == "en" } ?: "en"}&format=json"
        val results = getJson(url).optJSONArray("results") ?: return emptyList()

        return buildList {
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val latitude = item.optDouble("latitude", Double.NaN)
                val longitude = item.optDouble("longitude", Double.NaN)
                if (latitude.isNaN() || longitude.isNaN()) continue
                add(
                    WeatherPlace(
                        name = item.optString("name"),
                        admin1 = item.optString("admin1"),
                        country = item.optString("country").ifBlank { if (Locale.getDefault().language == "tr") "Türkiye" else "Turkey" },
                        latitude = latitude,
                        longitude = longitude
                    )
                )
            }
        }
    }

    fun fetch(latitude: Double, longitude: Double): WeatherInfo? {
        if (latitude.isNaN() || longitude.isNaN() ||
            latitude !in -90.0..90.0 || longitude !in -180.0..180.0
        ) return null

        val forecastUrl =
            "https://api.open-meteo.com/v1/forecast" +
                "?latitude=$latitude&longitude=$longitude" +
                "&current=temperature_2m,weather_code,is_day&timezone=auto"

        val current = getJson(forecastUrl).optJSONObject("current") ?: return null
        val temperature = current.optDouble("temperature_2m", Double.NaN)
        if (temperature.isNaN()) return null

        val weatherCode = current.optInt("weather_code", -1)
        val isDay = current.optInt("is_day", 1) == 1
        return WeatherInfo("${temperature.roundToInt()}°", iconFor(weatherCode, isDay))
    }

    private fun getJson(address: String): JSONObject {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) error("Open-Meteo HTTP $status")
            JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun iconFor(code: Int, isDay: Boolean): String = when (code) {
        0 -> if (isDay) "☀️" else "🌙"
        1 -> if (isDay) "🌤️" else "☁️"
        2 -> "⛅"
        3 -> "☁️"
        45, 48 -> "🌫️"
        51, 53, 55, 56, 57 -> "🌦️"
        61, 63, 65, 66, 67 -> "🌧️"
        71, 73, 75, 77 -> "❄️"
        80, 81, 82 -> "🌧️"
        85, 86 -> "🌨️"
        95, 96, 97, 99 -> "⛈️"
        else -> if (isDay) "🌤️" else "☁️"
    }
}
