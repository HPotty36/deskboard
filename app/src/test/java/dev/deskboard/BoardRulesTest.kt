package dev.deskboard

import dev.deskboard.data.Game
import dev.deskboard.data.Headline
import dev.deskboard.data.League
import dev.deskboard.data.Phase
import dev.deskboard.data.boardOrder
import dev.deskboard.data.liveNote
import dev.deskboard.data.mixHeadlines
import dev.deskboard.data.nbaMorning
import dev.deskboard.data.parseHolidays
import dev.deskboard.data.parsePc
import dev.deskboard.data.parseRss
import dev.deskboard.data.parseScoreboard
import dev.deskboard.data.parseWeather
import dev.deskboard.data.relevant
import dev.deskboard.data.wanted
import dev.deskboard.data.Agenda
import dev.deskboard.data.AgendaLine
import dev.deskboard.ui.AgendaRow
import dev.deskboard.ui.Draft
import dev.deskboard.ui.agendaRows
import dev.deskboard.ui.agendaTag
import dev.deskboard.ui.isOver
import dev.deskboard.ui.matchCell
import dev.deskboard.ui.statusCell
import dev.deskboard.ui.draftOf
import dev.deskboard.ui.gamePages
import dev.deskboard.ui.problems
import dev.deskboard.ui.toSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class BoardRulesTest {
    @Test
    fun gamePagesKeepOneDayPerPage() {
        val days = listOf("오늘", "오늘", "오늘", "내일", "내일")
        assertEquals(listOf(0 to 2, 2 to 3, 3 to 5), gamePages(days, perPage = 2))
        assertEquals(listOf(0 to 3, 3 to 5), gamePages(days, perPage = 6))
        assertEquals(listOf(0 to 1, 1 to 2), gamePages(listOf("오늘", "오늘"), perPage = 1))
        assertTrue(gamePages(emptyList(), perPage = 4).isEmpty())
    }

    @Test
    fun boardRowShowsKickoffThenScore() {
        val now = ZonedDateTime.of(2027, 1, 1, 23, 57, 0, 0, ZoneId.of("Asia/Seoul"))
        val pre = Game(League.PremierLeague, "Leeds United", "Everton", null, null, Phase.Pre, Instant.parse("2027-01-01T20:00:00Z"), "")
        assertEquals("05:00", statusCell(pre, now))
        assertTrue(matchCell(pre).contains(" \u2014 "))
        val live = pre.copy(homeScore = 2, awayScore = 1, phase = Phase.Live, note = "67'")
        assertEquals("67'", statusCell(live, now))
        assertTrue(matchCell(live).contains(" 2 : 1 "))
        assertEquals("종료", statusCell(live.copy(phase = Phase.Post, note = ""), now))
        // 야구와 농구는 원정 팀을 먼저 쓴다
        val nba = Game(League.Nba, "Home", "Away", 101, 99, Phase.Post, Instant.parse("2027-01-02T00:30:00Z"), "종료")
        assertTrue(matchCell(nba).contains(" 99 : 101 "))
    }

    private val seoul = ZoneId.of("Asia/Seoul")
    private fun at(s: String) = Instant.parse(s)
    private fun game(league: League, home: String, away: String, phase: Phase, start: String) = Game(league, home, away, null, null, phase, at(start), "")

    @Test
    fun scoreboardIsRead() {
        val text = """{"events":[{"date":"2027-01-02T13:00Z","competitions":[{"competitors":[
            {"homeAway":"home","score":"2","team":{"displayName":"Real Madrid"}},
            {"homeAway":"away","score":"1","team":{"displayName":"Sevilla"}}],
            "status":{"displayClock":"63'","period":2,"type":{"name":"STATUS_SECOND_HALF","state":"in","shortDetail":"63'"}}}]},
            {"date":"2027-01-03T20:00Z","competitions":[{"competitors":[
            {"homeAway":"home","score":"0","team":{"displayName":"Getafe"}},
            {"homeAway":"away","score":"0","team":{"displayName":"Girona"}}],
            "status":{"displayClock":"0'","type":{"name":"STATUS_POSTPONED","state":"post","shortDetail":"Postponed"}}}]}]}"""
        val games = parseScoreboard(League.LaLiga, text)
        assertEquals(2, games.size)
        assertEquals(Phase.Live, games[0].phase)
        assertEquals(2, games[0].homeScore)
        assertEquals("63'", games[0].note)
        assertEquals("연기", games[1].note)
        assertNull(games[1].homeScore)
    }

    @Test
    fun liveNotesReadNaturally() {
        assertEquals("하프타임", liveNote(League.PremierLeague, "STATUS_HALFTIME", 1, "45'", "HT"))
        assertEquals("3쿼터 5:21", liveNote(League.Nba, "STATUS_IN_PROGRESS", 3, "5:21", "5:21 - 3rd"))
        assertEquals("연장 2:00", liveNote(League.Nba, "STATUS_IN_PROGRESS", 5, "2:00", ""))
        assertEquals("5회말", liveNote(League.Mlb, "STATUS_IN_PROGRESS", 5, "", "Bot 5th"))
    }

    @Test
    fun nbaOnlyOnRestDayMornings() {
        val holidays = setOf(LocalDate.parse("2027-01-01"))
        // 2027-01-01 은 금요일이자 공휴일. 오전 10시 시작.
        assertTrue(nbaMorning(at("2027-01-01T01:00:00Z"), seoul, holidays))
        // 같은 날 오후 1시 시작은 뺀다
        assertFalse(nbaMorning(at("2027-01-01T04:00:00Z"), seoul, holidays))
        // 평일(월요일) 오전
        assertFalse(nbaMorning(at("2027-01-04T01:00:00Z"), seoul, holidays))
        // 토요일 오전 9시
        assertTrue(nbaMorning(at("2027-01-02T00:00:00Z"), seoul, holidays))
    }

    @Test
    fun onlyFollowedTeamsArePicked() {
        val s = Settings()
        assertTrue(wanted(game(League.LaLiga, "Real Madrid", "Sevilla", Phase.Pre, "2027-01-02T13:00:00Z"), s, seoul, emptySet()))
        assertFalse(wanted(game(League.LaLiga, "Getafe", "Sevilla", Phase.Pre, "2027-01-02T13:00:00Z"), s, seoul, emptySet()))
        assertTrue(wanted(game(League.PremierLeague, "Fulham", "Everton", Phase.Pre, "2027-01-02T13:00:00Z"), s, seoul, emptySet()))
        assertFalse(wanted(game(League.PremierLeague, "Fulham", "Everton", Phase.Pre, "2027-01-02T13:00:00Z"), s.copy(soccer = false), seoul, emptySet()))
        assertFalse(wanted(game(League.Mlb, "New York Mets", "Miami Marlins", Phase.Pre, "2027-04-02T23:00:00Z"), s, seoul, emptySet()))
    }

    @Test
    fun oldAndFarGamesAreLeftOut() {
        val now = at("2027-01-02T12:00:00Z")
        assertTrue(relevant(game(League.PremierLeague, "a", "b", Phase.Live, "2027-01-02T11:00:00Z"), now))
        assertTrue(relevant(game(League.PremierLeague, "a", "b", Phase.Pre, "2027-01-02T20:00:00Z"), now))
        assertFalse(relevant(game(League.PremierLeague, "a", "b", Phase.Pre, "2027-01-03T20:00:00Z"), now))
        assertFalse(relevant(game(League.PremierLeague, "a", "b", Phase.Post, "2027-01-01T20:00:00Z"), now))
        val ordered = boardOrder(
            listOf(
                game(League.PremierLeague, "끝", "b", Phase.Post, "2027-01-02T09:00:00Z"),
                game(League.PremierLeague, "전", "b", Phase.Pre, "2027-01-02T20:00:00Z"),
                game(League.PremierLeague, "중", "b", Phase.Live, "2027-01-02T11:00:00Z"),
            ),
        )
        assertEquals(listOf("중", "전", "끝"), ordered.map { it.home })
    }

    @Test
    fun cardsRotateAndNewsAdvances() {
        // 경기, PC, 뉴스 두 건
        val seen = (0 until 8).map { cardAt(it, hasScores = true, hasPc = true, newsCount = 5) }
        assertEquals(
            listOf(Card.Scores, Card.Pc, Card.News(0), Card.News(1), Card.Scores, Card.Pc, Card.News(2), Card.News(3)),
            seen,
        )
        assertEquals(listOf(Card.News(0), Card.News(1), Card.News(2), Card.News(0)), (0 until 4).map { cardAt(it, false, false, 3) })
        assertEquals(Card.Empty, cardAt(3, false, false, 0))
        assertEquals(Card.Pc, cardAt(7, false, true, 0))
    }

    @Test
    fun weatherHolidaysAndPcAreRead() {
        val w = parseWeather("""{"current":{"temperature_2m":-3.4,"weather_code":71},"daily":{"temperature_2m_max":[1.6],"temperature_2m_min":[-6.2],"precipitation_probability_max":[40]}}""")!!
        assertEquals(-3, w.now)
        assertEquals("눈", w.sky)
        assertEquals(2, w.high)
        assertEquals(40, w.rainChance)
        assertEquals(setOf(LocalDate.parse("2027-01-01")), parseHolidays("""[{"date":"2027-01-01","localName":"새해"}]"""))
        val pc = parsePc("""{"cpu":12,"ramUsed":14.2,"ramTotal":31.9,"gpu":97,"vramUsed":7.1,"vramTotal":8.0,"comfy":{"running":1,"pending":2}}""")
        assertTrue(pc.working)
        assertEquals(2, pc.comfyPending)
        assertNull(parsePc("""{"cpu":3,"comfy":null}""").comfyRunning)
    }

    @Test
    fun rssTitlesLoseTheirSourceSuffix() {
        val xml = """<?xml version="1.0"?><rss><channel><title>피드</title>
            <item><title>기사 제목 - 어느 신문</title><pubDate>Fri, 01 Jan 2027 12:00:00 GMT</pubDate><source url="https://example.com">어느 신문</source></item>
            <item><title>하이픈 - 이 들어간 제목 - 다른 신문</title><pubDate>Fri, 01 Jan 2027 11:00:00 GMT</pubDate></item>
            </channel></rss>"""
        val items = parseRss("국제", xml)
        assertEquals("기사 제목", items[0].title)
        assertEquals("어느 신문", items[0].source)
        assertEquals("하이픈 - 이 들어간 제목", items[1].title)
        assertEquals("다른 신문", items[1].source)
        assertEquals(at("2027-01-01T12:00:00Z"), items[0].at)
    }

    @Test
    fun headlinesAlternateAndDropOldOrRepeated() {
        val now = at("2027-01-02T00:00:00Z")
        fun h(section: String, title: String, time: String) = Headline(section, title, "", at(time))
        val mixed = mixHeadlines(
            listOf(
                listOf(h("주요", "가", "2027-01-01T23:00:00Z"), h("주요", "나", "2027-01-01T22:00:00Z")),
                listOf(h("국제", "가", "2027-01-01T23:00:00Z"), h("국제", "다", "2026-12-30T00:00:00Z"), h("국제", "라", "2027-01-01T20:00:00Z")),
            ),
            now,
        )
        assertEquals(listOf("가", "나", "라"), mixed.map { it.title })
    }

    @Test
    fun settingsFormRejectsBadInput() {
        val good = draftOf(Settings())
        assertTrue(problems(good).isEmpty())
        assertEquals(1, problems(good.copy(calendars = "http://example.com/a.ics")).size)
        assertEquals(1, problems(good.copy(lat = "서울")).size)
        assertEquals(1, problems(good.copy(nightTo = "24")).size)
        // 밤 모드를 끄면 보이지 않는 칸 때문에 저장이 막히지 않는다
        assertTrue(problems(good.copy(nightTo = "24"), night = false).isEmpty())
        assertEquals(7, toSettings(good.copy(nightTo = "24"), Settings()).nightTo)
        assertEquals(1, problems(good.copy(feeds = "주소만")).size)
        val saved = toSettings(good.copy(calendars = "webcal://calendar.example.com/a.ics\n", pc = "192.168.0.10/"), Settings())
        assertEquals(listOf("https://calendar.example.com/a.ics"), saved.calendarUrls)
        assertEquals("http://192.168.0.10:8765", saved.pcUrl)
        assertEquals("http://pc.local:9000", cleanPcUrl("http://pc.local:9000/status"))
    }

    @Test
    fun nightWrapsPastMidnight() {
        assertTrue(isNight(3, 0, 7))
        assertFalse(isNight(7, 0, 7))
        assertTrue(isNight(23, 22, 6))
        assertTrue(isNight(2, 22, 6))
        assertFalse(isNight(12, 22, 6))
        assertFalse(isNight(3, 5, 5))
    }

    @Test
    fun finishedEventsGiveWayToUpcomingOnes() {
        val now = ZonedDateTime.of(2027, 1, 4, 17, 0, 0, 0, seoul)
        val today = now.toLocalDate()
        fun line(hour: Int, title: String) = AgendaLine(today, LocalTime.of(hour, 0), title, false, today.atTime(hour + 1, 0).atZone(seoul))
        val agenda = Agenda(listOf(line(9, "가"), line(10, "나"), line(11, "다"), line(13, "라"), line(18, "마"), line(19, "바")), configured = true, loaded = true)
        val rows = agendaRows(agenda, now, capacity = 3).filterIsInstance<AgendaRow.Item>().map { it.line.title }
        assertEquals(listOf("마", "바"), rows)
        // 자리가 넉넉하면 끝난 일정도 그대로 둔다
        assertEquals(6, agendaRows(agenda, now, capacity = 8).size)
    }

    @Test
    fun overdueTasksStayAndOvernightEventsShowTheirEnd() {
        val now = ZonedDateTime.of(2027, 1, 4, 15, 0, 0, 0, seoul)
        val today = now.toLocalDate()
        val task = AgendaLine(today, LocalTime.of(14, 0), "지원서", true, null)
        assertFalse(isOver(task, now))
        val overnight = AgendaLine(today, null, "야간 작업", false, today.atTime(1, 0).atZone(seoul))
        assertEquals("~01:00", agendaTag(overnight, seoul))
        assertTrue(isOver(overnight, now))
        assertEquals("종일", agendaTag(AgendaLine(today, null, "휴가", false, null), seoul))
    }

    @Test
    fun aDelayedGameStaysUpcoming() {
        val text = """{"events":[{"date":"2027-04-02T23:20Z","competitions":[{"competitors":[
            {"homeAway":"home","score":"0","team":{"displayName":"Atlanta Braves"}},
            {"homeAway":"away","score":"0","team":{"displayName":"New York Mets"}}],
            "status":{"type":{"name":"STATUS_DELAYED","state":"pre","shortDetail":"Delayed"}}}]}]}"""
        val game = parseScoreboard(League.Mlb, text).single()
        assertEquals(Phase.Pre, game.phase)
        assertEquals("지연", game.note)
    }

    @Test
    fun aPartialFailureIsSaidOutLoud() {
        val now = ZonedDateTime.of(2027, 1, 4, 17, 0, 0, 0, seoul)
        val rows = agendaRows(Agenda(emptyList(), configured = true, loaded = true, failed = true), now, capacity = 5)
        assertEquals(listOf(AgendaRow.Note("일부 일정 갱신 안 됨")), rows)
    }
}
