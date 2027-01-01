package dev.deskboard.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt

data class Weather(val now: Int, val sky: String, val high: Int?, val low: Int?, val rainChance: Int?)

fun weatherUrl(lat: Double, lon: Double): String =
    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
        "&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
        "&timezone=auto&forecast_days=1"

/** Open-Meteo 응답을 읽는다. 지금 기온이 없으면 null. */
fun parseWeather(text: String): Weather? {
    val root = Json.parseToJsonElement(text).jsonObject
    val current = root["current"] as? JsonObject ?: return null
    val temp = current["temperature_2m"]?.jsonPrimitive?.doubleOrNull ?: return null
    val code = current["weather_code"]?.jsonPrimitive?.intOrNull ?: -1
    val daily = root["daily"] as? JsonObject
    fun first(key: String) = runCatching { daily?.get(key)?.jsonArray?.firstOrNull()?.jsonPrimitive?.doubleOrNull }.getOrNull()
    return Weather(
        now = temp.roundToInt(),
        sky = skyName(code),
        high = first("temperature_2m_max")?.roundToInt(),
        low = first("temperature_2m_min")?.roundToInt(),
        rainChance = first("precipitation_probability_max")?.roundToInt(),
    )
}

/** WMO 날씨 코드를 한 낱말로. */
fun skyName(code: Int): String = when (code) {
    0 -> "맑음"
    1 -> "대체로 맑음"
    2 -> "구름 조금"
    3 -> "흐림"
    45, 48 -> "안개"
    51, 53, 55, 56, 57 -> "이슬비"
    61, 63, 65, 66, 67 -> "비"
    71, 73, 75, 77 -> "눈"
    80, 81, 82 -> "소나기"
    85, 86 -> "눈"
    95, 96, 99 -> "뇌우"
    else -> ""
}
