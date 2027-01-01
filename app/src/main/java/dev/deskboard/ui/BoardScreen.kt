package dev.deskboard.ui

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.deskboard.BoardModel
import dev.deskboard.Card
import dev.deskboard.PC_FRESH_MS
import dev.deskboard.Settings
import dev.deskboard.cardAt
import dev.deskboard.data.Agenda
import dev.deskboard.data.AgendaLine
import dev.deskboard.data.Phase
import dev.deskboard.data.Weather
import dev.deskboard.dwellMs
import dev.deskboard.isNight
import dev.deskboard.update.UpdateState
import dev.deskboard.update.Updater
import dev.deskboard.update.release
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DayStyle
import java.util.Locale

private val HM = DateTimeFormatter.ofPattern("HH:mm")

/** 다른 카드를 잠깐 넘겨 본 뒤, 진행 중인 경기나 작업 카드로 돌아오기까지. */
private const val PEEK_MS = 15_000L

@Composable
fun BoardScreen(model: BoardModel, settings: Settings, updater: Updater, onSettings: () -> Unit) {
    val now by rememberNow()
    val agenda by model.agenda.collectAsStateWithLifecycle()
    val weather by model.weather.collectAsStateWithLifecycle()
    val games by model.games.collectAsStateWithLifecycle()
    val news by model.news.collectAsStateWithLifecycle()
    val pcReading by model.pc.collectAsStateWithLifecycle()
    val update by updater.state.collectAsStateWithLifecycle()

    val night = settings.night && isNight(now.hour, settings.nightFrom, settings.nightTo)
    ScreenBrightness(night, settings.brightness)
    val shift by rememberShift()

    // now 는 10초마다 바뀌므로 PC 가 꺼지면 30초 안에 카드에서 빠진다
    val pc = pcReading?.takeIf { System.currentTimeMillis() - it.at < PC_FRESH_MS }?.status
    val live = games.any { it.phase == Phase.Live }
    val working = pc?.working == true
    // 경기가 진행 중이면 그 카드만 둔다. 눌러서 넘기면 15초 동안 다른 카드를 보고 돌아온다.
    // 작업은 몇 시간씩 돌기도 해서 고정하지 않고, 대신 PC 카드가 오래 머문다.
    var peeks by remember { mutableIntStateOf(0) }
    var peek by remember { mutableStateOf(false) }
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(peeks) {
        if (peeks > 0) {
            peek = true
            delay(PEEK_MS)
            peek = false
        }
    }
    val newsCount = if (night) 0 else news.size
    fun cardFor(at: Int, narrow: Boolean) =
        cardAt(at, hasScores = games.isNotEmpty(), hasPc = pc != null && !narrow, newsCount = if (narrow) 0 else newsCount)
    val card = cardFor(step, narrow = live && !peek)
    LaunchedEffect(step, card, live, working) {
        delay(dwellMs(card, live, working))
        step++
    }
    // 경기 목록이 한 번에 다 안 들어가면, 경기 카드가 돌아올 때마다 다음 쪽을 보여 준다
    var scoreTurn by remember { mutableIntStateOf(0) }
    LaunchedEffect(step) { if (card == Card.Scores) scoreTurn++ }
    val next: () -> Unit = {
        if (live) peeks++
        // 넘겼는데 같은 카드가 또 나오지 않게, 다른 카드가 나올 때까지 넘긴다
        var to = step + 1
        var tries = 0
        while (tries++ < 6 && cardFor(to, narrow = false) == card) to++
        step = to
    }

    var chrome by remember { mutableStateOf(false) }
    LaunchedEffect(chrome) {
        if (chrome) {
            delay(6_000)
            chrome = false
        }
    }

    CompositionLocalProvider(LocalInk provides if (night) NightInk else DayInk) {
        val ink = LocalInk.current
        BoxWithConstraints(
            // 노치가 있는 폰을 가로로 눕히면 왼쪽 가운데가 가려지므로 그만큼 비운다
            Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.displayCutout).pointerInput(Unit) {
                detectTapGestures(onLongPress = { onSettings() }, onTap = { chrome = !chrome })
            },
        ) {
            val wide = maxWidth > maxHeight
            val w = maxWidth
            val h = maxHeight
            val pad = if (wide) 28.dp else 24.dp
            Box(Modifier.fillMaxSize().offset { shift }.padding(pad)) {
                if (wide) {
                    val gutter = 48.dp
                    val left = (w - pad * 2 - gutter) * 0.46f
                    val clockSize = minOf(left / 3.1f, h * 0.215f)
                    Row(Modifier.fillMaxSize()) {
                        Column(Modifier.width(left).fillMaxHeight()) {
                            ClockBlock(now, settings.place, weather, clockSize)
                            Spacer(Modifier.height(14.dp))
                            AgendaBlock(agenda, now, null, Modifier.fillMaxSize(), onSettings)
                        }
                        Spacer(Modifier.width(gutter))
                        // 카드의 첫 글줄이 시계 숫자의 윗선과 나란히 오도록 조금 내린다
                        CardArea(card, games, pc, news, now, scoreTurn, night, Modifier.weight(1f).fillMaxHeight().padding(top = clockSize * 0.13f), next, onSettings)
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        ClockBlock(now, settings.place, weather, clockSize = minOf((w - pad * 2) / 3.1f, h * 0.17f))
                        Spacer(Modifier.height(20.dp))
                        AgendaBlock(agenda, now, 6, Modifier.fillMaxWidth(), onSettings)
                        Spacer(Modifier.height(36.dp))
                        CardArea(card, games, pc, news, now, scoreTurn, night, Modifier.fillMaxWidth().weight(1f), next, onSettings)
                    }
                }
                // 아무것도 연결하지 않은 처음에는 설정으로 가는 길을 늘 보여 준다.
                // 오래 떠 있을 수 있는 글이라 화면을 옮기는 상자 안에 둔다.
                val newer = update.release?.takeIf { update !is UpdateState.Installing }
                if (chrome || !agenda.configured || newer != null) {
                    Row(Modifier.align(Alignment.BottomEnd).offset(y = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (newer != null) T("새 버전 ${newer.version}", Type.label, ink.dim, Modifier.padding(end = 20.dp))
                        if (chrome || !agenda.configured) {
                            Box(
                                Modifier.clickable(role = Role.Button, onClick = onSettings).defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                                contentAlignment = Alignment.CenterEnd,
                            ) { T("설정", Type.label, ink.text) }
                        }
                    }
                }
            }
        }
    }
}

/** 10초마다 지금 시각을 다시 낸다. 분이 바뀌는 순간에 맞춰 깬다. */
@Composable
private fun rememberNow(): State<ZonedDateTime> = produceState(ZonedDateTime.now()) {
    while (true) {
        value = ZonedDateTime.now(ZoneId.systemDefault())
        delay(10_000 - System.currentTimeMillis() % 10_000 + 30)
    }
}

/**
 * 같은 글자가 같은 화소에 오래 머물지 않게 화면 전체를 1분마다 옮긴다.
 * 시계 숫자의 획이 굵어서, 획 굵기만큼은 움직여야 가운데 화소도 쉰다.
 */
@Composable
private fun rememberShift(): State<IntOffset> {
    val density = LocalDensity.current
    val dx = with(density) { 12.dp.roundToPx() }
    val dy = with(density) { 8.dp.roundToPx() }
    return produceState(IntOffset.Zero, dx, dy) {
        val ring = listOf(0 to 0, 1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1)
        var i = 0
        while (true) {
            delay(60_000)
            i = (i + 1) % ring.size
            value = IntOffset(ring[i].first * dx, ring[i].second * dy)
        }
    }
}

/** 밤에는 화면을 어둡게 한다. 낮에는 설정한 밝기를, 없으면 폰의 밝기를 따른다. 상황판을 벗어나면 되돌린다. */
@Composable
private fun ScreenBrightness(night: Boolean, dayPercent: Int) {
    val activity = LocalContext.current as? Activity
    DisposableEffect(night, dayPercent, activity) {
        fun set(value: Float) {
            activity?.window?.let { it.attributes = it.attributes.apply { screenBrightness = value } }
        }
        set(
            when {
                night -> 0.04f
                dayPercent in 1..100 -> dayPercent / 100f
                else -> WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            },
        )
        onDispose { set(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) }
    }
}

@Composable
private fun ClockBlock(now: ZonedDateTime, place: String, weather: Weather?, clockSize: Dp) {
    val ink = LocalInk.current
    // 글자 크기를 dp 로 잡아 시스템 글자 크기 설정과 상관없이 칸에 맞춘다
    val size = with(LocalDensity.current) { clockSize.toSp() }
    Column {
        // 큰 숫자는 왼쪽에 빈 틈이 있어, 아래 글줄과 왼쪽 끝이 맞도록 조금 당긴다
        T(now.format(HM), Type.clock.copy(fontSize = size), ink.clock, Modifier.offset(x = -(clockSize * 0.058f)))
        Spacer(Modifier.height(6.dp))
        T(dateLine(now.toLocalDate()), Type.date, ink.text)
        val line = weatherLine(place, weather)
        if (line.isNotEmpty()) T(line, Type.meta, ink.dim, Modifier.padding(top = 2.dp))
    }
}

internal fun dateLine(day: LocalDate): String =
    "${day.monthValue}월 ${day.dayOfMonth}일 ${day.dayOfWeek.getDisplayName(DayStyle.FULL, Locale.KOREAN)}"

/** 영하를 붙임표로 쓰면 지역 이름 뒤의 줄표처럼 읽혀서 빼기 기호(−)로 쓴다. */
internal fun degrees(value: Int): String = (if (value < 0) "\u2212${-value}" else value.toString()) + "°"

/** "서울 −9° 구름 조금 · −7° / −13°". 뒤의 둘은 오늘 최고와 최저. */
internal fun weatherLine(place: String, w: Weather?): String {
    if (w == null) return ""
    val parts = ArrayList<String>()
    parts += listOf(place.trim(), degrees(w.now), w.sky).filter { it.isNotEmpty() }.joinToString(" ")
    if (w.high != null && w.low != null) parts += "${degrees(w.high)} / ${degrees(w.low)}"
    if ((w.rainChance ?: 0) >= 30) parts += "강수 ${w.rainChance}%"
    return parts.joinToString(" · ")
}

internal sealed interface AgendaRow {
    data class Head(val text: String) : AgendaRow
    data class Item(val line: AgendaLine, val today: Boolean) : AgendaRow
    data class Note(val text: String) : AgendaRow
    /** 아직 캘린더를 연결하지 않았다. 누르면 설정으로 간다. */
    data object Setup : AgendaRow
}

/** 자리에 들어가는 만큼만 보여 주고, 남으면 몇 건이 더 있는지 적는다. */
internal fun agendaRows(agenda: Agenda, now: ZonedDateTime, capacity: Int): List<AgendaRow> {
    val today = now.toLocalDate()
    if (!agenda.configured) return listOf(AgendaRow.Setup)
    if (!agenda.loaded) return listOf(AgendaRow.Note(if (agenda.failed) "일정 못 불러옴 · 주소 확인 필요" else "일정 불러오는 중"))
    val todays = agenda.lines.filter { it.day == today }
    val tomorrows = agenda.lines.filter { it.day == today.plusDays(1) }
    // 일부를 못 받았으면 한 줄을 그 안내에 쓴다. 이때는 일정이 없다고 잘라 말하지 않는다.
    val room = if (agenda.failed) (capacity - 1).coerceAtLeast(1) else capacity
    fun build(list: List<AgendaLine>): List<AgendaRow> {
        val rows = ArrayList<AgendaRow>()
        if (list.isEmpty()) { if (!agenda.failed) rows += AgendaRow.Note("오늘 일정 없음") } else list.forEach { rows += AgendaRow.Item(it, true) }
        if (tomorrows.isNotEmpty()) {
            rows += AgendaRow.Head("내일")
            tomorrows.forEach { rows += AgendaRow.Item(it, false) }
        }
        return rows
    }
    var rows = build(todays)
    // 자리가 모자라면 이미 끝난 일정부터 뺀다. 남은 일정이 밀려나면 안 된다.
    if (rows.size > room) rows = build(todays.filterNot { isOver(it, now) }.ifEmpty { todays.takeLast(1) })
    val out = if (rows.size <= room) rows.toMutableList() else {
        val kept = rows.take((room - 1).coerceAtLeast(1)).toMutableList()
        // 제목 줄만 남고 그 아래가 잘리면 제목 줄도 뺀다
        if (kept.lastOrNull() is AgendaRow.Head) kept.removeAt(kept.size - 1)
        val hidden = rows.drop(kept.size).count { it is AgendaRow.Item }
        if (hidden > 0) kept += AgendaRow.Note("${hidden}건 더")
        kept
    }
    if (agenda.failed) out += AgendaRow.Note("일부 일정 갱신 안 됨")
    return out
}

/** 시각이 있는 오늘 일정이 이미 끝났는가. 끝나는 시각이 없으면 시작 시각으로 본다. */
internal fun isOver(line: AgendaLine, now: ZonedDateTime): Boolean = when {
    // 마감 시각이 지난 할 일은 끝난 것이 아니라 밀린 것이라 그대로 둔다
    line.task || line.day != now.toLocalDate() -> false
    line.time != null -> (line.end ?: line.day.atTime(line.time).atZone(now.zone)).isBefore(now)
    // 어제 시작해 오늘 새벽에 끝나는 일정
    else -> line.end != null && line.end.isBefore(now)
}

/** 왼쪽 칸에 쓰는 말. 전날부터 이어져 오늘 끝나는 일정은 끝나는 시각을 "~01:00" 으로 쓴다. */
internal fun agendaTag(line: AgendaLine, zone: ZoneId): String = when {
    line.time != null -> line.time.format(HM)
    line.task -> "할 일"
    line.end != null && line.end.withZoneSameInstant(zone).toLocalDate() == line.day -> "~" + line.end.withZoneSameInstant(zone).format(HM)
    else -> "종일"
}

private val AgendaRowHeight = 40.dp

/** [capacity] 가 없으면 주어진 높이에 들어가는 만큼 보여 준다. 있으면 내용만큼만 자리를 차지한다. */
@Composable
private fun AgendaBlock(agenda: Agenda, now: ZonedDateTime, capacity: Int?, modifier: Modifier, onSettings: () -> Unit) {
    if (capacity != null) {
        Column(modifier) { AgendaRows(agendaRows(agenda, now, capacity), now, onSettings) }
    } else {
        BoxWithConstraints(modifier) {
            val fits = (maxHeight / AgendaRowHeight).toInt().coerceAtLeast(1)
            Column { AgendaRows(agendaRows(agenda, now, fits), now, onSettings) }
        }
    }
}

@Composable
private fun AgendaRows(rows: List<AgendaRow>, now: ZonedDateTime, onSettings: () -> Unit) {
    val ink = LocalInk.current
    // 다음에 올 일정 하나만 굵게 해서 먼저 눈에 들어오게 한다
    val upcoming = rows.firstNotNullOfOrNull { (it as? AgendaRow.Item)?.takeIf { item -> item.today && item.line.time != null && !isOver(item.line, now) } }
    for (row in rows) when (row) {
        is AgendaRow.Head -> Box(Modifier.height(AgendaRowHeight), contentAlignment = Alignment.BottomStart) {
            T(row.text, Type.label, ink.dim, Modifier.padding(bottom = 6.dp))
        }
        is AgendaRow.Note -> Box(Modifier.height(AgendaRowHeight), contentAlignment = Alignment.CenterStart) { T(row.text, Type.meta, ink.dim) }
        AgendaRow.Setup -> Box(
            Modifier.clickable(role = Role.Button, onClickLabel = "설정 열기", onClick = onSettings).defaultMinSize(minHeight = 48.dp),
            contentAlignment = Alignment.CenterStart,
        ) { T("연결된 캘린더 없음", Type.meta, ink.dim) }
        is AgendaRow.Item -> {
            val line = row.line
            val over = row.today && isOver(line, now)
            val color = when {
                over -> ink.faint
                row.today -> ink.text
                else -> ink.dim
            }
            Row(Modifier.height(AgendaRowHeight), verticalAlignment = Alignment.CenterVertically) {
                T(agendaTag(line, now.zone), Type.row, color, Modifier.width(88.dp))
                T(line.title, if (row === upcoming) Type.row.copy(fontWeight = FontWeight.SemiBold) else Type.row, color, Modifier.weight(1f))
            }
        }
    }
}
