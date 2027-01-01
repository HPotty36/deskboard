package dev.deskboard.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** 화면의 일정 한 줄. [task] 는 할 일 목록에서 온 것. */
data class AgendaLine(val day: LocalDate, val time: LocalTime?, val title: String, val task: Boolean, val end: ZonedDateTime?)

data class Agenda(
    val lines: List<AgendaLine> = emptyList(),
    /** 주소가 하나라도 들어 있는가. */
    val configured: Boolean = false,
    /** 한 번이라도 받아 왔는가. */
    val loaded: Boolean = false,
    /** 마지막 시도에서 못 받은 주소가 있는가. */
    val failed: Boolean = false,
)

/** 캘린더와 할 일을 오늘과 내일 두 날로 합친다. 같은 날 같은 시각 같은 제목은 한 번만 남긴다. */
fun agendaLines(calendar: List<IcsEvent>, tasks: List<IcsEvent>, today: LocalDate, zone: ZoneId): List<AgendaLine> {
    val tomorrow = today.plusDays(1)
    val lines = occurrences(calendar, today, tomorrow, zone).map { AgendaLine(it.day, it.time, it.title, false, it.end) } +
        occurrences(tasks, today, tomorrow, zone).map { AgendaLine(it.day, it.time, it.title, true, it.end) }
    return lines.distinctBy { Triple(it.day, it.time, it.title) }
        .sortedWith(compareBy<AgendaLine> { it.day }.thenBy { it.time != null }.thenBy { it.time }.thenBy { it.title })
}
