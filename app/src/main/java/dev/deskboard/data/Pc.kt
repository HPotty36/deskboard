package dev.deskboard.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/** PC 상태 프로그램이 주는 값. 못 잰 값은 null. 용량은 GB. */
data class PcStatus(
    val cpu: Int?,
    val ramUsed: Double?,
    val ramTotal: Double?,
    val gpu: Int?,
    val vramUsed: Double?,
    val vramTotal: Double?,
    /** ComfyUI 가 켜져 있을 때만. 돌고 있는 작업 수와 기다리는 작업 수. */
    val comfyRunning: Int?,
    val comfyPending: Int?,
) {
    val working: Boolean get() = (comfyRunning ?: 0) > 0
}

fun parsePc(text: String): PcStatus {
    val root = Json.parseToJsonElement(text).jsonObject
    fun num(key: String) = (root[key] as? JsonPrimitive)?.doubleOrNull
    fun int(key: String) = (root[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.doubleOrNull?.toInt() }
    val comfy = root["comfy"] as? JsonObject
    fun comfyInt(key: String) = (comfy?.get(key) as? JsonPrimitive)?.intOrNull
    return PcStatus(
        cpu = int("cpu")?.coerceIn(0, 100),
        ramUsed = num("ramUsed"),
        ramTotal = num("ramTotal"),
        gpu = int("gpu")?.coerceIn(0, 100),
        vramUsed = num("vramUsed"),
        vramTotal = num("vramTotal"),
        comfyRunning = comfyInt("running"),
        comfyPending = comfyInt("pending"),
    )
}
