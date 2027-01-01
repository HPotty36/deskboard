package dev.deskboard

import dev.deskboard.data.Agenda
import dev.deskboard.data.Game
import dev.deskboard.data.Headline
import dev.deskboard.data.Http
import dev.deskboard.data.IcsEvent
import dev.deskboard.data.League
import dev.deskboard.data.PcStatus
import dev.deskboard.data.Phase
import dev.deskboard.data.Weather
import dev.deskboard.data.agendaLines
import dev.deskboard.data.boardOrder
import dev.deskboard.data.freshForMs
import dev.deskboard.data.holidaysUrl
import dev.deskboard.data.leagueOn
import dev.deskboard.data.mixHeadlines
import dev.deskboard.data.parseHolidays
import dev.deskboard.data.parseIcs
import dev.deskboard.data.parsePc
import dev.deskboard.data.parseRss
import dev.deskboard.data.parseScoreboard
import dev.deskboard.data.parseWeather
import dev.deskboard.data.relevant
import dev.deskboard.data.scoreboardUrl
import dev.deskboard.data.wanted
import dev.deskboard.data.weatherUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

private const val STALE_SCORES_MS = 20 * 60_000L
private const val STALE_WEATHER_MS = 2 * 60 * 60_000L
private const val STALE_NEWS_MS = 6 * 60 * 60_000L

/** PC 값과 그것을 받은 때. [at] 이 오래되면 PC 가 꺼진 것으로 본다. */
data class PcReading(val status: PcStatus, val at: Long)

/** 화면에 올릴 값을 주기적으로 받아 온다. 화면이 보일 때만 돈다. */
class BoardModel(private val store: Store, private val scope: CoroutineScope) {
    private val _agenda = MutableStateFlow(Agenda())
    private val _weather = MutableStateFlow<Weather?>(null)
    private val _games = MutableStateFlow<List<Game>>(emptyList())
    private val _news = MutableStateFlow<List<Headline>>(emptyList())
    private val _pc = MutableStateFlow<PcReading?>(null)

    val agenda: StateFlow<Agenda> = _agenda
    val weather: StateFlow<Weather?> = _weather
    val games: StateFlow<List<Game>> = _games
    val news: StateFlow<List<Headline>> = _news
    val pc: StateFlow<PcReading?> = _pc

    private var jobs: Job? = null
    private var calendarEvents: List<IcsEvent> = emptyList()
    private var taskEvents: List<IcsEvent> = emptyList()
    private class Bucket(val games: List<Game>, val at: Long)
    private val buckets = HashMap<Pair<League, LocalDate>, Bucket>()
    private val holidays = HashMap<Int, Set<LocalDate>>()
    private var weatherAt = 0L
    private var newsAt = 0L

    fun start() {
        if (jobs?.isActive == true) return
        jobs = scope.launch {
            launch { forever { agendaOnce() } }
            launch { forever { weatherOnce() } }
            launch { forever { scoresOnce() } }
            launch { forever { newsOnce() } }
            launch { forever { pcOnce() } }
        }
    }

    fun stop() {
        jobs?.cancel()
        jobs = null
    }

    /** 설정을 바꾼 뒤에 부른다. 곧바로 새 설정으로 다시 받는다. */
    fun restart() {
        stop()
        start()
    }

    /** [once] 가 돌려준 밀리초만큼 쉬고 되풀이한다. 한 번 실패해도 멈추지 않는다. */
    private suspend fun forever(once: suspend () -> Long) {
        while (true) {
            val wait = try {
                once()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                60_000L
            }
            delay(wait.coerceAtLeast(1_000))
        }
    }

    private suspend fun fetch(url: String, timeoutMs: Int = 15_000, maxBytes: Int = 8 * 1024 * 1024): String =
        withContext(Dispatchers.IO) { Http.get(url, timeoutMs, maxBytes) }

    /** 여러 해 쌓인 캘린더는 크다. */
    private suspend fun fetchCalendar(url: String, zone: ZoneId): List<IcsEvent> =
        withContext(Dispatchers.Default) { parseIcs(fetch(url, 30_000, 48 * 1024 * 1024), zone) }

    private suspend fun agendaOnce(): Long {
        val s = store.settings.value
        val zone = ZoneId.systemDefault()
        val calendars = s.calendarUrls.mapNotNull(::cleanSecretUrl)
        val tasks = cleanSecretUrl(s.taskUrl)
        val configured = calendars.isNotEmpty() || tasks != null
        // 받아 오기 전에, 이미 가진 일정으로 오늘과 내일을 먼저 다시 편다.
        // 자정 직후에 내일 칸이 비거나, 주소를 막 넣었는데 연결이 없다고 나오는 틈을 없앤다.
        run {
            val before = _agenda.value
            val lines = if (before.loaded && configured) withContext(Dispatchers.Default) { agendaLines(calendarEvents, taskEvents, LocalDate.now(zone), zone) } else before.lines
            currentCoroutineContext().ensureActive()
            _agenda.value = before.copy(lines = lines, configured = configured, loaded = before.loaded && configured)
        }
        var failed = false
        var got = false
        if (calendars.isNotEmpty()) {
            val parts = calendars.map { url -> runCatching { fetchCalendar(url, zone) } }
            failed = failed || parts.any { it.isFailure }
            // 하나라도 못 받으면 그 캘린더의 일정이 통째로 사라지므로, 전부 받았을 때만 바꾼다
            if (parts.all { it.isSuccess }) { calendarEvents = parts.flatMap { it.getOrThrow() }; got = true }
        } else calendarEvents = emptyList()
        if (tasks != null) {
            runCatching { fetchCalendar(tasks, zone) }
                .onSuccess { taskEvents = it; got = true }
                .onFailure { failed = true }
        } else taskEvents = emptyList()
        val today = LocalDate.now(zone)
        val lines = withContext(Dispatchers.Default) { agendaLines(calendarEvents, taskEvents, today, zone) }
        // 멈추라는 말을 들은 뒤에는 옛 설정으로 받은 값을 올리지 않는다
        currentCoroutineContext().ensureActive()
        _agenda.value = Agenda(lines, configured, loaded = _agenda.value.loaded && configured || got, failed = failed)
        // 자정이 지나면 오늘이 바뀌므로 그때는 바로 다시 편다
        val toMidnight = Duration.between(ZonedDateTime.now(zone), today.plusDays(1).atStartOfDay(zone)).toMillis() + 5_000
        return minOf(if (failed) 2 * 60_000L else 10 * 60_000L, toMidnight)
    }

    private suspend fun weatherOnce(): Long {
        val s = store.settings.value
        val result = runCatching { parseWeather(fetch(weatherUrl(s.lat, s.lon))) }.getOrNull()
        currentCoroutineContext().ensureActive()
        val nowMs = System.currentTimeMillis()
        if (result != null) {
            _weather.value = result
            weatherAt = nowMs
        } else if (nowMs - weatherAt > STALE_WEATHER_MS) {
            // 두 시간 넘게 못 받은 기온을 지금 기온처럼 두지 않는다
            _weather.value = null
        }
        return if (result != null) 20 * 60_000L else 3 * 60_000L
    }

    private val holidayTriedAt = HashMap<Int, Long>()

    /**
     * 그 해의 공휴일. 임시 공휴일이 해 중간에 생기기도 해서 한 달에 한 번 다시 받는다.
     * 못 받으면 가진 것을 쓰고, 한 시간 안에는 다시 묻지 않는다.
     */
    private suspend fun holidaySet(year: Int): Set<LocalDate> {
        val nowMs = System.currentTimeMillis()
        val saved = holidays[year] ?: store.holidays(year)?.let { runCatching { parseHolidays(it) }.getOrNull() }?.takeIf { it.isNotEmpty() }
        if (saved != null) holidays[year] = saved
        val fresh = saved != null && nowMs - store.holidaysSavedAt(year) < 30L * 24 * 60 * 60_000
        if (fresh || nowMs - (holidayTriedAt[year] ?: 0) < 60 * 60_000L) return saved.orEmpty()
        holidayTriedAt[year] = nowMs
        val got = runCatching {
            val text = fetch(holidaysUrl(year))
            parseHolidays(text).also { if (it.isNotEmpty()) store.saveHolidays(year, text) }
        }.getOrNull()?.takeIf { it.isNotEmpty() }
        if (got != null) holidays[year] = got
        return got ?: saved.orEmpty()
    }

    private suspend fun scoresOnce(): Long {
        val s = store.settings.value
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val year = LocalDate.now(zone).year
        val rest = if (s.nba) holidaySet(year) + (if (LocalDate.now(zone).monthValue == 12) holidaySet(year + 1) else emptySet()) else emptySet()
        // 날짜가 미국 기준이라 UTC 어제, 오늘, 내일을 모두 본다
        val utcDay = now.atZone(ZoneOffset.UTC).toLocalDate()
        val days = listOf(utcDay.minusDays(1), utcDay, utcDay.plusDays(1))
        buckets.keys.retainAll { it.second in days && leagueOn(it.first, s) }
        val nowMs = System.currentTimeMillis()
        for (league in League.entries) {
            if (!leagueOn(league, s)) continue
            for (day in days) {
                val key = league to day
                val old = buckets[key]
                if (old != null && nowMs - old.at < freshForMs(old.games, now)) continue
                // 못 받으면 앞서 받은 값을 그대로 둔다
                runCatching { parseScoreboard(league, fetch(scoreboardUrl(league, day))) }.onSuccess { buckets[key] = Bucket(it, nowMs) }
            }
        }
        currentCoroutineContext().ensureActive()
        // 오래 못 받은 점수는 진행 중인 것처럼 남지 않게 뺀다
        val all = buckets.values.filter { System.currentTimeMillis() - it.at < STALE_SCORES_MS }.flatMap { it.games }.distinctBy { Triple(it.league, it.home + "|" + it.away, it.start) }
        val picked = boardOrder(all.filter { wanted(it, s, zone, rest) && relevant(it, now) })
        _games.value = picked
        val soon = picked.any { it.phase == Phase.Pre && Duration.between(now, it.start).toMinutes() < 20 }
        return when {
            picked.any { it.phase == Phase.Live } -> 45_000L
            soon -> 60_000L
            else -> 5 * 60_000L
        }
    }

    private suspend fun newsOnce(): Long {
        val s = store.settings.value
        val lists = s.feeds.filter { it.url.startsWith("https://", true) }.map { feed ->
            runCatching { withContext(Dispatchers.Default) { parseRss(feed.label, fetch(feed.url)) } }.getOrDefault(emptyList())
        }
        currentCoroutineContext().ensureActive()
        val mixed = mixHeadlines(lists, Instant.now())
        val nowMs = System.currentTimeMillis()
        if (mixed.isNotEmpty() || s.feeds.isEmpty()) {
            _news.value = mixed
            newsAt = nowMs
        } else if (nowMs - newsAt > STALE_NEWS_MS) {
            _news.value = emptyList()
        }
        return if (mixed.isNotEmpty()) 15 * 60_000L else 3 * 60_000L
    }

    private suspend fun pcOnce(): Long {
        val base = cleanPcUrl(store.settings.value.pcUrl)
        if (base.isEmpty()) { _pc.value = null; return 30_000L }
        val status = runCatching { parsePc(fetch("$base/status", 3_000)) }.getOrNull()
        currentCoroutineContext().ensureActive()
        if (status != null) _pc.value = PcReading(status, System.currentTimeMillis())
        // 꺼져 있을 때는 덜 자주 두드린다
        return if (status != null) 5_000L else 20_000L
    }
}
