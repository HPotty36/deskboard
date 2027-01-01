package dev.deskboard.data

import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.xml.parsers.DocumentBuilderFactory

data class Headline(val section: String, val title: String, val source: String, val at: Instant?)

/** RSS 의 item 을 읽는다. 구글 뉴스처럼 제목 끝에 " - 언론사" 가 붙어 있으면 떼어 [Headline.source] 로 옮긴다. */
fun parseRss(section: String, text: String): List<Headline> {
    // 피드에는 DOCTYPE 이 필요 없다. 있으면 엔티티를 부풀리는 공격일 수 있어 읽지 않는다.
    if (text.contains("<!DOCTYPE", ignoreCase = true)) throw IllegalArgumentException("DOCTYPE 이 있는 피드는 읽지 않는다")
    val factory = DocumentBuilderFactory.newInstance()
    runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
    runCatching { factory.isExpandEntityReferences = false }
    val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(text.trimStart('\uFEFF', ' ', '\n', '\r'))))
    val items = doc.getElementsByTagName("item")
    val out = ArrayList<Headline>()
    for (i in 0 until items.length) {
        val item = items.item(i) as? Element ?: continue
        fun child(tag: String) = item.getElementsByTagName(tag).item(0)?.textContent?.trim().orEmpty()
        val raw = child("title").replace(Regex("\\s+"), " ")
        if (raw.isEmpty()) continue
        var source = child("source")
        var title = raw
        val cut = raw.lastIndexOf(" - ")
        if (cut > 0 && (source.isEmpty() || raw.endsWith(" - $source"))) {
            if (source.isEmpty()) source = raw.substring(cut + 3)
            title = raw.substring(0, cut)
        }
        val at = runCatching { ZonedDateTime.parse(child("pubDate"), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant() }.getOrNull()
        out += Headline(section, title.trim(), source.trim(), at)
    }
    return out
}

/** 피드마다 앞에서 [perFeed] 개씩, 하루가 지난 것은 빼고, 피드를 번갈아 섞는다. 같은 제목은 한 번만. */
fun mixHeadlines(feeds: List<List<Headline>>, now: Instant, perFeed: Int = 4): List<Headline> {
    val fresh = feeds.map { list -> list.filter { it.at == null || Duration.between(it.at, now).toHours() < 24 }.take(perFeed) }
    val out = ArrayList<Headline>()
    val seen = HashSet<String>()
    for (i in 0 until perFeed) for (list in fresh) list.getOrNull(i)?.let { if (seen.add(it.title)) out += it }
    return out
}

/** "방금", "12분 전", "3시간 전". */
fun ago(at: Instant?, now: Instant): String {
    if (at == null) return ""
    val minutes = Duration.between(at, now).toMinutes()
    return when {
        minutes < 2 -> "방금"
        minutes < 60 -> "${minutes}분 전"
        minutes < 24 * 60 -> "${minutes / 60}시간 전"
        else -> "${minutes / (24 * 60)}일 전"
    }
}
