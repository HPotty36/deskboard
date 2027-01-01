package dev.deskboard.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import java.time.LocalDate

fun holidaysUrl(year: Int): String = "https://date.nager.at/api/v3/PublicHolidays/$year/KR"

/** Nager.Date 응답에서 날짜만 뽑는다. */
fun parseHolidays(text: String): Set<LocalDate> = Json.parseToJsonElement(text).jsonArray.mapNotNull {
    ((it as? JsonObject)?.get("date") as? JsonPrimitive)?.contentOrNull?.let { d -> runCatching { LocalDate.parse(d) }.getOrNull() }
}.toSet()
