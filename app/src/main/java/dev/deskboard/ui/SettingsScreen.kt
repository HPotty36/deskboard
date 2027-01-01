package dev.deskboard.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.deskboard.DefaultFeeds
import dev.deskboard.Feed
import dev.deskboard.Settings
import dev.deskboard.Turn
import dev.deskboard.cleanPcUrl
import dev.deskboard.cleanSecretUrl
import dev.deskboard.data.Http
import dev.deskboard.data.parseIcs
import dev.deskboard.data.parsePc
import dev.deskboard.update.UpdatePart
import dev.deskboard.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

private val Warn = Color(0xFFFF8A7A)

/** 글자 칸에 적힌 그대로의 값. 저장할 때 [toSettings] 로 검사해서 바꾼다. */
internal data class Draft(
    val calendars: String,
    val tasks: String,
    val pc: String,
    val place: String,
    val lat: String,
    val lon: String,
    val feeds: String,
    val nightFrom: String,
    val nightTo: String,
)

internal fun draftOf(s: Settings) = Draft(
    calendars = s.calendarUrls.joinToString("\n"),
    tasks = s.taskUrl,
    pc = s.pcUrl,
    place = s.place,
    lat = s.lat.toString(),
    lon = s.lon.toString(),
    feeds = s.feeds.joinToString("\n") { "${it.label}|${it.url}" },
    nightFrom = s.nightFrom.toString(),
    nightTo = s.nightTo.toString(),
)

/** 잘못 적힌 칸과 그 까닭. 비어 있으면 저장할 수 있다. 열쇠는 칸 이름이다. */
internal fun problems(d: Draft, night: Boolean = true): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    val badLine = d.calendars.lines().indexOfFirst { it.isNotBlank() && cleanSecretUrl(it) == null }
    if (badLine >= 0) out["calendars"] = "${badLine + 1}번째 줄: https://로 시작하는 주소만 쓸 수 있습니다."
    if (d.tasks.isNotBlank() && cleanSecretUrl(d.tasks) == null) out["tasks"] = "https://나 webcal://로 시작하는 주소만 쓸 수 있습니다."
    val lat = d.lat.trim().toDoubleOrNull()
    val lon = d.lon.trim().toDoubleOrNull()
    if (lat == null || lat !in -90.0..90.0 || lon == null || lon !in -180.0..180.0) out["place"] = "위도는 \u221290~90, 경도는 \u2212180~180 사이 숫자여야 합니다."
    // 밤 모드를 끄면 시간 칸이 보이지 않으므로 검사하지 않는다
    if (night && listOf(d.nightFrom, d.nightTo).any { it.trim().toIntOrNull()?.let { h -> h in 0..23 } != true }) out["night"] = "0~23 사이 숫자여야 합니다."
    val badFeed = d.feeds.lines().indexOfFirst { it.isNotBlank() && parseFeed(it) == null }
    if (badFeed >= 0) out["feeds"] = "${badFeed + 1}번째 줄: '이름|https://주소' 형식이어야 합니다."
    return out
}

internal fun parseFeed(line: String): Feed? {
    val cut = line.indexOf('|')
    if (cut <= 0) return null
    val label = line.substring(0, cut).trim()
    val url = line.substring(cut + 1).trim()
    return if (label.isNotEmpty() && url.startsWith("https://", true)) Feed(label, url) else null
}

internal fun toSettings(d: Draft, base: Settings): Settings = base.copy(
    calendarUrls = d.calendars.lines().mapNotNull(::cleanSecretUrl),
    taskUrl = cleanSecretUrl(d.tasks).orEmpty(),
    pcUrl = cleanPcUrl(d.pc),
    place = d.place.trim(),
    lat = d.lat.trim().toDouble(),
    lon = d.lon.trim().toDouble(),
    feeds = d.feeds.lines().mapNotNull(::parseFeed),
    nightFrom = d.nightFrom.trim().toIntOrNull()?.takeIf { it in 0..23 } ?: base.nightFrom,
    nightTo = d.nightTo.trim().toIntOrNull()?.takeIf { it in 0..23 } ?: base.nightTo,
)

/** 적어 둔 캘린더 주소를 한 번씩 받아 본다. 돌려주는 글은 칸 아래에 그대로 보여 준다. */
internal suspend fun checkCalendars(raw: String): String = withContext(Dispatchers.IO) {
    val urls = raw.lines().filter { it.isNotBlank() }
    if (urls.isEmpty()) return@withContext "주소를 먼저 넣어 주세요."
    val zone = ZoneId.systemDefault()
    var total = 0
    urls.forEachIndexed { i, line ->
        val url = cleanSecretUrl(line) ?: return@withContext "${i + 1}번째 주소: https://로 시작해야 합니다."
        val events = runCatching { parseIcs(Http.get(url, 30_000, 48 * 1024 * 1024), zone) }.getOrNull()
            ?: return@withContext "${i + 1}번째 주소: 받지 못했거나 캘린더 주소가 아닙니다."
        total += events.size
    }
    "연결됨 · 일정 ${total}건"
}

internal suspend fun checkPc(raw: String): String = withContext(Dispatchers.IO) {
    val base = cleanPcUrl(raw)
    if (base.isEmpty()) return@withContext "주소를 먼저 넣어 주세요."
    val pc = runCatching { parsePc(Http.get("$base/status", 4_000)) }.getOrNull()
        ?: return@withContext "응답 없음 · PC가 켜져 있는지, 같은 공유기인지, 방화벽에서 8765 포트가 열렸는지 확인해 주세요."
    "연결됨" + (pc.gpu?.let { " · GPU $it%" } ?: "")
}

private fun clipboardText(context: Context): String =
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.primaryClip?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()

@Composable
fun SettingsScreen(
    initial: Settings,
    updater: Updater,
    installed: String,
    onSave: (Settings) -> Unit,
    onCancel: () -> Unit,
    onCheckUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
) {
    val start = draftOf(initial)
    var calendars by rememberSaveable { mutableStateOf(start.calendars) }
    var tasks by rememberSaveable { mutableStateOf(start.tasks) }
    var pc by rememberSaveable { mutableStateOf(start.pc) }
    var place by rememberSaveable { mutableStateOf(start.place) }
    var lat by rememberSaveable { mutableStateOf(start.lat) }
    var lon by rememberSaveable { mutableStateOf(start.lon) }
    var feeds by rememberSaveable { mutableStateOf(start.feeds) }
    var nightFrom by rememberSaveable { mutableStateOf(start.nightFrom) }
    var nightTo by rememberSaveable { mutableStateOf(start.nightTo) }
    var night by rememberSaveable { mutableStateOf(initial.night) }
    var soccer by rememberSaveable { mutableStateOf(initial.soccer) }
    var baseball by rememberSaveable { mutableStateOf(initial.baseball) }
    var nba by rememberSaveable { mutableStateOf(initial.nba) }
    var turn by rememberSaveable { mutableStateOf(initial.turn) }
    var brightness by rememberSaveable { mutableStateOf(initial.brightness) }
    var errors by rememberSaveable { mutableStateOf(emptyMap<String, String>()) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var calendarCheck by rememberSaveable { mutableStateOf("") }
    var taskCheck by rememberSaveable { mutableStateOf("") }
    var pcCheck by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val update by updater.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    fun draft() = Draft(calendars, tasks, pc, place, lat, lon, feeds, nightFrom, nightTo)
    val dirty = draft() != start || night != initial.night || soccer != initial.soccer || baseball != initial.baseball ||
        nba != initial.nba || turn != initial.turn || brightness != initial.brightness
    // 고친 것이 있으면 한 번 묻는다. 길게 붙여 넣은 주소를 실수로 날리지 않게 하려는 것이다.
    val leave: () -> Unit = { if (dirty && !leaving) leaving = true else onCancel() }
    BackHandler(onBack = leave)
    // 실수로 열린 채 두면 상황판이 설정 화면에 멈춰 있게 된다. 고친 것이 없고 3분 동안 손대지 않으면 돌아간다.
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(touches, dirty) {
        if (!dirty) {
            delay(3 * 60_000L)
            onCancel()
        }
    }

    CompositionLocalProvider(LocalInk provides DayInk) {
        val ink = LocalInk.current
        Column(
            Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime))
                .pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); touches++ } } },
        ) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
                    Spacer(Modifier.height(20.dp))
                    T("설정", Type.section, ink.text)

                    Section("일정")
                    Field("구글 캘린더 비공개 주소", calendars, { calendars = it }, lines = 2, keyboard = KeyboardType.Uri, error = errors["calendars"],
                        help = "구글 캘린더 웹 설정에서 캘린더를 고르고 'iCal 형식의 비공개 주소'를 복사해 붙여 넣습니다. 여러 개는 한 줄에 하나씩.",
                        onPaste = { clipboardText(context).takeIf { it.isNotEmpty() }?.let { calendars = if (calendars.isBlank()) it else calendars.trimEnd() + "\n" + it } })
                    CheckRow(calendarCheck) { calendarCheck = "확인 중"; scope.launch { calendarCheck = checkCalendars(calendars) } }
                    Field("TickTick 구독 주소", tasks, { tasks = it }, keyboard = KeyboardType.Uri, error = errors["tasks"],
                        help = "ticktick.com 설정의 '캘린더 구독'에서 만든 주소입니다.",
                        onPaste = { clipboardText(context).takeIf { it.isNotEmpty() }?.let { tasks = it } })
                    CheckRow(taskCheck) { taskCheck = "확인 중"; scope.launch { taskCheck = checkCalendars(tasks) } }
                    Help("이 주소를 아는 사람은 일정을 볼 수 있습니다. 주소는 이 폰에만 저장합니다.")

                    Section("PC")
                    Field("PC 주소", pc, { pc = it }, keyboard = KeyboardType.Uri, hint = "192.168.0.10",
                        help = "pc-agent를 켜 둔 PC의 IP 주소입니다. 비우면 PC 카드가 나오지 않습니다.")
                    CheckRow(pcCheck) { pcCheck = "확인 중"; scope.launch { pcCheck = checkPc(pc) } }

                    Section("날씨")
                    Field("지역 이름", place, { place = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.weight(1f)) { Field("위도", lat, { lat = it }, keyboard = KeyboardType.Decimal) }
                        Box(Modifier.weight(1f)) { Field("경도", lon, { lon = it }, keyboard = KeyboardType.Decimal) }
                    }
                    errors["place"]?.let { Help(it, Warn) }

                    Section("경기")
                    Toggle("축구", "레알 마드리드 경기와 프리미어리그 전 경기", soccer) { soccer = it }
                    Toggle("야구", "애틀랜타 브레이브스 경기", baseball) { baseball = it }
                    Toggle("NBA", "주말과 공휴일 오전 9시~오후 1시에 시작하는 경기", nba) { nba = it }

                    Section("뉴스")
                    Field("RSS 주소", feeds, { feeds = it }, lines = 4, keyboard = KeyboardType.Uri, error = errors["feeds"],
                        help = "한 줄에 '이름|주소' 형식으로 적습니다. 비우면 뉴스 카드가 나오지 않습니다.")
                    TextButton("기본 목록으로 되돌리기") { feeds = DefaultFeeds.joinToString("\n") { "${it.label}|${it.url}" } }

                    Section("화면")
                    Label("방향")
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Choice("자동", turn == Turn.Auto) { turn = Turn.Auto }
                        Choice("가로", turn == Turn.Wide) { turn = Turn.Wide }
                        Choice("세로", turn == Turn.Tall) { turn = Turn.Tall }
                    }
                    Spacer(Modifier.height(16.dp))
                    Label("낮 밝기")
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Choice("폰 설정대로", brightness == 0) { brightness = 0 }
                        Choice("40%", brightness == 40) { brightness = 40 }
                        Choice("70%", brightness == 70) { brightness = 70 }
                    }
                    Help("종일 켜 두는 화면이라 밝기를 낮춰 두면 화면이 덜 상합니다.")
                    Spacer(Modifier.height(8.dp))
                    Toggle("밤 모드", "화면을 어둡게 하고 글자를 붉게 바꿉니다. 뉴스는 쉽니다.", night) { night = it }
                    if (night) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.weight(1f)) { Field("시작 (시)", nightFrom, { nightFrom = it }, keyboard = KeyboardType.Number) }
                            Box(Modifier.weight(1f)) { Field("끝 (시)", nightTo, { nightTo = it }, keyboard = KeyboardType.Number) }
                        }
                        errors["night"]?.let { Help(it, Warn) }
                    }

                    Section("업데이트")
                    UpdatePart(installed, updater.enabled, update, onCheckUpdate, onInstallUpdate)
                    Spacer(Modifier.height(28.dp))
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val notice = when {
                    errors.isNotEmpty() -> "고칠 칸이 있습니다. 위에서 붉은 글을 확인해 주세요."
                    leaving -> "저장하지 않은 내용이 있습니다."
                    else -> ""
                }
                if (notice.isNotEmpty()) T(notice, Type.small, Warn, Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(bottom = 8.dp), maxLines = 2)
                Row(Modifier.widthIn(max = 560.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SolidButton(if (leaving) "버리고 나가기" else "취소", filled = false, Modifier.weight(1f), onClick = leave)
                    SolidButton("저장", filled = true, Modifier.weight(1f)) {
                        errors = problems(draft(), night)
                        if (errors.isEmpty()) {
                            onSave(toSettings(draft(), initial).copy(night = night, soccer = soccer, baseball = baseball, nba = nba, turn = turn, brightness = brightness))
                        }
                    }
                }
            }
        }
    }
}

/** 주소가 맞는지 저장하기 전에 한 번 받아 보는 줄. */
@Composable
private fun CheckRow(result: String, onCheck: () -> Unit) {
    val ink = LocalInk.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.padding(top = 8.dp).background(ink.field, RoundedCornerShape(Corner)).clickable(role = Role.Button, onClick = onCheck)
                .defaultMinSize(minHeight = 48.dp).padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) { T("연결 확인", Type.small, ink.text) }
        if (result.isNotEmpty()) {
            T(result.keepWords(), Type.small, if (result.startsWith("연결됨") || result == "확인 중") ink.dim else Warn, Modifier.weight(1f).padding(start = 14.dp), maxLines = 4)
        }
    }
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(32.dp))
    T(title, Type.button, LocalInk.current.text, Modifier.padding(bottom = 4.dp))
}

@Composable
private fun Label(text: String) = T(text, Type.small, LocalInk.current.dim, Modifier.padding(top = 4.dp))

@Composable
private fun Help(text: String, color: Color = LocalInk.current.dim) =
    T(text.keepWords(), Type.small, color, Modifier.padding(top = 6.dp), maxLines = 6)

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    lines: Int = 1,
    keyboard: KeyboardType = KeyboardType.Text,
    hint: String = "",
    help: String = "",
    error: String? = null,
    onPaste: (() -> Unit)? = null,
) {
    val ink = LocalInk.current
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(label, Type.small, ink.dim, Modifier.weight(1f))
            if (onPaste != null) {
                Box(
                    Modifier.clickable(role = Role.Button, onClickLabel = "$label 붙여넣기", onClick = onPaste).defaultMinSize(minWidth = 64.dp, minHeight = 48.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) { T("붙여넣기", Type.button, ink.text) }
            }
        }
        Box(
            Modifier.padding(top = if (onPaste == null) 6.dp else 0.dp).fillMaxWidth()
                .background(ink.field, RoundedCornerShape(Corner))
                .then(if (error != null) Modifier.border(1.dp, Warn, RoundedCornerShape(Corner)) else Modifier)
                .padding(horizontal = 14.dp, vertical = 13.dp),
        ) {
            if (value.isEmpty() && hint.isNotEmpty()) T(hint, Type.body, ink.faint)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
                textStyle = Type.body.copy(color = ink.text),
                cursorBrush = SolidColor(ink.text),
                singleLine = lines == 1,
                minLines = lines,
                maxLines = if (lines == 1) 1 else 8,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false),
            )
        }
        if (error != null) Help(error, Warn)
        if (help.isNotEmpty()) Help(help)
    }
}

@Composable
private fun Toggle(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val ink = LocalInk.current
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!on) }.defaultMinSize(minHeight = 56.dp).padding(vertical = 8.dp)
            .semantics(mergeDescendants = true) { stateDescription = if (on) "켜짐" else "꺼짐" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            T(title, Type.body, ink.text)
            T(detail.keepWords(), Type.small, ink.dim, maxLines = 2)
        }
        Spacer(Modifier.size(16.dp))
        Box(Modifier.size(width = 46.dp, height = 28.dp).background(if (on) ink.text else Color(0xFF3A3A3A), CircleShape)) {
            Box(Modifier.offset(x = if (on) 21.dp else 3.dp, y = 3.dp).size(22.dp).background(if (on) Color.Black else ink.dim, CircleShape))
        }
    }
}

@Composable
private fun Choice(text: String, selected: Boolean, onClick: () -> Unit) {
    val ink = LocalInk.current
    Box(
        Modifier
            .background(if (selected) ink.text else ink.field, RoundedCornerShape(Corner))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { stateDescription = if (selected) "선택됨" else "선택 안 됨" }
            .defaultMinSize(minWidth = 72.dp, minHeight = 48.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { T(text, Type.button, if (selected) Color.Black else ink.text) }
}

@Composable
private fun TextButton(text: String, onClick: () -> Unit) {
    val ink = LocalInk.current
    Box(Modifier.clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 48.dp), contentAlignment = Alignment.CenterStart) {
        T(text, Type.button, ink.text)
    }
}

@Composable
fun SolidButton(text: String, filled: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val ink = LocalInk.current
    val shape = RoundedCornerShape(Corner)
    Box(
        modifier
            .background(if (filled && enabled) ink.text else ink.field, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 50.dp)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { T(text, Type.button, if (!enabled) ink.faint else if (filled) Color.Black else ink.text) }
}
