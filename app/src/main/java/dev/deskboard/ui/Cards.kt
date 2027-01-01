package dev.deskboard.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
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
        T(game.league.label, Type.label, ink.dim)
        Spacer(Modifier.height(8.dp))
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

private sealed interface ListRow {
    data class Head(val text: String) : ListRow
    data class Match(val game: Game) : ListRow
}

/** 날짜와 리그가 바뀔 때마다 작은 제목을 끼워 넣는다. 줄마다 "내일"과 리그 이름을 되풀이하지 않으려는 것이다. */
internal fun groupTitle(game: Game, now: ZonedDateTime): String = "${dayWord(game, now)} · ${game.league.short}"

/**
 * 여러 경기가 있을 때. 일정표처럼 칸을 맞춘다: 왼쪽에 진행 시간이나 '종료', 가운데에 점수(시작 전에는 시작 시각),
 * 그 양옆에 두 팀. 진행 중인 경기가 위로 온다.
 */
@Composable
private fun GameList(games: List<Game>, now: ZonedDateTime, turn: Int) {
    val ink = LocalInk.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val rowHeight = 44.dp
        val headHeight = 38.dp
        val small = maxWidth < 380.dp
        val style = Type.row.copy(fontSize = if (small) 20.sp else 22.sp)
        // 같은 날 같은 리그끼리 모은다. 묶음의 순서는 처음 나온 순서를 따른다.
        val ordered = games.groupBy { groupTitle(it, now) }.values.flatten()
        // 한 번에 다 안 들어가면 쪽으로 나눈다. 쪽마다 맨 아래 한 줄은 쪽 번호에 쓴다.
        val pages = ArrayList<List<Game>>()
        var from = 0
        while (from < ordered.size) {
            var used = 0.dp
            var count = 0
            var title = ""
            val limit = maxHeight - headHeight
            while (from + count < ordered.size) {
                val t = groupTitle(ordered[from + count], now)
                val needs = rowHeight + if (t != title) headHeight else 0.dp
                if (used + needs > limit && count > 0) break
                used += needs
                title = t
                count++
            }
            pages += ordered.subList(from, from + count)
            from += count
        }
        val page = Math.floorMod(turn, pages.size.coerceAtLeast(1))
        val rows = ArrayList<ListRow>()
        var lastTitle = ""
        for (game in pages.getOrNull(page).orEmpty()) {
            val title = groupTitle(game, now)
            if (title != lastTitle) { rows += ListRow.Head(title); lastTitle = title }
            rows += ListRow.Match(game)
        }
        Column(Modifier.fillMaxSize()) {
            for (row in rows) when (row) {
                is ListRow.Head -> Box(Modifier.height(headHeight), contentAlignment = Alignment.BottomStart) {
                    T(row.text, Type.label, ink.dim, Modifier.padding(bottom = 4.dp))
                }
                is ListRow.Match -> {
                    val game = row.game
                    val a = if (game.league.awayFirst) game.away to game.awayScore else game.home to game.homeScore
                    val b = if (game.league.awayFirst) game.home to game.homeScore else game.away to game.awayScore
                    val played = a.second != null && b.second != null
                    val middle = if (played) "${a.second} : ${b.second}" else if (game.phase == Phase.Pre) clockOf(game, now) else "-"
                    val status = game.note
                    Row(
                        Modifier.fillMaxWidth().height(rowHeight).semantics(mergeDescendants = true) {
                            contentDescription = "${game.league.label} ${teamName(a.first)} $middle ${teamName(b.first)} $status"
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        T(teamName(a.first), style, ink.text, Modifier.weight(1f), align = TextAlign.End)
                        T(
                            middle,
                            if (played) style.copy(fontWeight = FontWeight.SemiBold) else style,
                            if (played) ink.text else ink.dim,
                            Modifier.width(if (small) 82.dp else 92.dp),
                            align = TextAlign.Center,
                        )
                        T(teamName(b.first), style, ink.text, Modifier.weight(1f))
                        T(status, Type.label, if (game.phase == Phase.Live) ink.live else ink.dim, Modifier.width(if (small) 58.dp else 70.dp), align = TextAlign.End)
                    }
                }
            }
            if (pages.size > 1) {
                Box(Modifier.height(headHeight), contentAlignment = Alignment.CenterStart) { T("${page + 1} / ${pages.size}", Type.label, ink.dim) }
            }
        }
    }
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
        T(lead, if (pc.working) Type.lead else Type.label, if (pc.working) ink.live else ink.dim)
        Spacer(Modifier.height(if (pc.working) 14.dp else 8.dp))
        for (pair in cells.chunked(2)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 18.dp)) {
                for ((label, value) in pair) {
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "$label $value" }) {
                        T(label, Type.label, ink.dim)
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
        T(if (item.section.isEmpty()) "뉴스" else "뉴스 · ${item.section}", Type.label, ink.dim)
        Spacer(Modifier.height(8.dp))
        T(item.title.keepWords(), Type.headline, ink.text, maxLines = 3)
        val foot = listOf(item.source, ago(item.at, now.toInstant())).filter { it.isNotEmpty() }.joinToString(" · ")
        if (foot.isNotEmpty()) T(foot, Type.label, ink.dim, Modifier.padding(top = 10.dp))
    }
}
