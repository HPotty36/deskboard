package dev.deskboard.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.deskboard.R

/** 바탕은 늘 완전한 검정이다. 밤에는 눈이 덜 부시게 붉은 글자로 바꾼다. */
data class Ink(
    val text: Color,
    /** 하루 종일 같은 자리에 켜져 있는 시계는 글자보다 조금 어둡게 둔다. */
    val clock: Color,
    val dim: Color,
    val faint: Color,
    val live: Color,
    val field: Color,
)

val DayInk = Ink(
    text = Color(0xFFEDEDED),
    clock = Color(0xFFD2D2D2),
    dim = Color(0xFFA3A3A3),
    faint = Color(0xFF7A7A7A),
    live = Color(0xFF62D98B),
    field = Color(0xFF161616),
)

/** 어둡게 하는 일은 화면 밝기가 맡는다. 색은 또렷한 빨강 두 단계만 쓴다. */
val NightInk = Ink(
    text = Color(0xFFE63B24),
    clock = Color(0xFFE63B24),
    dim = Color(0xFFB02E1B),
    faint = Color(0xFFB02E1B),
    live = Color(0xFFE63B24),
    field = Color(0xFF160705),
)

val LocalInk = staticCompositionLocalOf { DayInk }

/** 모서리는 한 가지 값만 쓴다. */
val Corner = 8.dp

val Pretendard = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_semibold, FontWeight.SemiBold),
    Font(R.font.pretendard_bold, FontWeight.Bold),
)

/** 상황판 글자는 팔 길이보다 먼 데서 읽으므로 18sp 밑으로 내려가지 않는다. 설정 화면은 손에 들고 보므로 작게 쓴다. */
object Type {
    private val base = TextStyle(fontFamily = Pretendard, fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum")

    /** 크기는 화면에 맞춰 부르는 쪽에서 정한다. */
    val clock = base.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.03).em, lineHeight = 1.em)
    val date = base.copy(fontSize = 26.sp, lineHeight = 34.sp)
    val meta = base.copy(fontSize = 20.sp, lineHeight = 28.sp)
    val label = base.copy(fontSize = 18.sp, lineHeight = 24.sp)
    val row = base.copy(fontSize = 24.sp, lineHeight = 32.sp)
    val team = base.copy(fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold)
    val score = base.copy(fontSize = 64.sp, lineHeight = 68.sp, fontWeight = FontWeight.SemiBold)
    val kickoff = base.copy(fontSize = 44.sp, lineHeight = 50.sp, fontWeight = FontWeight.SemiBold)
    val headline = base.copy(fontSize = 26.sp, lineHeight = 37.sp)
    val lead = base.copy(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
    val value = base.copy(fontSize = 29.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold)

    val body = base.copy(fontSize = 16.sp, lineHeight = 24.sp)
    val small = base.copy(fontSize = 14.sp, lineHeight = 20.sp)
    val button = base.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val section = base.copy(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
}

/** 한글이 낱말 가운데에서 끊기지 않게, 낱말 안의 글자 사이를 붙여 둔다. 아주 긴 낱말은 그대로 둔다. */
fun String.keepWords(): String = split(' ').joinToString(" ") { word ->
    if (word.length > 12 || word.any { it.isSurrogate() }) word else word.toList().joinToString("\u2060")
}

/** 넘치면 말줄임표로 끝나는 글자. */
@Composable
fun T(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    align: TextAlign = TextAlign.Start,
) = BasicText(text, modifier, style.copy(color = color, textAlign = align), overflow = TextOverflow.Ellipsis, maxLines = maxLines)
