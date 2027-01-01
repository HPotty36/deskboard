package dev.deskboard.data

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** iCalendar 의 날짜. 종일 일정은 [Day], 시각이 있으면 [Moment]. */
sealed interface IcsTime {
    data class Day(val date: LocalDate) : IcsTime
    data class Moment(val at: ZonedDateTime) : IcsTime
}

data class IcsEvent(
    val uid: String,
    val summary: String,
    val start: IcsTime,
    val end: IcsTime?,
    val rule: Map<String, String>?,
    val excluded: List<IcsTime>,
    val recurrenceId: IcsTime?,
    val cancelled: Boolean,
)

/** 어느 하루에 보여 줄 한 줄. [time] 이 없으면 종일. */
data class Occurrence(val title: String, val day: LocalDate, val time: LocalTime?, val end: ZonedDateTime?)

private val STAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
private val DATE = DateTimeFormatter.BASIC_ISO_DATE

/** 접힌 줄을 펴고 VEVENT 만 읽는다. 읽지 못하는 일정은 건너뛴다. */
fun parseIcs(text: String, floating: ZoneId): List<IcsEvent> {
    // 웹 페이지나 오류 안내문이 200 으로 와도 빈 캘린더로 받아들이지 않는다
    if (!text.contains("BEGIN:VCALENDAR", ignoreCase = true)) throw IllegalArgumentException("iCalendar 가 아니다")
    val lines = ArrayList<String>()
    for (raw in text.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
        if ((raw.startsWith(" ") || raw.startsWith("\t")) && lines.isNotEmpty()) lines[lines.size - 1] += raw.substring(1)
        else lines += raw
    }
    val events = ArrayList<IcsEvent>()
    var block: MutableList<Triple<String, Map<String, String>, String>>? = null
    for (line in lines) {
        when {
            line.equals("BEGIN:VEVENT", true) -> block = ArrayList()
            line.equals("END:VEVENT", true) -> {
                block?.let { runCatching { toEvent(it, floating) }.getOrNull()?.let(events::add) }
                block = null
            }
            block != null -> splitLine(line)?.let(block::add)
        }
    }
    return events
}

private fun splitLine(line: String): Triple<String, Map<String, String>, String>? {
    var quoted = false
    var colon = -1
    for (i in line.indices) {
        val c = line[i]
        if (c == '"') quoted = !quoted
        if (c == ':' && !quoted) { colon = i; break }
    }
    if (colon <= 0) return null
    val head = line.substring(0, colon).split(';')
    val params = head.drop(1).mapNotNull {
        val eq = it.indexOf('=')
        if (eq <= 0) null else it.substring(0, eq).uppercase() to it.substring(eq + 1).trim('"')
    }.toMap()
    return Triple(head[0].uppercase(), params, line.substring(colon + 1))
}

private fun toEvent(props: List<Triple<String, Map<String, String>, String>>, floating: ZoneId): IcsEvent? {
    fun first(name: String) = props.firstOrNull { it.first == name }
    val start = first("DTSTART")?.let { parseTime(it.second, it.third, floating) } ?: return null
    val end = first("DTEND")?.let { parseTime(it.second, it.third, floating) }
    val rule = first("RRULE")?.third?.split(';')?.mapNotNull {
        val eq = it.indexOf('=')
        if (eq <= 0) null else it.substring(0, eq).uppercase() to it.substring(eq + 1).uppercase()
    }?.toMap()
    val excluded = props.filter { it.first == "EXDATE" }.flatMap { p -> p.third.split(',').mapNotNull { parseTime(p.second, it, floating) } }
    return IcsEvent(
        uid = first("UID")?.third.orEmpty(),
        summary = unescape(first("SUMMARY")?.third.orEmpty()).ifBlank { "(제목 없음)" },
        start = start,
        end = end,
        rule = rule,
        excluded = excluded,
        recurrenceId = first("RECURRENCE-ID")?.let { parseTime(it.second, it.third, floating) },
        cancelled = first("STATUS")?.third.equals("CANCELLED", true),
    )
}

private fun unescape(s: String): String = buildString {
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c == '\\' && i + 1 < s.length) {
            when (val n = s[i + 1]) {
                'n', 'N' -> append(' ')
                else -> append(n)
            }
            i += 2
        } else {
            append(c)
            i++
        }
    }
}.trim()

private fun parseTime(params: Map<String, String>, raw: String, floating: ZoneId): IcsTime? {
    val value = raw.trim()
    return runCatching {
        when {
            params["VALUE"].equals("DATE", true) || value.length == 8 -> IcsTime.Day(LocalDate.parse(value, DATE))
            value.endsWith("Z", true) -> IcsTime.Moment(LocalDateTime.parse(value.dropLast(1), STAMP).atZone(ZoneOffset.UTC))
            else -> {
                val zone = params["TZID"]?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: floating
                IcsTime.Moment(LocalDateTime.parse(value, STAMP).atZone(zone))
            }
        }
    }.getOrNull()
}

private fun same(a: IcsTime, b: IcsTime): Boolean = when {
    a is IcsTime.Day && b is IcsTime.Day -> a.date == b.date
    a is IcsTime.Moment && b is IcsTime.Moment -> a.at.toInstant() == b.at.toInstant()
    else -> false
}

/** [from] 부터 [to] 까지(둘 다 포함) 각 날에 걸리는 일정을 편다. */
fun occurrences(events: List<IcsEvent>, from: LocalDate, to: LocalDate, zone: ZoneId): List<Occurrence> {
    val moved = events.filter { it.recurrenceId != null }.groupBy { it.uid }
    val out = ArrayList<Occurrence>()
    for (e in events) {
        if (e.cancelled) continue
        val starts: List<IcsTime> = if (e.rule == null || e.recurrenceId != null) listOf(e.start) else {
            val skip = e.excluded + moved[e.uid].orEmpty().mapNotNull { it.recurrenceId }
            // 여러 날에 걸친 일정이 창 앞에서 시작했을 수 있어 넉넉히 앞에서부터 편다
            recur(e.start, e.rule, from.minusDays(31), to.plusDays(1)).filter { s -> skip.none { same(it, s) } }
        }
        for (s in starts) when (s) {
            is IcsTime.Day -> {
                val first = (e.start as? IcsTime.Day)?.date
                val last = (e.end as? IcsTime.Day)?.date
                val days = if (first != null && last != null) ChronoUnit.DAYS.between(first, last).coerceAtLeast(1) else 1
                for (i in 0 until days.coerceAtMost(366)) {
                    val day = s.date.plusDays(i)
                    if (day in from..to) out += Occurrence(e.summary, day, null, null)
                }
            }
            is IcsTime.Moment -> {
                val length = ((e.start as? IcsTime.Moment)?.at)?.let { st -> (e.end as? IcsTime.Moment)?.at?.let { Duration.between(st, it) } }
                    ?.takeIf { !it.isNegative } ?: Duration.ZERO
                val begin = s.at.withZoneSameInstant(zone)
                val finish = begin.plus(length)
                var day = begin.toLocalDate()
                // 자정에 딱 끝나는 일정은 다음 날에 걸친 것으로 치지 않는다
                val lastDay = if (length.isZero) day else finish.minusNanos(1).toLocalDate()
                var guard = 0
                while (!day.isAfter(lastDay) && guard++ < 366) {
                    if (day in from..to) out += Occurrence(e.summary, day, if (day == begin.toLocalDate()) begin.toLocalTime() else null, finish)
                    day = day.plusDays(1)
                }
            }
        }
    }
    return out.sortedWith(compareBy<Occurrence> { it.day }.thenBy { it.time != null }.thenBy { it.time }.thenBy { it.title })
}

private val WEEKDAYS = mapOf(
    "MO" to DayOfWeek.MONDAY, "TU" to DayOfWeek.TUESDAY, "WE" to DayOfWeek.WEDNESDAY, "TH" to DayOfWeek.THURSDAY,
    "FR" to DayOfWeek.FRIDAY, "SA" to DayOfWeek.SATURDAY, "SU" to DayOfWeek.SUNDAY,
)

/** 반복 규칙을 [windowEnd] 까지 편다. DAILY, WEEKLY, MONTHLY, YEARLY 와 INTERVAL, COUNT, UNTIL, BYDAY, BYMONTHDAY, BYSETPOS, WKST 를 읽는다. */
internal fun recur(start: IcsTime, rule: Map<String, String>, windowStart: LocalDate, windowEnd: LocalDate): List<IcsTime> {
    val baseDate = when (start) { is IcsTime.Day -> start.date; is IcsTime.Moment -> start.at.toLocalDate() }
    fun at(date: LocalDate): IcsTime = when (start) {
        is IcsTime.Day -> IcsTime.Day(date)
        is IcsTime.Moment -> IcsTime.Moment(ZonedDateTime.of(date, start.at.toLocalTime(), start.at.zone))
    }
    val interval = rule["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val count = rule["COUNT"]?.toIntOrNull()
    val until: LocalDate? = rule["UNTIL"]?.let { u ->
        runCatching {
            if (u.length == 8) LocalDate.parse(u, DATE)
            else {
                val stamp = LocalDateTime.parse(u.removeSuffix("Z"), STAMP)
                val zone = (start as? IcsTime.Moment)?.at?.zone ?: ZoneOffset.UTC
                if (u.endsWith("Z")) stamp.atZone(ZoneOffset.UTC).withZoneSameInstant(zone).toLocalDate() else stamp.toLocalDate()
            }
        }.getOrNull()
    }
    val byDay = rule["BYDAY"]?.split(',')?.mapNotNull { token ->
        val day = WEEKDAYS[token.takeLast(2)] ?: return@mapNotNull null
        (token.dropLast(2).toIntOrNull() ?: 0) to day
    }.orEmpty()
    val byMonthDay = rule["BYMONTHDAY"]?.split(',')?.mapNotNull { it.toIntOrNull() }.orEmpty()
    val bySetPos = rule["BYSETPOS"]?.split(',')?.mapNotNull { it.toIntOrNull() }.orEmpty()
    val weekFirst = WEEKDAYS[rule["WKST"]] ?: DayOfWeek.MONDAY
    val last = listOfNotNull(windowEnd, until).min()

    val out = ArrayList<IcsTime>()
    var emitted = 0
    fun emit(date: LocalDate): Boolean {
        if (date.isBefore(baseDate)) return true
        if (date.isAfter(last)) return false
        if (count != null && emitted >= count) return false
        emitted++
        if (!date.isBefore(windowStart)) out += at(date)
        return true
    }
    // COUNT 가 없으면 창 가까이까지 건너뛰어도 결과가 같다
    fun skip(unitsToWindow: Long): Long = if (count != null) 0 else (unitsToWindow / interval - 1).coerceAtLeast(0)

    when (rule["FREQ"]) {
        "DAILY" -> {
            var k = skip(ChronoUnit.DAYS.between(baseDate, windowStart))
            val only = byDay.map { it.second }.toSet()
            while (k < 100_000) {
                val date = baseDate.plusDays(k * interval)
                if (date.isAfter(last)) break
                if ((only.isEmpty() || date.dayOfWeek in only) && !emit(date)) break
                k++
            }
        }
        "WEEKLY" -> {
            val weekStart = baseDate.with(TemporalAdjusters.previousOrSame(weekFirst))
            // 주의 첫 요일에서 며칠 뒤인지로 줄을 세운다
            val offsets = (byDay.map { it.second }.ifEmpty { listOf(baseDate.dayOfWeek) }).distinct()
                .map { Math.floorMod(it.value - weekFirst.value, 7).toLong() }.sorted()
            var k = skip(ChronoUnit.WEEKS.between(weekStart, windowStart))
            loop@ while (k < 20_000) {
                val week = weekStart.plusWeeks(k * interval)
                if (week.isAfter(last)) break
                for (d in offsets) if (!emit(week.plusDays(d))) break@loop
                k++
            }
        }
        "MONTHLY" -> {
            val firstMonth = baseDate.withDayOfMonth(1)
            var k = skip(ChronoUnit.MONTHS.between(firstMonth, windowStart.withDayOfMonth(1)))
            loop@ while (k < 5_000) {
                val month = firstMonth.plusMonths(k * interval)
                if (month.isAfter(last)) break
                val all = when {
                    byDay.isNotEmpty() -> byDay.flatMap { (nth, day) ->
                        // 순서가 없으면 그 달의 그 요일 전부
                        if (nth == 0) (1..month.lengthOfMonth()).map { month.withDayOfMonth(it) }.filter { it.dayOfWeek == day }
                        else listOfNotNull(nthWeekday(month, nth, day))
                    }
                    byMonthDay.isNotEmpty() -> byMonthDay.mapNotNull { dayOfMonth(month, it) }
                    else -> listOfNotNull(dayOfMonth(month, baseDate.dayOfMonth))
                }.distinct().sorted()
                val dates = if (bySetPos.isEmpty()) all else bySetPos.mapNotNull { p ->
                    all.getOrNull(if (p > 0) p - 1 else all.size + p)
                }.distinct().sorted()
                for (d in dates) if (!emit(d)) break@loop
                k++
            }
        }
        "YEARLY" -> {
            var k = skip(ChronoUnit.YEARS.between(baseDate, windowStart))
            while (k < 500) {
                val year = baseDate.year + (k * interval).toInt()
                val date = runCatching { LocalDate.of(year, baseDate.month, baseDate.dayOfMonth) }.getOrNull()
                if (date == null) { if (LocalDate.of(year, 1, 1).isAfter(last)) break } else if (!emit(date)) break
                k++
            }
        }
        else -> emit(baseDate)
    }
    return out
}

private fun dayOfMonth(month: LocalDate, day: Int): LocalDate? {
    val length = month.lengthOfMonth()
    val d = if (day < 0) length + 1 + day else day
    return if (d in 1..length) month.withDayOfMonth(d) else null
}

private fun nthWeekday(month: LocalDate, nth: Int, day: DayOfWeek): LocalDate? = when {
    nth > 0 -> month.with(TemporalAdjusters.dayOfWeekInMonth(nth, day)).takeIf { it.month == month.month }
    nth < 0 -> month.with(TemporalAdjusters.lastInMonth(day)).minusWeeks((-nth - 1).toLong()).takeIf { it.month == month.month }
    else -> null
}
