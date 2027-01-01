package dev.deskboard

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class Turn { Auto, Wide, Tall }

@Serializable
data class Feed(val label: String, val url: String)

val DefaultFeeds = listOf(
    Feed("주요", "https://news.google.com/rss?hl=ko&gl=KR&ceid=KR:ko"),
    Feed("국제", "https://news.google.com/rss/headlines/section/topic/WORLD?hl=ko&gl=KR&ceid=KR:ko"),
    Feed("경제", "https://news.google.com/rss/headlines/section/topic/BUSINESS?hl=ko&gl=KR&ceid=KR:ko"),
    Feed("과학기술", "https://news.google.com/rss/headlines/section/topic/TECHNOLOGY?hl=ko&gl=KR&ceid=KR:ko"),
)

@Serializable
data class Settings(
    /** 구글 캘린더의 비공개 iCal 주소. 여러 캘린더를 넣을 수 있다. */
    val calendarUrls: List<String> = emptyList(),
    /** TickTick 캘린더 구독 주소. */
    val taskUrl: String = "",
    /** PC 상태 프로그램 주소. 예: http://192.168.0.10:8765 */
    val pcUrl: String = "",
    val place: String = "서울",
    val lat: Double = 37.5665,
    val lon: Double = 126.978,
    val feeds: List<Feed> = DefaultFeeds,
    val soccer: Boolean = true,
    val baseball: Boolean = true,
    val nba: Boolean = true,
    val turn: Turn = Turn.Auto,
    val night: Boolean = true,
    /** 밤 모드가 켜져 있으면 이 시각부터 [nightTo]시 전까지 화면을 어둡게 한다. */
    val nightFrom: Int = 0,
    val nightTo: Int = 7,
    /** 낮 화면 밝기(퍼센트). 0 이면 폰의 밝기 설정을 따른다. */
    val brightness: Int = 0,
)

/** 캘린더 주소는 비밀이라 https 만 받는다. webcal 은 같은 주소의 https 로 바꾼다. */
fun cleanSecretUrl(raw: String): String? {
    val t = raw.trim()
    val url = if (t.startsWith("webcal://", ignoreCase = true)) "https://" + t.substring(9) else t
    return url.takeIf { it.startsWith("https://", ignoreCase = true) && it.length > 12 }
}

/** PC 주소는 집 안에서만 쓰므로 http 도 받는다. 끝의 / 와 /status 는 뗀다. */
fun cleanPcUrl(raw: String): String {
    var t = raw.trim().trimEnd('/').removeSuffix("/status")
    if (t.isEmpty()) return ""
    if (!t.startsWith("http://", true) && !t.startsWith("https://", true)) t = "http://$t"
    if (!Regex(":\\d+$").containsMatchIn(t.substringAfter("://"))) t = "$t:8765"
    return t
}

fun isNight(hour: Int, from: Int, to: Int): Boolean = when {
    from == to -> false
    from < to -> hour in from until to
    else -> hour >= from || hour < to
}

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("board", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private fun load(): Settings = prefs.getString("settings", null)
        ?.let { runCatching { json.decodeFromString<Settings>(it) }.getOrNull() } ?: Settings()

    fun save(settings: Settings) {
        prefs.edit().putString("settings", json.encodeToString(Settings.serializer(), settings)).apply()
        _settings.value = settings
    }

    var lastUpdateCheck: Long
        get() = prefs.getLong("lastUpdateCheck", 0)
        set(value) = prefs.edit().putLong("lastUpdateCheck", value).apply()

    fun holidays(year: Int): String? = prefs.getString("holidays-$year", null)
    fun holidaysSavedAt(year: Int): Long = prefs.getLong("holidays-$year-at", 0)
    fun saveHolidays(year: Int, text: String) =
        prefs.edit().putString("holidays-$year", text).putLong("holidays-$year-at", System.currentTimeMillis()).apply()
}
