package com.morvel.squareme

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.Date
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

internal data class HourlyWeather(
    val time: String,
    val temperature: String,
    val icon: String
)

internal data class WeatherInfo(
    val temperature: String,
    val icon: String,
    val description: String,
    val minimum: String,
    val maximum: String,
    val hourly: List<HourlyWeather>,
    val humidity: String = "--%",
    val wind: String = "-- km/h"
)

internal object WeatherRepository {
    fun searchLocations(query: String): List<WeatherPlace> {
        val value = query.trim()
        if (value.length < 2) return emptyList()
        val encoded = URLEncoder.encode(value, "UTF-8")
        val language = Locale.getDefault().language
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=8&language=$language&format=json"
        val results = getJson(url).optJSONArray("results") ?: return emptyList()
        return buildList {
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val latitude = item.optDouble("latitude", Double.NaN)
                val longitude = item.optDouble("longitude", Double.NaN)
                if (latitude.isNaN() || longitude.isNaN()) continue
                add(WeatherPlace(item.optString("name"), item.optString("admin1"),
                    item.optString("country").ifBlank { if (language == "tr") "Türkiye" else "Turkey" },
                    latitude, longitude))
            }
        }
    }

    fun fetch(latitude: Double, longitude: Double): WeatherInfo? {
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$latitude&longitude=$longitude" +
            "&current=temperature_2m,weather_code,is_day,relative_humidity_2m,wind_speed_10m" +
            "&hourly=temperature_2m,weather_code" +
            "&daily=temperature_2m_max,temperature_2m_min" +
            "&forecast_days=1&timezone=auto"
        val root = getJson(url)
        val current = root.optJSONObject("current") ?: return null
        val temp = current.optDouble("temperature_2m", Double.NaN)
        if (temp.isNaN()) return null
        val code = current.optInt("weather_code", -1)
        val day = current.optInt("is_day", 1) == 1
        val daily = root.optJSONObject("daily")
        val min = daily?.optJSONArray("temperature_2m_min")?.optDouble(0, Double.NaN) ?: Double.NaN
        val max = daily?.optJSONArray("temperature_2m_max")?.optDouble(0, Double.NaN) ?: Double.NaN
        val hourlyObject = root.optJSONObject("hourly")
        val times = hourlyObject?.optJSONArray("time")
        val temps = hourlyObject?.optJSONArray("temperature_2m")
        val codes = hourlyObject?.optJSONArray("weather_code")
        val nowHour = current.optString("time").take(13)
        val start = (0 until (times?.length() ?: 0)).firstOrNull { times?.optString(it)?.take(13) == nowHour } ?: 0
        val hourly = (start until minOf(start + 6, times?.length() ?: 0)).mapNotNull { i ->
            val t = temps?.optDouble(i, Double.NaN) ?: Double.NaN
            if (t.isNaN()) null else HourlyWeather(
                times?.optString(i)?.takeLast(5) ?: "",
                "${t.roundToInt()}°",
                iconFor(codes?.optInt(i, -1) ?: -1, true)
            )
        }
        return WeatherInfo(
            "${temp.roundToInt()}°", iconFor(code, day), descriptionFor(code),
            if (min.isNaN()) "--°" else "${min.roundToInt()}°",
            if (max.isNaN()) "--°" else "${max.roundToInt()}°",
            hourly,
            "${current.optInt("relative_humidity_2m", -1).takeIf { it >= 0 } ?: "--"}%",
            "${current.optDouble("wind_speed_10m", Double.NaN).takeIf { !it.isNaN() }?.roundToInt() ?: "--"} km/h"
        )
    }

    private fun descriptionFor(code: Int): String {
        val tr = Locale.getDefault().language == "tr"
        return when (code) {
            0 -> if (tr) "Açık" else "Clear"
            1 -> if (tr) "Çoğunlukla açık" else "Mainly clear"
            2 -> if (tr) "Parçalı bulutlu" else "Partly cloudy"
            3 -> if (tr) "Kapalı" else "Overcast"
            45, 48 -> if (tr) "Sisli" else "Fog"
            51, 53, 55 -> if (tr) "Çisenti" else "Drizzle"
            56, 57 -> if (tr) "Dondurucu çisenti" else "Freezing drizzle"
            61, 63, 65 -> if (tr) "Yağmurlu" else "Rain"
            66, 67 -> if (tr) "Dondurucu yağmur" else "Freezing rain"
            71, 73, 75, 77 -> if (tr) "Karlı" else "Snow"
            80, 81, 82 -> if (tr) "Sağanak yağış" else "Rain showers"
            85, 86 -> if (tr) "Kar sağanağı" else "Snow showers"
            95, 96, 99 -> if (tr) "Gök gürültülü fırtına" else "Thunderstorm"
            else -> if (tr) "Hava durumu" else "Weather"
        }
    }

    private fun getJson(address: String): JSONObject {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 10_000; readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) error("Open-Meteo HTTP $status")
            JSONObject(body)
        } finally { connection.disconnect() }
    }

    private fun iconFor(code: Int, isDay: Boolean): String = when (code) {
        0 -> if (isDay) "☀️" else "🌙"
        1 -> if (isDay) "🌤️" else "☁️"
        2 -> "⛅"; 3 -> "☁️"
        45, 48 -> "🌫️"
        51, 53, 55, 56, 57 -> "🌦️"
        61, 63, 65, 66, 67, 80, 81, 82 -> "🌧️"
        71, 73, 75, 77 -> "❄️"
        85, 86 -> "🌨️"
        95, 96, 97, 99 -> "⛈️"
        else -> if (isDay) "🌤️" else "☁️"
    }
}
