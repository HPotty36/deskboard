package dev.deskboard.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.deskboard.Card
import dev.deskboard.data.Game
import dev.deskboard.data.Headline
import dev.deskboard.data.PcStatus
import dev.deskboard.data.Phase
import dev.deskboard.data.ago
import dev.deskboard.data.teamName
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val HM = DateTimeFormatter.ofPattern("HH:mm")

/** 오른쪽(세로에서는 아래) 칸. 누르면 다음 카드로 넘어가고, 길게 누르면 설정이 열린다. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CardArea(
    card: Card,
    games: List<Game>,
    pc: PcStatus?,
    news: List<Headline>,
    now: ZonedDateTime,
    /** 경기 카드가 몇 번째로 나오는 것인지. 목록이 길면 이 값에 따라 쪽을 넘긴다. */
    scoreTurn: Int,
    night: Boolean,
    modifier: Modifier,
    onNext: () -> Unit,
    onSettings: () -> Unit,
) {
    val quiet = remember { MutableInteractionSource() }
    Box(
        modifier.combinedClickable(
            interactionSource = quiet,
            indication = null,
            onClickLabel = "다음 카드",
            onLongClickLabel = "설정 열기",
            onLongClick = onSettings,
            onClick = onNext,
        ),
    ) {
        Crossfade(card, animationSpec = tween(400), label = "card") { shown ->
            when (shown) {
                Card.Scores -> ScoreCard(games, now, scoreTurn)
                Card.Pc -> if (pc != null) PcCard(pc)
                is Card.News -> news.getOrNull(shown.index)?.let { NewsCard(it, now) }
                // 밤에는 일부러 비워 둔다. 낮에 비었으면 받아 온 것이 없다는 뜻이라 까닭을 적는다.
                Card.Empty -> if (!night) T("받아 온 소식 없음 · 인터넷 연결 확인", Type.meta, LocalInk.current.dim)
            }
        }
    }
}

/** "오늘", "내일", "어제", 그 밖에는 "1월 3일". */
internal fun dayWord(game: Game, now: ZonedDateTime): String {
    val day = game.start.atZone(now.zone).toLocalDate()
    return when (day) {
        now.toLocalDate() -> "오늘"
        now.toLocalDate().plusDays(1) -> "내일"
        now.toLocalDate().minusDays(1) -> "어제"
        else -> "${day.monthValue}월 ${day.dayOfMonth}일"
    }
}

private fun clockOf(game: Game, now: ZonedDateTime): String = game.start.atZone(now.zone).format(HM)

@Composable
private fun ScoreCard(games: List<Game>, now: ZonedDateTime, turn: Int) {
    if (games.isEmpty()) return
    if (games.size == 1) SingleGame(games[0], now) else GameList(games, now, turn)
}

/** 한 경기만 있을 때. 방송 점수판처럼 팀을 두 줄로 쌓고 점수를 오른쪽에 크게 둔다. 시작 전에는 점수 자리에 시작 시각이 온다. */
@Composable
private fun SingleGame(game: Game, now: ZonedDateTime) {
    val ink = LocalInk.current
    val first = if (game.league.awayFirst) game.away to game.awayScore else game.home to game.homeScore
    val second = if (game.league.awayFirst) game.home to game.homeScore else game.away to game.awayScore
    val described = "${game.league.label} ${teamName(first.first)} ${first.second ?: ""} ${teamName(second.first)} ${second.second ?: ""} " +
        if (game.phase == Phase.Pre) "${dayWord(game, now)} ${clockOf(game, now)}" else game.note
    Column(Modifier.fillMaxSize().semantics(mergeDescendants = true) { contentDescription = described }) {
        TableHead("MATCH", "", game.league.short)
        Spacer(Modifier.height(6.dp))
        if (first.second == null || second.second == null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T(teamName(first.first), Type.team, ink.text, Modifier.height(52.dp))
                    T(teamName(second.first), Type.team, ink.text, Modifier.height(52.dp))
                }
                Column(horizontalAlignment = Alignment.End) {
                    T(listOf(if (game.phase == Phase.Pre) dayWord(game, now) else "", game.note).filter { it.isNotEmpty() }.joinToString(" · "), Type.label, ink.dim)
                    T(clockOf(game, now), Type.kickoff, ink.text)
                }
            }
        } else {
            for ((side, other) in listOf(first to second, second to first)) {
                val behind = game.phase == Phase.Post && side.second!! < other.second!!
                Row(Modifier.fillMaxWidth().height(76.dp), verticalAlignment = Alignment.CenterVertically) {
                    T(teamName(side.first), Type.team, if (behind) ink.dim else ink.text, Modifier.weight(1f))
                    T(side.second.toString(), Type.score, if (behind) ink.dim else ink.text)
                }
            }
            T(game.note, Type.lead, if (game.phase == Phase.Live) ink.live else ink.dim, Modifier.padding(top = 4.dp))
        }
    }
}

/** 날짜와 리그가 바뀔 때마다 작은 제목을 끼워 넣는다. 줄마다 "내일"과 리그 이름을 되풀이하지 않으려는 것이다. */
internal fun groupTitle(game: Game, now: ZonedDateTime): String = "${dayWord(game, now)} · ${game.league.short}"

/** 표 왼쪽 칸에 쓰는 말. 시작 전에는 시작 시각, 진행 중에는 진행 시간, 끝났으면 '종료'. */
internal fun statusCell(game: Game, now: ZonedDateTime): String = when (game.phase) {
    Phase.Pre -> clockOf(game, now)
    else -> game.note.ifEmpty { if (game.phase == Phase.Live) "LIVE" else "종료" }
}

/** 표 가운데 칸. 점수가 있으면 두 팀 사이에 넣고, 없으면 줄표로 잇는다. */
internal fun matchCell(game: Game): String {
    val a = if (game.league.awayFirst) game.away to game.awayScore else game.home to game.homeScore
    val b = if (game.league.awayFirst) game.home to game.homeScore else game.away to game.awayScore
    return if (a.second != null && b.second != null) "${teamName(a.first)} ${a.second} : ${b.second} ${teamName(b.first)}"
    else "${teamName(a.first)} \u2014 ${teamName(b.first)}"
}

/**
 * 여러 경기가 있을 때. 출발 안내판처럼 한 경기가 한 줄이다: 왼쪽에 시작 시각이나 진행 시간, 가운데에 두 팀과 점수,
 * 오른쪽 끝에 리그. 한 쪽에는 같은 날 경기만 올리고 그 날을 칸 이름 줄에 적는다. 진행 중인 경기가 위로 온다.
 */
@Composable
private fun GameList(games: List<Game>, now: ZonedDateTime, turn: Int) {
    val ink = LocalInk.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val rowHeight = 44.dp
        // 같은 날끼리 모은다. 묶음의 순서는 처음 나온 순서를 따른다.
        val ordered = games.groupBy { dayWord(it, now) }.values.flatten()
        val perPage = ((maxHeight - TableHeadHeight) / rowHeight).toInt().coerceAtLeast(1)
        val pages = gamePages(ordered.map { dayWord(it, now) }, perPage).map { (from, to) -> ordered.subList(from, to) }
        val page = Math.floorMod(turn, pages.size.coerceAtLeast(1))
        val shown = pages.getOrNull(page).orEmpty()
        Column(Modifier.fillMaxSize()) {
            // 쪽이 여럿이면 리그 칸 이름 대신 쪽 번호를 적는다. 리그는 줄마다 적혀 있어 칸 이름이 없어도 읽힌다.
            TableHead("TIME", shown.firstOrNull()?.let { "MATCH \u00B7 ${dayWord(it, now)}" } ?: "MATCH", if (pages.size > 1) "${page + 1}/${pages.size}" else "LG")
            shown.forEachIndexed { index, game ->
                val status = statusCell(game, now)
                val match = matchCell(game)
                Row(
                    Modifier.fillMaxWidth().height(rowHeight).background(if (index % 2 == 0) ink.stripe else Color.Transparent)
                        .padding(horizontal = CellPad).semantics(mergeDescendants = true) {
                            contentDescription = "${game.league.label} $match $status"
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    T(
                        status,
                        // 진행 시간(67')과 시작 시각은 고정폭으로, '종료' 같은 한글은 본문 글꼴로 쓴다
                        if (status.all { it.code < 128 }) Type.time else Type.cell,
                        when (game.phase) { Phase.Live -> ink.live; Phase.Post -> ink.dim; else -> ink.text },
                        Modifier.width(TimeColumn),
                    )
                    T(match, Type.cell, if (game.phase == Phase.Post) ink.dim else ink.text, Modifier.weight(1f))
                    T(game.league.short, Type.code, ink.dim, Modifier.padding(start = 8.dp), align = TextAlign.End)
                }
            }
        }
    }
}

/**
 * 경기 목록을 쪽으로 나눈다. [days] 는 경기마다의 날짜 말("오늘", "내일")이고, 한 쪽에는 같은 날 경기만 [perPage] 줄까지 올린다.
 * 돌려주는 것은 쪽마다의 시작과 끝(끝은 포함하지 않음).
 */
internal fun gamePages(days: List<String>, perPage: Int): List<Pair<Int, Int>> {
    val pages = ArrayList<Pair<Int, Int>>()
    var from = 0
    while (from < days.size) {
        var to = from + 1
        while (to < days.size && to - from < perPage && days[to] == days[from]) to++
        pages += from to to
        from = to
    }
    return pages
}

/** 큰 숫자 넷. 작업이 돌고 있을 때만 맨 위에 한 줄이 붙는다. */
@Composable
private fun PcCard(pc: PcStatus) {
    val ink = LocalInk.current
    val waiting = pc.comfyPending ?: 0
    val lead = when {
        pc.working -> "ComfyUI 작업 중" + if (waiting > 0) " · 대기 ${waiting}건" else ""
        pc.comfyRunning != null -> "ComfyUI 작업 없음"
        else -> "PC"
    }
    val cells = listOfNotNull(
        pc.gpu?.let { "GPU" to "$it%" },
        if (pc.vramUsed != null && pc.vramTotal != null && pc.vramTotal > 0) "VRAM" to "${gb(pc.vramUsed)} / ${pc.vramTotal.roundToInt()} GB" else null,
        pc.cpu?.let { "CPU" to "$it%" },
        if (pc.ramUsed != null && pc.ramTotal != null && pc.ramTotal > 0) "RAM" to "${gb(pc.ramUsed)} / ${pc.ramTotal.roundToInt()} GB" else null,
    )
    Column(Modifier.fillMaxSize()) {
        TableHead("PC", "")
        T(lead, if (pc.working) Type.lead else Type.label, if (pc.working) ink.live else ink.dim, Modifier.padding(horizontal = CellPad))
        Spacer(Modifier.height(if (pc.working) 14.dp else 8.dp))
        for (pair in cells.chunked(2)) {
            Row(Modifier.fillMaxWidth().padding(start = CellPad, end = CellPad, bottom = 18.dp)) {
                for ((label, value) in pair) {
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "$label $value" }) {
                        T(label, Type.tag, ink.dim)
                        T(value, Type.value, ink.text)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

internal fun gb(value: Double): String = String.format(java.util.Locale.US, "%.1f", value)

/** 제목이 주인공이 아니라 곁들임이라 굵게 쓰지 않는다. 출처와 시각은 칸 맨 아래에 붙인다. */
@Composable
private fun NewsCard(item: Headline, now: ZonedDateTime) {
    val ink = LocalInk.current
    Column(Modifier.fillMaxSize()) {
        TableHead("NEWS", "")
        T(if (item.section.isEmpty()) "뉴스" else "뉴스 · ${item.section}", Type.label, ink.dim, Modifier.padding(horizontal = CellPad))
        Spacer(Modifier.height(8.dp))
        T(item.title.keepWords(), Type.headline, ink.text, Modifier.padding(horizontal = CellPad), maxLines = 3)
        val foot = listOf(item.source, ago(item.at, now.toInstant())).filter { it.isNotEmpty() }.joinToString(" · ")
        if (foot.isNotEmpty()) T(foot, Type.label, ink.dim, Modifier.padding(start = CellPad, end = CellPad, top = 10.dp))
    }
}
