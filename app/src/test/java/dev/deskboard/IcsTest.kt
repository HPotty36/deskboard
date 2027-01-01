package dev.deskboard

import dev.deskboard.data.agendaLines
import dev.deskboard.data.occurrences
import dev.deskboard.data.parseIcs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class IcsTest {
    private val seoul = ZoneId.of("Asia/Seoul")
    private fun day(s: String) = LocalDate.parse(s)

    private fun cal(vararg events: String) = "BEGIN:VCALENDAR\r\n" + events.joinToString("") { "BEGIN:VEVENT\r\n$it\r\nEND:VEVENT\r\n" } + "END:VCALENDAR\r\n"

    @Test
    fun utcTimeIsShownInLocalZone() {
        val events = parseIcs(cal("UID:a\r\nSUMMARY:회의\r\nDTSTART:20270104T050000Z\r\nDTEND:20270104T060000Z"), seoul)
        val got = occurrences(events, day("2027-01-04"), day("2027-01-04"), seoul)
        assertEquals(1, got.size)
        assertEquals(LocalTime.of(14, 0), got[0].time)
    }

    @Test
    fun foldedLinesAndEscapesAreRead() {
        val events = parseIcs(cal("UID:a\r\nSUMMARY:긴 제목\\, 쉼표\r\n  와 이어진 줄\r\nDTSTART;VALUE=DATE:20270104"), seoul)
        assertEquals("긴 제목, 쉼표 와 이어진 줄", events[0].summary)
    }

    @Test
    fun allDayEventCoversEachDayButNotTheEndDay() {
        val events = parseIcs(cal("UID:a\r\nSUMMARY:여행\r\nDTSTART;VALUE=DATE:20270104\r\nDTEND;VALUE=DATE:20270106"), seoul)
        val got = occurrences(events, day("2027-01-03"), day("2027-01-07"), seoul)
        assertEquals(listOf(day("2027-01-04"), day("2027-01-05")), got.map { it.day })
        assertNull(got[0].time)
    }

    @Test
    fun weeklyRuleWithByDayAndUntil() {
        val events = parseIcs(
            cal("UID:a\r\nSUMMARY:수업\r\nDTSTART;TZID=Asia/Seoul:20260907T190000\r\nDTEND;TZID=Asia/Seoul:20260907T210000\r\nRRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20270106T145959Z"),
            seoul,
        )
        val got = occurrences(events, day("2027-01-04"), day("2027-01-10"), seoul)
        // 1월 4일(월)과 6일(수)까지. UNTIL 이 6일 밤이라 그 뒤는 없다.
        assertEquals(listOf(day("2027-01-04"), day("2027-01-06")), got.map { it.day })
        assertEquals(LocalTime.of(19, 0), got[0].time)
    }

    @Test
    fun countStopsTheRuleEvenFarFromTheStart() {
        val events = parseIcs(cal("UID:a\r\nSUMMARY:약\r\nDTSTART;VALUE=DATE:20261230\r\nRRULE:FREQ=DAILY;COUNT=3"), seoul)
        val got = occurrences(events, day("2026-12-30"), day("2027-01-05"), seoul)
        assertEquals(listOf(day("2026-12-30"), day("2026-12-31"), day("2027-01-01")), got.map { it.day })
    }

    @Test
    fun excludedAndMovedInstancesAreNotShownTwice() {
        val events = parseIcs(
            cal(
                "UID:a\r\nSUMMARY:스터디\r\nDTSTART;TZID=Asia/Seoul:20270104T100000\r\nRRULE:FREQ=DAILY\r\nEXDATE;TZID=Asia/Seoul:20270105T100000",
                "UID:a\r\nSUMMARY:스터디(옮김)\r\nDTSTART;TZID=Asia/Seoul:20270106T150000\r\nRECURRENCE-ID;TZID=Asia/Seoul:20270106T100000",
            ),
            seoul,
        )
        val got = occurrences(events, day("2027-01-04"), day("2027-01-06"), seoul)
        assertEquals(listOf("2027-01-04 10:00 스터디", "2027-01-06 15:00 스터디(옮김)"), got.map { "${it.day} ${it.time} ${it.title}" })
    }

    @Test
    fun monthlyRuleSkipsMonthsWithoutThatDay() {
        val events = parseIcs(cal("UID:a\r\nSUMMARY:결제\r\nDTSTART;VALUE=DATE:20270131\r\nRRULE:FREQ=MONTHLY"), seoul)
        val got = occurrences(events, day("2027-02-01"), day("2027-03-31"), seoul)
        assertEquals(listOf(day("2027-03-31")), got.map { it.day })
    }

    @Test
    fun cancelledEventsAreDropped() {
        val events = parseIcs(cal("UID:a\r\nSUMMARY:취소됨\r\nDTSTART;VALUE=DATE:20270104\r\nSTATUS:CANCELLED"), seoul)
        assertTrue(occurrences(events, day("2027-01-04"), day("2027-01-04"), seoul).isEmpty())
    }

    @Test
    fun agendaPutsAllDayFirstAndMarksTasks() {
        val calendar = parseIcs(cal("UID:a\r\nSUMMARY:면접\r\nDTSTART;TZID=Asia/Seoul:20270104T140000", "UID:b\r\nSUMMARY:휴가\r\nDTSTART;VALUE=DATE:20270104"), seoul)
        val tasks = parseIcs(cal("UID:t\r\nSUMMARY:지원서 마감\r\nDTSTART;VALUE=DATE:20270105"), seoul)
        val lines = agendaLines(calendar, tasks, day("2027-01-04"), seoul)
        assertEquals(listOf("휴가", "면접", "지원서 마감"), lines.map { it.title })
        assertEquals(listOf(false, false, true), lines.map { it.task })
    }

    @Test
    fun weekStartChangesWhichWeeksABiweeklyRuleHits() {
        val events = parseIcs(cal("UID:a\r\nSUMMARY:격주\r\nDTSTART;VALUE=DATE:20270103\r\nRRULE:FREQ=WEEKLY;INTERVAL=2;WKST=SU;BYDAY=SU,MO"), seoul)
        val got = occurrences(events, day("2027-01-01"), day("2027-01-20"), seoul)
        assertEquals(listOf("2027-01-03", "2027-01-04", "2027-01-17", "2027-01-18").map(::day), got.map { it.day })
    }

    @Test
    fun dailyRuleKeepsOnlyListedWeekdays() {
        val events = parseIcs(cal("UID:a\r\nSUMMARY:출근\r\nDTSTART;VALUE=DATE:20270104\r\nRRULE:FREQ=DAILY;BYDAY=MO,TU,WE,TH,FR"), seoul)
        val got = occurrences(events, day("2027-01-08"), day("2027-01-11"), seoul)
        assertEquals(listOf(day("2027-01-08"), day("2027-01-11")), got.map { it.day })
    }

    @Test
    fun lastWorkdayOfTheMonth() {
        val events = parseIcs(cal("UID:a\r\nSUMMARY:마감\r\nDTSTART;VALUE=DATE:20270129\r\nRRULE:FREQ=MONTHLY;BYDAY=MO,TU,WE,TH,FR;BYSETPOS=-1"), seoul)
        val got = occurrences(events, day("2027-02-01"), day("2027-03-31"), seoul)
        assertEquals(listOf(day("2027-02-26"), day("2027-03-31")), got.map { it.day })
    }

    @Test(expected = IllegalArgumentException::class)
    fun aWebPageIsNotACalendar() {
        parseIcs("<html><body>로그인하세요</body></html>", seoul)
    }
}
