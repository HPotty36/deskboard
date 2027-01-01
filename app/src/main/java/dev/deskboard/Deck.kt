package dev.deskboard

/** 오른쪽 칸에 한 번에 하나씩 올라오는 것. */
sealed interface Card {
    data object Scores : Card
    data object Pc : Card
    data class News(val index: Int) : Card
    data object Empty : Card
}

/** PC 값이 이보다 오래되면 꺼진 것으로 본다. */
const val PC_FRESH_MS = 30_000L

/**
 * [step] 번째에 보여 줄 카드. 경기, PC, 뉴스 두 건 순으로 돈다. 없는 것은 건너뛴다.
 * 뉴스는 돌 때마다 다음 기사로 넘어간다.
 */
fun cardAt(step: Int, hasScores: Boolean, hasPc: Boolean, newsCount: Int): Card {
    val newsSlots = if (newsCount <= 0) 0 else if (hasScores || hasPc) minOf(2, newsCount) else 1
    val slots = ArrayList<Int>() // 0 경기, 1 PC, 2 뉴스
    if (hasScores) slots += 0
    if (hasPc) slots += 1
    repeat(newsSlots) { slots += 2 }
    if (slots.isEmpty()) return Card.Empty
    val at = Math.floorMod(step, slots.size)
    return when (slots[at]) {
        0 -> Card.Scores
        1 -> Card.Pc
        else -> {
            val round = Math.floorDiv(step, slots.size)
            val ordinal = slots.subList(0, at).count { it == 2 }
            Card.News(Math.floorMod(round * newsSlots + ordinal, newsCount))
        }
    }
}

/** 카드가 머무는 시간. 진행 중인 경기와 돌고 있는 작업은 오래 둔다. */
fun dwellMs(card: Card, live: Boolean, working: Boolean): Long = when (card) {
    Card.Scores -> if (live) 30_000 else 12_000
    Card.Pc -> if (working) 20_000 else 8_000
    is Card.News -> 14_000
    Card.Empty -> 30_000
}
