package com.serotonin.imageslider.core.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap

data class DailyWeather(
    val date: LocalDate,
    val weatherCode: Int,
    val highCelsius: Int,
    val lowCelsius: Int,
)

data class HourlyWeather(
    val time: LocalDateTime,
    val weatherCode: Int,
    val temperatureCelsius: Int,
    val precipitationProbability: Int,
)

data class WeatherForecast(
    val locationName: String,
    val currentTemperature: Int?,
    val apparentTemperature: Int?,
    val humidityPercent: Int?,
    val windKph: Int?,
    val currentWeatherCode: Int?,
    val todayHours: List<HourlyWeather>,
    val days: List<DailyWeather>,
)

object WeatherForecastRepository {
    private data class Place(val name: String, val latitude: Double, val longitude: Double)
    private data class CacheEntry(val savedAt: Long, val forecast: WeatherForecast)
    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private const val CACHE_MILLIS = 3 * 60 * 60 * 1_000L

    suspend fun forecast(city: String, coordinates: WeatherCoordinates? = null): Result<WeatherForecast> = withContext(Dispatchers.IO) {
        runCatching {
            val query = city.trim().ifBlank { "서울" }
            val cacheKey = coordinates?.let { "${"%.3f".format(it.latitude)},${"%.3f".format(it.longitude)}" } ?: query.lowercase()
            cache[cacheKey]?.takeIf { System.currentTimeMillis() - it.savedAt < CACHE_MILLIS }?.forecast?.let { return@runCatching it }

            val place = coordinates?.let { Place("현재 위치", it.latitude, it.longitude) } ?: koreanPlace(query) ?: run {
                val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
                val geo = getJson("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=ko&format=json")
                val result = geo.optJSONArray("results")?.optJSONObject(0) ?: error("도시를 찾을 수 없습니다.")
                Place(
                    listOf(result.optString("name"), result.optString("admin1")).filter { it.isNotBlank() }.distinct().joinToString(" "),
                    result.getDouble("latitude"),
                    result.getDouble("longitude"),
                )
            }
            val weather = getJson(
                "https://api.open-meteo.com/v1/forecast?latitude=${place.latitude}&longitude=${place.longitude}" +
                    "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m" +
                    "&hourly=temperature_2m,weather_code,precipitation_probability" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=7",
            )
            val current = weather.optJSONObject("current")
            val daily = weather.getJSONObject("daily")
            val dates = daily.getJSONArray("time")
            val codes = daily.getJSONArray("weather_code")
            val highs = daily.getJSONArray("temperature_2m_max")
            val lows = daily.getJSONArray("temperature_2m_min")
            val days = List(minOf(7, dates.length(), codes.length(), highs.length(), lows.length())) { index ->
                DailyWeather(
                    date = LocalDate.parse(dates.getString(index)),
                    weatherCode = codes.getInt(index),
                    highCelsius = highs.getDouble(index).toInt(),
                    lowCelsius = lows.getDouble(index).toInt(),
                )
            }
            val hourly = weather.getJSONObject("hourly")
            val hourTimes = hourly.getJSONArray("time")
            val hourCodes = hourly.getJSONArray("weather_code")
            val hourTemperatures = hourly.getJSONArray("temperature_2m")
            val hourRain = hourly.getJSONArray("precipitation_probability")
            val today = days.firstOrNull()?.date
            val todayHours = List(minOf(hourTimes.length(), hourCodes.length(), hourTemperatures.length(), hourRain.length())) { index ->
                HourlyWeather(
                    time = LocalDateTime.parse(hourTimes.getString(index)),
                    weatherCode = hourCodes.getInt(index),
                    temperatureCelsius = hourTemperatures.getDouble(index).toInt(),
                    precipitationProbability = hourRain.optInt(index, 0),
                )
            }.filter { it.time.toLocalDate() == today && it.time.hour % 3 == 0 }.take(8)
            WeatherForecast(
                locationName = place.name.ifBlank { query },
                currentTemperature = current?.optDouble("temperature_2m")?.takeUnless { it.isNaN() }?.toInt(),
                apparentTemperature = current?.optDouble("apparent_temperature")?.takeUnless { it.isNaN() }?.toInt(),
                humidityPercent = current?.optInt("relative_humidity_2m"),
                windKph = current?.optDouble("wind_speed_10m")?.takeUnless { it.isNaN() }?.toInt(),
                currentWeatherCode = current?.optInt("weather_code"),
                todayHours = todayHours,
                days = days,
            ).also {
                cache[cacheKey] = CacheEntry(System.currentTimeMillis(), it)
            }
        }
    }

    private fun koreanPlace(query: String): Place? {
        val normalized = query.replace(" ", "").removeSuffix("특별자치도").removeSuffix("특별자치시")
            .removeSuffix("특별시").removeSuffix("광역시").removeSuffix("시")
        val places = mapOf(
            "서울" to Place("서울", 37.5665, 126.9780),
            "부산" to Place("부산", 35.1796, 129.0756),
            "인천" to Place("인천", 37.4563, 126.7052),
            "대구" to Place("대구", 35.8714, 128.6014),
            "대전" to Place("대전", 36.3504, 127.3845),
            "광주" to Place("광주", 35.1595, 126.8526),
            "울산" to Place("울산", 35.5384, 129.3114),
            "세종" to Place("세종", 36.4800, 127.2890),
            "제주" to Place("제주", 33.4996, 126.5312),
            "수원" to Place("수원", 37.2636, 127.0286),
            "고양" to Place("고양", 37.6584, 126.8320),
            "성남" to Place("성남", 37.4200, 127.1265),
            "용인" to Place("용인", 37.2411, 127.1776),
            "부천" to Place("부천", 37.5034, 126.7660),
            "안산" to Place("안산", 37.3219, 126.8309),
            "화성" to Place("화성", 37.1995, 126.8312),
            "평택" to Place("평택", 36.9921, 127.1129),
            "파주" to Place("파주", 37.7599, 126.7800),
            "춘천" to Place("춘천", 37.8813, 127.7300),
            "강릉" to Place("강릉", 37.7519, 128.8761),
            "전주" to Place("전주", 35.8242, 127.1480),
            "청주" to Place("청주", 36.6424, 127.4890),
            "포항" to Place("포항", 36.0190, 129.3435),
            "창원" to Place("창원", 35.2281, 128.6811),
            "김해" to Place("김해", 35.2285, 128.8894),
            "천안" to Place("천안", 36.8151, 127.1139),
            "목포" to Place("목포", 34.8118, 126.3922),
            "여수" to Place("여수", 34.7604, 127.6622),
        )
        return places[normalized] ?: places.entries.firstOrNull { normalized.contains(it.key) }?.value
    }

    private fun getJson(url: String): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 25_000
        connection.readTimeout = 25_000
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "SerotoninImageSlider/1.2")
        return connection.run {
            try {
                if (responseCode !in 200..299) error("날씨 서버 응답 오류($responseCode)")
                inputStream.bufferedReader().use { JSONObject(it.readText()) }
            } finally {
                disconnect()
            }
        }
    }

    fun icon(weatherCode: Int): String = when (weatherCode) {
        0 -> "☀️"
        1, 2 -> "🌤️"
        3 -> "☁️"
        45, 48 -> "🌫️"
        51, 53, 55, 56, 57 -> "🌦️"
        61, 63, 65, 66, 67, 80, 81, 82 -> "🌧️"
        71, 73, 75, 77, 85, 86 -> "🌨️"
        95, 96, 99 -> "⛈️"
        else -> "🌡️"
    }
}
