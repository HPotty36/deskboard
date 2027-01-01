package dev.deskboard.data

import dev.deskboard.Settings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** [short] 는 여러 경기를 한 줄씩 늘어놓을 때 쓰는 짧은 이름. */
enum class League(val path: String, val label: String, val short: String, val awayFirst: Boolean) {
    LaLiga("soccer/esp.1", "라리가", "라리가", false),
    ChampionsLeague("soccer/uefa.champions", "챔피언스리그", "UCL", false),
    PremierLeague("soccer/eng.1", "프리미어리그", "PL", false),
    Mlb("baseball/mlb", "MLB", "MLB", true),
    Nba("basketball/nba", "NBA", "NBA", true),
}

enum class Phase { Pre, Live, Post }

data class Game(
    val league: League,
    val home: String,
    val away: String,
    val homeScore: Int?,
    val awayScore: Int?,
    val phase: Phase,
    val start: Instant,
    /** 진행 중이면 "63'" 이나 "3쿼터 5:21", 끝났으면 "종료" 나 "연기". 시작 전이면 빈 글자, 늦어지고 있으면 "지연". */
    val note: String,
)

private const val REAL_MADRID = "Real Madrid"
private const val BRAVES = "Atlanta Braves"

/** 하루치 점수판. 이 주소는 날짜 범위를 받지 않아 하루씩 묻는다. */
fun scoreboardUrl(league: League, day: LocalDate): String =
    "https://site.api.espn.com/apis/site/v2/sports/${league.path}/scoreboard?dates=${day.format(DateTimeFormatter.BASIC_ISO_DATE)}"

/** 받아 둔 하루치를 얼마 동안 그대로 써도 되는가. 진행 중이면 짧게, 곧 시작하면 1분, 그 밖에는 10분. */
fun freshForMs(games: List<Game>, now: Instant): Long = when {
    games.any { it.phase == Phase.Live } -> 40_000L
    games.any { it.phase == Phase.Pre && Duration.between(now, it.start).toMinutes() < 30 } -> 60_000L
    else -> 10 * 60_000L
}

private fun JsonElement?.obj(): JsonObject? = this as? JsonObject
private fun JsonElement?.arr(): JsonArray? = this as? JsonArray
private fun JsonObject?.str(key: String): String? = (this?.get(key) as? JsonPrimitive)?.contentOrNull
private fun JsonObject?.int(key: String): Int? = (this?.get(key) as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toDoubleOrNull()?.toInt() }

fun parseScoreboard(league: League, text: String): List<Game> {
    val events = Json.parseToJsonElement(text).jsonObject["events"].arr() ?: return emptyList()
    return events.mapNotNull { runCatching { toGame(league, it.obj()) }.getOrNull() }
}

private fun toGame(league: League, event: JsonObject?): Game? {
    val start = event.str("date")?.let { OffsetDateTime.parse(it).toInstant() } ?: return null
    val competition = event?.get("competitions").arr()?.firstOrNull().obj() ?: return null
    val sides = competition["competitors"].arr()?.mapNotNull { it.obj() } ?: return null
    val home = sides.firstOrNull { it.str("homeAway") == "home" } ?: return null
    val away = sides.firstOrNull { it.str("homeAway") == "away" } ?: return null
    fun name(side: JsonObject) = side["team"].obj().str("displayName") ?: side["team"].obj().str("name")
    val status = competition["status"].obj() ?: event?.get("status").obj()
    val type = status?.get("type").obj()
    val state = type.str("state")
    val kind = type.str("name").orEmpty()
    val called = listOf("POSTPONED", "CANCELED", "CANCELLED", "SUSPENDED", "ABANDONED").firstOrNull { it in kind }
    // 비 때문에 늦어지는 경기는 곧 시작할 수 있으므로 시작 전으로 두고 자주 확인한다
    val delayed = "DELAYED" in kind && state != "in"
    val phase = when {
        delayed -> Phase.Pre
        called != null && state != "in" -> Phase.Post
        state == "in" -> Phase.Live
        state == "post" -> Phase.Post
        else -> Phase.Pre
    }
    val played = phase != Phase.Pre && (called == null || state == "in")
    return Game(
        league = league,
        home = name(home) ?: return null,
        away = name(away) ?: return null,
        homeScore = if (played) home.int("score") else null,
        awayScore = if (played) away.int("score") else null,
        phase = phase,
        start = start,
        note = when {
            delayed -> "지연"
            called != null && state != "in" -> if (called == "POSTPONED") "연기" else "취소"
            phase == Phase.Live -> liveNote(league, kind, status.int("period") ?: 0, status.str("displayClock").orEmpty(), type.str("shortDetail").orEmpty())
            phase == Phase.Post -> "종료"
            else -> ""
        },
    )
}

internal fun liveNote(league: League, kind: String, period: Int, clock: String, shortDetail: String): String = when (league) {
    League.Nba -> when {
        "HALFTIME" in kind -> "하프타임"
        "END_PERIOD" in kind -> if (period <= 4) "${period}쿼터 종료" else "연장 종료"
        period in 1..4 -> "${period}쿼터 $clock".trim()
        period > 4 -> "연장 $clock".trim()
        else -> "진행 중"
    }
    League.Mlb -> {
        val inning = Regex("(\\d+)").find(shortDetail)?.value
        when {
            inning == null -> "진행 중"
            shortDetail.startsWith("Top", true) -> "${inning}회초"
            shortDetail.startsWith("Bot", true) -> "${inning}회말"
            shortDetail.startsWith("Mid", true) -> "${inning}회초 종료"
            shortDetail.startsWith("End", true) -> "${inning}회말 종료"
            else -> "${inning}회"
        }
    }
    else -> when {
        "HALFTIME" in kind -> "하프타임"
        clock.isNotBlank() && clock != "0'" -> clock
        else -> "진행 중"
    }
}

fun leagueOn(league: League, s: Settings): Boolean = when (league) {
    League.LaLiga, League.ChampionsLeague, League.PremierLeague -> s.soccer
    League.Mlb -> s.baseball
    League.Nba -> s.nba
}

/** 쉬는 날(토, 일, 공휴일)인가. */
fun isRestDay(day: LocalDate, holidays: Set<LocalDate>): Boolean =
    day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY || day in holidays

/** NBA 는 쉬는 날 오전 9시부터 오후 1시 전에 시작하는 경기만 본다. */
fun nbaMorning(start: Instant, zone: ZoneId, holidays: Set<LocalDate>): Boolean {
    val local = start.atZone(zone)
    return local.hour in 9..12 && isRestDay(local.toLocalDate(), holidays)
}

fun wanted(game: Game, s: Settings, zone: ZoneId, holidays: Set<LocalDate>): Boolean = leagueOn(game.league, s) && when (game.league) {
    League.LaLiga, League.ChampionsLeague -> game.home == REAL_MADRID || game.away == REAL_MADRID
    League.PremierLeague -> true
    League.Mlb -> game.home == BRAVES || game.away == BRAVES
    League.Nba -> nbaMorning(game.start, zone, holidays)
}

/** 지금 화면에 올릴 만한가: 진행 중이거나, 24시간 안에 시작하거나, 시작한 지 12시간이 안 된 끝난 경기. */
fun relevant(game: Game, now: Instant): Boolean = when (game.phase) {
    Phase.Live -> true
    Phase.Pre -> game.start.isAfter(now.minus(Duration.ofMinutes(30))) && game.start.isBefore(now.plus(Duration.ofHours(24)))
    // 미뤄진 경기는 시작 시각이 앞날로 남아 있기도 해서 위쪽도 막는다
    Phase.Post -> game.start.isAfter(now.minus(Duration.ofHours(12))) && game.start.isBefore(now.plus(Duration.ofHours(24)))
}

/** 진행 중, 곧 시작, 끝난 경기 순. 끝난 경기는 최근 것이 먼저. */
fun boardOrder(games: List<Game>): List<Game> =
    games.filter { it.phase == Phase.Live }.sortedBy { it.start } +
        games.filter { it.phase == Phase.Pre }.sortedBy { it.start } +
        games.filter { it.phase == Phase.Post }.sortedByDescending { it.start }
