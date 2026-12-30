package com.jungdo.attend.kiosk

import android.app.Activity
import android.content.Context
import android.speech.tts.TextToSpeech
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.graphicsLayer
import com.jungdo.attend.data.PopupLayout
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jungdo.attend.ui.CharSizeBar
import com.jungdo.attend.ui.rememberCharScale
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.jungdo.attend.data.AttendEvent
import com.jungdo.attend.data.AwardResult
import com.jungdo.attend.data.Rank
import com.jungdo.attend.data.UiSize
import com.jungdo.attend.data.rememberCustomHolidays
import com.jungdo.attend.ui.AwardRow
import com.jungdo.attend.ui.CollectionDialog
import com.jungdo.attend.ui.DressRow
import com.jungdo.attend.ui.GiftRow
import com.jungdo.attend.ui.GoldRow
import com.jungdo.attend.ui.LootRow
import com.jungdo.attend.ui.PrizeRow
import com.jungdo.attend.ui.MyCharacter
import com.jungdo.attend.ui.MyCharacterStage
import com.jungdo.attend.ui.NamePlate
import com.jungdo.attend.ui.RankHeader
import com.jungdo.attend.ui.RankImage
import com.jungdo.attend.data.DojangInfo
import com.jungdo.attend.data.EventType
import com.jungdo.attend.data.Prefs
import com.jungdo.attend.data.Repo
import com.jungdo.attend.data.Student
import com.jungdo.attend.data.rememberDeviceStatus
import com.jungdo.attend.data.rememberEventsOfDay
import com.jungdo.attend.data.rememberNow
import com.jungdo.attend.data.rememberStudents
import com.jungdo.attend.data.rememberStaffDay
import com.jungdo.attend.ui.BadRed
import com.jungdo.attend.ui.InBlue
import com.jungdo.attend.ui.Muted
import com.jungdo.attend.ui.Navy
import com.jungdo.attend.ui.OkGreen
import com.jungdo.attend.ui.OutOrange
import com.jungdo.attend.ui.PageBg
import com.jungdo.attend.ui.Pill
import com.jungdo.attend.ui.isOnline
import com.jungdo.attend.ui.game.GameButton
import com.jungdo.attend.ui.game.GamePanel
import com.jungdo.attend.ui.game.LocalGameTheme
import com.jungdo.attend.ui.game.gameNumFont
import com.jungdo.attend.ui.game.GamePill
import com.jungdo.attend.ui.game.GameTextButton
import com.jungdo.attend.ui.game.gameMuted
import com.jungdo.attend.ui.game.gamePageBackground
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import com.jungdo.attend.ui.game.PixelText
import com.jungdo.attend.ui.game.PixelIcon

/** 이름 첫 글자의 초성 (쌍자음은 기본 자음으로) */
private val CHO = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
fun choOf(c: Char): Char {
    if (c !in '가'..'힣') return c
    return when (val ch = CHO[(c - '가') / 588]) {
        'ㄲ' -> 'ㄱ'; 'ㄸ' -> 'ㄷ'; 'ㅃ' -> 'ㅂ'; 'ㅆ' -> 'ㅅ'; 'ㅉ' -> 'ㅈ'
        else -> ch
    }
}
private val CHO_FILTERS = "ㄱㄴㄷㄹㅁㅂㅅㅇㅈㅊㅋㅌㅍㅎ".toList()

/**
 * 기기 A: 출석 단말기 화면
 *  - 이름 터치 → [등원]/[하원] → Firestore 에 신호 저장 → 기기 B 가 문자 발송
 *  - 앱 제목을 길게 누르면 관리자 비밀번호 → 원생 관리
 *  - preview=true: 관장님 폰(기기 B)에서 단말기 화면을 그대로 보는 미리보기. 출결 기록·보상·연결 신호·화면 잠금·관리자 진입을 전부 막아서 눌러도 아무것도 저장되지 않음
 */
@Composable
fun KioskScreen(onReset: () -> Unit, preview: Boolean = false) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val now by rememberNow(10_000)
    val day = Repo.dayOf(now)                    // 자정이 지나면 자동으로 다음 날로
    val allStudents by rememberStudents()
    val holidaysNow by rememberCustomHolidays()   // 수업 없는 날 계산(연속 출석)에 쓰는 휴관일 목록
    // 재원생만 (휴관·퇴관은 출석체크 화면에 안 나옴)
    // 12/3: 관장님(유종호)도 시험용으로 출결돼요 · 번호는 늘 0714
    val students = remember(allStudents) { allStudents.filter { it.isActive || (it.isStaff && it.status == com.jungdo.attend.data.StudentStatus.ACTIVE) }
        .map { if (it.name.trim() == "유종호" && it.attendNo != "0714") it.copy(attendNo = "0714") else it } }
    // 정도 카드(웹) 번호 찾기용 명단: 앱을 켤 때 한 번 카드 서버에 적어 둬요
    LaunchedEffect(students.size) { if (!preview && students.isNotEmpty()) students.forEach { com.jungdo.attend.data.PokeGift.arcWeb(it) } }
    val events by rememberEventsOfDay(day)
    val server by rememberDeviceStatus("server")
    val latest = remember(events) { events.sortedBy { it.clientTime }.associateBy { it.studentId } }

    var selected by remember { mutableStateOf<Student?>(null) }
    var dup by remember { mutableStateOf<Pair<Student, String>?>(null) }
    var done by remember { mutableStateOf<Pair<String, String>?>(null) }
    var doneAwards by remember { mutableStateOf<List<AwardResult>>(emptyList()) }
    var doneStudents by remember { mutableStateOf<List<Student>>(emptyList()) }   // 완료 화면에 캐릭터를 보여 줄 원생들
    var collectionId by remember { mutableStateOf<String?>(null) }   // 보관함을 열어 본 원생
    var roomId by remember { mutableStateOf<String?>(null) }   // 마이룸을 연 원생
    var collectionTab by remember { mutableStateOf(0) }              // 보관함을 열 때 처음 보여줄 탭 (0 보석 · 1 플레이트 · 2 옷 뽑기 · 3 드레스룸 · 6 정도 카드팩)
    var touchTick by remember { mutableStateOf(0) }                  // 캐릭터를 조작할 때마다 올라감 (자동 닫힘 시간 다시 시작)
    var showPin by remember { mutableStateOf(false) }
    var showAdmin by remember { mutableStateOf(false) }
    var adjustMode by remember { mutableStateOf(false) }          // 관리자: 출결 팝업을 직접 보면서 크기·위치 조절 중 (출결은 기록 안 됨)
    var draft by remember { mutableStateOf<PopupLayout?>(null) }   // 조절 중인 값 (저장 전). null 이면 저장된 값 그대로
    val adjusting = preview || adjustMode
    var panelTop by remember { mutableStateOf(false) }             // 조절 패널을 위에 둘지 (아래 버튼을 가리면 위로 옮김)
    LaunchedEffect(selected) { if (selected == null) { adjustMode = false; draft = null } }
    var padChoices by remember { mutableStateOf<List<Student>?>(null) }
    var typedNo by remember { mutableStateOf("") }
    var giftAward by remember { mutableStateOf<AwardResult?>(null) }   // 출결번호를 누르자마자 받은 관장님 선물   // 마지막으로 입력한 번호 (어느 학부모 번호로 눌렀는지 알아내려고)
    val tts by rememberTts(ctx)
    val theme = LocalGameTheme.current

    if (!preview) KeepScreenOnFullScreen(ctx as? Activity)
    BackHandler(enabled = !showAdmin && !preview) { /* 아이들이 뒤로가기로 나가지 못하게 */ }

    // 12/29 전신사진: 찍지 않을 아이 목록을 지켜보고, 하루 한 번 오래된 사진을 지움
    DisposableEffect(Unit) { val r = if (preview) null else com.jungdo.attend.data.BodyShot.startSync(ctx); onDispose { r?.remove() } }
    LaunchedEffect(day) { if (!preview) runCatching { com.jungdo.attend.data.BodyShot.cleanup() } }

    // 1분마다 "키오스크 살아있음" 신호 → 관장님 폰에서 연결 상태 확인
    LaunchedEffect(Unit) {
        if (preview) return@LaunchedEffect   // 미리보기는 "키오스크 연결됨" 신호를 보내면 안 됨
        while (true) {
            runCatching { Repo.heartbeat("kiosk") }
            delay(60_000)
        }
    }
    LaunchedEffect(done) { if (done != null && prefs.bodyShotOn && done?.second == EventType.IN) {
        // 12/30 등원 카메라를 쓰면 줄이 길어져서 완료 화면을 짧게 (레벨 업 움직임이 약 2초라 그보다는 길게)
        delay(if (doneAwards.any { it.prize != null || it.giftPrizes.isNotEmpty() }) 7_000 else if (doneAwards.any { it.gemId != null || it.plateId != null || it.dressKey != null || it.hasGift }) 4_000 else 2_500); done = null
    } else if (done != null) { delay(if (doneAwards.any { it.prize != null || it.giftPrizes.isNotEmpty() }) 10_000 else if (doneAwards.any { it.gemId != null || it.plateId != null || it.dressKey != null || it.hasGift }) 7_000 else 3_500); done = null } }

    if (showAdmin) {
        AdminScreen(
            students = allStudents, todayEvents = events, onClose = { showAdmin = false }, onReset = onReset,
            onAdjustPopup = { students.firstOrNull()?.let { st -> showAdmin = false; draft = null; adjustMode = true; selected = st } },
        )
        return
    }

    var withSibs by remember { mutableStateOf(setOf<String>()) }

    // 12/22 지도진 출근 · 퇴근: 출결번호를 누르면 아이들 창 대신 출근/퇴근 창 (레벨 · 캐릭터 · 보상 · 문자 없음)
    // 관장님(유종호 0714)은 시험용이라 지금처럼 아이 창으로
    var staffSel by remember { mutableStateOf<Student?>(null) }
    var staffDone by remember { mutableStateOf<Triple<String, String, Long>?>(null) }
    fun clocksIn(st: Student) = st.isStaff && st.name.trim() != "유종호"
    // 관장님(0714)은 시험용 아이 창과 출근 · 퇴근을 둘 다: 번호를 누르면 왼쪽 수련생 · 오른쪽 출근 퇴근
    fun isBoss(st: Student) = st.name.trim() == "유종호"
    // 12/22 화면 위 [수련생 | 지도진]: 지도진을 고르면 번호가 지도진끼리만 맞춰져요 (아이와 번호가 같아도 헷갈리지 않게)
    // 지도진 칸은 30초 동안 아무것도 안 누르면 수련생으로 돌아가요
    var staffMode by remember { mutableStateOf(false) }
    var staffModeTick by remember { mutableStateOf(0) }
    LaunchedEffect(staffMode, staffModeTick) { if (staffMode) { delay(30_000); staffMode = false } }
    LaunchedEffect(staffDone) { if (staffDone != null) { delay(3_500); staffDone = null } }

    // 12/30 등원 카메라: 그날 처음 번호를 누르면 바로 켜지고, 찍은 다음에 등원이 기록돼요 (찍기 전에 취소하면 아무것도 안 남음)
    var shotFor by remember { mutableStateOf<Student?>(null) }
    var shotOnly by remember { mutableStateOf(false) }   // 이미 등원한 아이의 사진만 찍기 (등원 · 문자 · 경험치는 다시 안 함)
    val shotScope = androidx.compose.runtime.rememberCoroutineScope()
    fun attend(s: Student, type: String, force: Boolean = false, shotDone: Boolean = false) {
        if (adjusting) { android.widget.Toast.makeText(ctx, "조절·미리보기 중이라 출결은 기록되지 않아요", android.widget.Toast.LENGTH_SHORT).show(); return }   // 기록·보상·문자 없음
        val last = latest[s.id]
        // 10분 안에 같은 버튼을 또 누르면 한 번 더 확인 (문자 중복 방지)
        if (!force && !Repo.retryEligible(s, type) && last != null && last.type == type && System.currentTimeMillis() - last.clientTime < 10 * 60_000) {
            selected = null; dup = s to type; return
        }
        // 같이 온 형제도 함께 체크
        val sibs = students.filter { it.id in withSibs && it.id != s.id }
        val group = listOf(s) + sibs
        // 등원 버튼을 직접 눌렀는데 오늘 사진이 없으면 카메라부터
        if (type == EventType.IN && !shotDone && com.jungdo.attend.data.BodyShot.targets(ctx, prefs, group).isNotEmpty()) { selected = null; dup = null; shotFor = s; return }
        // (임시) 보상 다시 받기인 친구는 문자가 또 나가지 않게 기록을 새로 만들지 않음
        group.forEach { if (!Repo.retryEligible(it, type)) Repo.addEvent(it, type, typedNo) }
        // 포켓몬 게임 출석 보상: 등원 · 하원을 누를 때마다 게임이 읽는 칸에 날짜만 남겨요 (실패해도 출결에는 영향 없음)
        group.forEach { com.jungdo.attend.data.PokeGift.attMark(it.id, type, it.streak) }
        // 끝말 오락실 출석 보너스: 출결번호 칸에 계급 · 장착 보석 등급만 (이름 가운데 가림)
        group.forEach { com.jungdo.attend.data.PokeGift.arcMark(it) }
        // 경험치: 등원 +10, 하원 +10 (하루 한 번씩) + 연속 출석 보너스
        val awards = group.map { runCatching { Repo.awardExp(it, type) }.getOrNull() }.filterNotNull()
        val names = group.joinToString(", ") { it.name }
        selected = null; dup = null; withSibs = emptySet()
        doneAwards = awards
        doneStudents = group
        done = names to type
        if (prefs.ttsOn) tts?.speak("$names ${EventType.label(type)}", TextToSpeech.QUEUE_FLUSH, null, "att")
    }

    // 관장님 선물: 출결번호만 눌러도 바로 받음 (등원/하원을 안 눌러도 됨)
    fun claimGiftFor(st: Student) {
        if (adjusting) return
        val fresh = allStudents.firstOrNull { it.id == st.id } ?: st
        giftAward = runCatching { Repo.claimGifts(fresh) }.getOrNull()
    }

    // 12/14 줄넘기 급이 없는 아이: 출결번호를 누르면 급부터 고르게 (고르기 전엔 안 닫힘 · 닫으려면 관장님 비밀번호 0714)
    var needJump by remember { mutableStateOf<Student?>(null) }
    var jumpPin by remember { mutableStateOf(false) }
    /** 오늘 등원 기록이 없으면 바로 카메라, 있으면(하원할 때) 등원 · 하원 창 */
    fun openCheck(st: Student) {
        val first = latest[st.id] == null && st.inDay != day
        if (!adjusting && first && com.jungdo.attend.data.BodyShot.targets(ctx, prefs, listOf(st)).isNotEmpty()) shotFor = st else selected = st
    }
    fun openKid(st: Student) {
        val fresh = allStudents.firstOrNull { it.id == st.id } ?: st
        if (!adjusting && !fresh.isStaff && fresh.jumpGrade.isBlank()) { needJump = fresh; return }
        openCheck(fresh)
    }

    // 출결번호 확인: 한 명이면 바로 등원/하원 창, 형제(같은 번호)면 "누구예요?"에서 자기 이름 고르기
    fun submitNo(no: String): Boolean {
        if (staffMode) {
            staffModeTick++
            val t = students.filter { it.isStaff && it.matchesNo(no) }
            return when {
                t.isEmpty() -> false
                t.size == 1 -> { staffSel = t.first(); true }
                else -> { padChoices = t; true }
            }
        }
        val found = students.filter { !clocksIn(it) && it.matchesNo(no) }
        // 수련생 칸에서 지도진 번호를 눌렀는데 맞는 아이가 없으면 그냥 출근 · 퇴근 창으로
        if (found.isEmpty()) students.filter { clocksIn(it) && it.matchesNo(no) }.singleOrNull()?.let { staffSel = it; return true }
        typedNo = no.trim()
        if (found.isNotEmpty()) {
            // 확률·상품 설정을 서버에서 바로 다시 받아 둠 (등원/하원 누르기 전에 최신 값으로)
            Repo.refreshLootNow()
        }
        return when {
            found.isEmpty() -> false
            found.size == 1 -> { withSibs = emptySet(); openKid(found.first()); claimGiftFor(found.first()); true }
            else -> { padChoices = found; true }
        }
    }

    Box(Modifier.fillMaxSize().gamePageBackground()) {
        Column(Modifier.fillMaxSize()) {
            // ── 상단 바 ──
            Row(
                Modifier.fillMaxWidth().background(theme.bar).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    DojangInfo.NAME,
                    color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { if (!preview) showPin = true }) },
                )
                Spacer(Modifier.width(24.dp))
                Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x33FFFFFF)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(false to "수련생", true to "지도진").forEach { (m, label) ->
                        val on = staffMode == m
                        Text(
                            label, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                            color = if (on) Color(0xFF0E1A33) else Color.White,
                            modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(if (on) Color.White else Color.Transparent)
                                .clickable { staffMode = m; staffModeTick++ }.padding(horizontal = 22.dp, vertical = 8.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                val ok = server?.running == true && isOnline(server?.lastSeen, now)
                PixelText(if (ok) "{dot_on} 문자 연결" else "{dot_off} 문자폰 꺼짐", color = if (ok) Color(0xFF86EFAC) else Color(0xFFFCA5A5), fontSize = 16.sp)
                Spacer(Modifier.width(20.dp))
                Text(Repo.timeText(now), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = gameNumFont())
            }
            // 12/30 전신사진을 켰는데 카메라가 준비 안 됐을 때만 까닭을 한 줄로 (2초마다 다시 봄)
            if (!preview) {
                val cam by androidx.compose.runtime.produceState<String?>(null, Unit) { while (true) { delay(2_000); value = if (prefs.bodyShotOn) com.jungdo.attend.data.BodyShot.problem(ctx, prefs) else null } }
                cam?.let { Text("등원 카메라가 아직 안 켜져요: $it", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().background(BadRed).padding(8.dp)) }
            }
            // ── 출결번호 입력 (이름 목록은 보여주지 않음 → 다른 아이 이름을 눌러 장난치는 것 방지) ──
            PadPanel(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                emptyNotice = students.isEmpty(),
                onSubmit = { submitNo(it) },
            )
        }

        // ── 완료 화면 (3.5초) ──
        done?.let { (name, type) ->
            Box(Modifier.fillMaxSize().background(if (theme.skin != null) Color(0xDD2B4A1E) else Color(0xDD000000)).clickable { done = null }, contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(theme.doneEmoji, fontSize = 48.sp)
                    Text(
                        "${EventType.label(type)} 완료!", fontSize = 34.sp, fontWeight = FontWeight.Bold,
                        color = if (theme.skin != null) (if (type == EventType.IN) Color(0xFFD9F99D) else Color(0xFFFFD9A0))
                                else if (type == EventType.IN) Color(0xFF93C5FD) else Color(0xFFFDBA74),
                    )
                    if (doneAwards.isEmpty()) Text(name, fontSize = 48.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    // 계급 · 이름 (계급 그림은 항상 이름 왼쪽) · 경험치
                    doneAwards.forEach { a ->
                        // 내 캐릭터 (이름이 같은 원생을 찾아서 지금 입은 옷 그대로)
                        doneStudents.firstOrNull { it.name == a.name }?.let { st ->
                            Box(Modifier.padding(top = 12.dp)) { MyCharacter(allStudents.firstOrNull { it.id == st.id } ?: st, 110.dp) }
                        }
                        Box(Modifier.padding(top = 8.dp)) { AwardRow(a) }
                        // 내 띠 (몇 품 몇 급인지) · 줄넘기 급
                        doneStudents.firstOrNull { it.name == a.name }?.let { st ->
                            val cur = allStudents.firstOrNull { it.id == st.id } ?: st
                            if (cur.belt.isNotBlank() || cur.jumpGrade.isNotBlank()) Box(Modifier.padding(top = 10.dp)) { com.jungdo.attend.ui.KidBeltBadge(cur.belt, cur.jumpGrade) }
                        }
                        Box(Modifier.padding(top = 10.dp)) { GoldRow(a) }
                        Box(Modifier.padding(top = 10.dp)) { LootRow(a) }
                        Box(Modifier.padding(top = 10.dp)) { DressRow(a) }
                        Box(Modifier.padding(top = 10.dp)) { com.jungdo.attend.ui.FurRow(a) }
                        Box(Modifier.padding(top = 10.dp)) { PrizeRow(a) }
                        Box(Modifier.padding(top = 10.dp)) { GiftRow(a) }
                    }
                }
            }
        }
    }

    // ── 등원 카메라 (12/30) ──
    shotFor?.let { st ->
        fun say(t: String) { if (prefs.ttsOn) tts?.speak(t, TextToSpeech.QUEUE_FLUSH, null, "shot") }
        fun close() { shotFor = null; shotOnly = false; withSibs = emptySet() }
        LaunchedEffect(st.id) { say("${st.name}, 뒤로 가서 발자국에 서 주세요") }
        val sibs = if (shotOnly) emptyList() else students.filter {
            it.id != st.id && !it.isStaff && latest[it.id] == null && it.inDay != day &&
                ((st.siblingKey.isNotBlank() && it.siblingKey == st.siblingKey) || (st.attendNo.isNotBlank() && it.attendNo == st.attendNo) || st.sharesPhone(it))
        }
        Dialog(onDismissRequest = { }, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
            BodyShotScreen(
                (listOf(st) + sibs.filter { it.id in withSibs }).joinToString(", ") { it.name }, prefs.bodyShotWait, prefs.bodyShotBack, say = { say(it) },
                extra = {
                    sibs.forEach { sb -> GamePill((if (sb.id in withSibs) "✔ " else "") + sb.name + " 같이", sb.id in withSibs, 20.sp) { withSibs = if (sb.id in withSibs) withSibs - sb.id else withSibs + sb.id } }
                    if (!shotOnly) GameTextButton("하원이에요", 20.sp) { close(); selected = st }
                    GameTextButton("취소", 20.sp) { close() }
                },
            ) { photo ->
                val only = shotOnly
                shotFor = null; shotOnly = false
                if (only) {
                    val inAt = events.filter { it.studentId == st.id && it.type == EventType.IN }.minOfOrNull { it.clientTime }
                    if (photo != null) shotScope.launch(kotlinx.coroutines.Dispatchers.Default) { runCatching { com.jungdo.attend.data.BodyShot.save(prefs, listOf(st), photo, inAt) } }
                    val m = if (photo != null) "사진을 찍었어요" else "사진을 못 찍었어요. 다시 해 주세요"
                    say(m); android.widget.Toast.makeText(ctx, m, android.widget.Toast.LENGTH_SHORT).show()
                    return@BodyShotScreen
                }
                val group = listOf(st) + sibs.filter { it.id in withSibs }
                val kids = com.jungdo.attend.data.BodyShot.targets(ctx, prefs, group)
                val fresh = allStudents.firstOrNull { it.id == st.id } ?: st
                attend(fresh, EventType.IN, force = true, shotDone = true)
                if (photo != null && kids.isNotEmpty()) shotScope.launch(kotlinx.coroutines.Dispatchers.Default) { runCatching { com.jungdo.attend.data.BodyShot.save(prefs, kids, photo) } }
            }
        }
    }

    // ── 등원/하원 선택 팝업 ──
    selected?.let { s0 ->
        val s = allStudents.firstOrNull { it.id == s0.id } ?: s0   // 보관함에서 바꾼 네임플레이트가 바로 보이게
        LaunchedEffect(s0, withSibs, collectionId, roomId, touchTick) { if (collectionId == null && roomId == null && !adjusting) { delay(15_000); selected = null; withSibs = emptySet() } } // 15초 동안 안 누르면 자동 닫힘 (조절 중에는 안 닫힘)
        var charScale by rememberCharScale()
        val cfgDlg = LocalConfiguration.current
        val scrW = cfgDlg.screenWidthDp.toFloat()
        val scrH = cfgDlg.screenHeightDp.toFloat()
        val landscape = scrW > scrH
        LaunchedEffect(landscape) { draft = null }   // 화면을 돌리면 저장 전 값은 버리고 그 방향의 저장값부터 다시 조절
        val lay = draft ?: UiSize.layout(landscape)   // 관리자가 정한 팝업 배치 (가로/세로 따로, 조절 중이면 저장 전 값)
        // 캐릭터 무대 크기: 기본은 이 기기 화면에 딱 맞게 자동 계산, 관리자 배율(박스)과 아래 막대(임시)가 그 위에 곱해짐
        val stageSize = if (landscape) {
            // 가로 화면(태블릿): 왼쪽에 큰 캐릭터 무대, 오른쪽에 이름·등원/하원 버튼 → 버튼이 화면 밖으로 안 잘림
            val h = minOf(maxOf(scrH - 150f, 150f) * lay.box * charScale, scrH - 130f)
            h.dp to maxOf(200f, minOf(h * 1.1f, scrW * 0.42f)).dp
        } else {
            val fitH = minOf(maxOf(scrH - 520f, 150f), scrH * 0.36f)
            minOf(fitH * lay.box * charScale, scrH * 0.5f).dp to maxOf(340f, minOf(fitH * lay.box * charScale * 1.5f, scrW - 80f)).dp
        }
        val stageH = stageSize.first
        val stageW = stageSize.second
        val stageCharH = stageH - 40.dp   // 캐릭터가 걷는 범위 기준 칸 (실제 그려지는 캐릭터 크기는 zoom: 관리자 설정 × 기본 배율)

        // 내 캐릭터 (걷기·공격 조작 가능, 조작하는 동안은 창이 안 닫힘) + 크기 막대
        val stageBlock: @Composable () -> Unit = {
            // 2D(바람의나라 옷 입히기) / 3D(마크 복셀) 캐릭터 탭 — 고른 쪽을 기억해요
            val tab3d = s.charTab == "3d"
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                GameButton("🧍 2D 캐릭터", onClick = { if (tab3d) Repo.setCharTab(s.id, ""); touchTick++ }, color = if (!tab3d) theme.good else theme.secondary, fontSize = 16.sp, sound = null)
                GameButton("🧊 3D 캐릭터", onClick = { if (!tab3d) Repo.setCharTab(s.id, "3d"); touchTick++ }, color = if (tab3d) theme.good else theme.secondary, fontSize = 16.sp, sound = null)
            }
            if (!tab3d) {
                MyCharacterStage(s, stageWidth = stageW, stageHeight = stageH, charHeight = stageCharH, zoom = lay.char * UiSize.CHAR_BASE, onTouch = { touchTick++ })
                CharSizeBar(charScale, { charScale = it; touchTick++ }, Modifier.width(stageW))
            } else {
                val mk = com.jungdo.attend.ui.mcKeyOf(s)
                if (mk.isBlank()) Box(Modifier.size(stageW, stageH), contentAlignment = Alignment.Center) {
                    Text("아직 3D 캐릭터가 없어요\n🏠 마이룸에서 캐릭터를 뽑아 보세요!", fontSize = 18.sp, color = gameMuted(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                } else {
                    com.jungdo.attend.ui.McChar3D(mk, Modifier.size(stageW, stageH)) { touchTick++ }
                    Text("손가락으로 돌려 보고, 누르면 동작을 해요 · 아래에서 골라 입기", fontSize = 13.sp, color = gameMuted())
                    Box(Modifier.width(stageW)) { com.jungdo.attend.ui.McSkinPicker(s, 40.dp) { k -> Repo.setMcSkin(s.id, k); touchTick++ } }
                }
            }
        }
        // 네임플레이트(없으면 이름) → Lv + 계급 그림 (완료 화면과 같은 배치) + 형제 선택
        val infoBlock: @Composable () -> Unit = {
            ScaleBox(lay.plate) {
                if (s.plate.isNotBlank()) NamePlate(s.plate, s.name, 300.dp, 32.sp)
                else Text(s.name, fontSize = 44.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            ScaleBox(lay.rank) { RankHeader(s.level) }
            if (s.grade.isNotBlank()) Text(s.grade, fontSize = 18.sp, color = gameMuted())
            if (s.belt.isNotBlank() || s.jumpGrade.isNotBlank()) { Spacer(Modifier.height(6.dp)); com.jungdo.attend.ui.KidBeltBadge(s.belt, s.jumpGrade, big = false) }
            latest[s.id]?.let { Text("오늘 마지막: ${EventType.label(it.type)} ${Repo.timeText(it.clientTime)}", color = gameMuted()) }
            // 형제가 있으면 "같이 왔어요" 선택
            val sibsHere = students.filter {
                it.id != s.id && ((s.siblingKey.isNotBlank() && it.siblingKey == s.siblingKey) || (s.attendNo.isNotBlank() && it.attendNo == s.attendNo) || s.sharesPhone(it))
            }
            if (sibsHere.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("형제도 같이 왔나요? (누르면 선택)", color = gameMuted())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    sibsHere.forEach { sb ->
                        GamePill((if (sb.id in withSibs) "✔ " else "") + sb.name, sb.id in withSibs, 22.sp) {
                            withSibs = if (sb.id in withSibs) withSibs - sb.id else withSibs + sb.id
                        }
                    }
                }
            }
        }
        // 카드팩 · 뽑기는 하루 한 번 (12/30)
        fun openBox(tab: Int) {
            if (!preview && com.jungdo.attend.data.OnceADay.used(ctx, s, tab)) {
                android.widget.Toast.makeText(ctx, com.jungdo.attend.data.OnceADay.MSG, android.widget.Toast.LENGTH_SHORT).show()
                if (prefs.ttsOn) tts?.speak(com.jungdo.attend.data.OnceADay.MSG, TextToSpeech.QUEUE_FLUSH, null, "once")
            } else { collectionTab = tab; collectionId = s.id }
        }
        // 등원/하원 버튼 · 보관함 바로가기 · 취소 (가로 화면에서는 항상 보이게 아래에 고정)
        val actionBlock: @Composable () -> Unit = {
            val btnW = if (landscape) 340.dp else maxOf(stageW, 340.dp)
            // 오늘 마지막 기록으로 맞는 버튼을 또렷하게 (흐린 버튼도 누를 수 있음) → 등원/하원 잘못 누름 방지
            val lastType = latest[s.id]?.type
            // 12/30 등원은 했는데 오늘 사진이 없는 아이: 사진만 찍기
            if (!adjusting && events.any { it.studentId == s.id && it.type == EventType.IN } && com.jungdo.attend.data.BodyShot.targets(ctx, prefs, listOf(s)).isNotEmpty()) {
                GameButton("등원 사진 찍기", onClick = { selected = null; withSibs = emptySet(); shotOnly = true; shotFor = s }, modifier = Modifier.width(btnW).height(72.dp), fontSize = 26.sp, color = theme.good, sound = null)
                Spacer(Modifier.height(10.dp))
            }
            Row(Modifier.width(btnW), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                // 등원·하원은 효과음 없이 이름 음성(TTS)만 나와요 (sound = null)
                BigButton("등원", if (lastType == EventType.IN) theme.primary.copy(alpha = 0.4f) else theme.primary, Modifier.weight(1f), lay.btn) { attend(s, EventType.IN) }
                BigButton("하원", if (lastType == EventType.IN) theme.secondary else theme.secondary.copy(alpha = 0.4f), Modifier.weight(1f), lay.btn) { attend(s, EventType.OUT) }
            }
            Spacer(Modifier.height(8.dp))
            // 내 보석 · 플레이트 · 가방(드레스룸) · 뽑기 → 보관함이 그 탭으로 열려요 (2×2 로 넓게 놓아서 글씨가 안 잘림)
            val subH = (56f * lay.sub).dp
            val subFont = (16f * lay.sub).sp
            val subIcon = (24f * lay.sub).dp
            Column(Modifier.width(btnW), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Triple("내 보석", null, 0), Triple("플레이트", null, 1), Triple("가방", "chest", 3), Triple("뽑기", "gift", 6))
                    .chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { (label, icon, tab) ->
                                val open = { openBox(tab) }
                                val m = Modifier.weight(1f).height(subH)
                                if (icon != null) GameButton(label, onClick = open, modifier = m, fontSize = subFont, leading = { PixelIcon(icon, subIcon) })
                                else GameButton(label, onClick = open, modifier = m, fontSize = subFont)
                            }
                        }
                    }
                // 정도 카드팩: 팩 뜯기 · 도감 · 경매 (보관함의 카드팩 탭으로 바로 열림)
                GameButton("정도 카드팩 · 도감", onClick = { openBox(6) }, modifier = Modifier.fillMaxWidth().height(subH), fontSize = subFont, color = theme.secondary)
                // 🏠 마이룸 (관리자가 켜 둔 경우만)
                if (com.jungdo.attend.data.MyRoom.enabled) GameButton("🏠 마이룸", onClick = { roomId = s.id }, modifier = Modifier.fillMaxWidth().height(subH), fontSize = subFont, color = theme.good)
            }
            GameTextButton("취소", 20.sp) { selected = null; withSibs = emptySet() }
        }

        Dialog(onDismissRequest = { selected = null; withSibs = emptySet() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            // 화면 전체를 쓰는 바탕 위에 팝업을 놓고, 관리자가 정한 크기(배율)·위치(좌우·상하)를 적용
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(Modifier.offset(lay.x.dp, lay.y.dp).graphicsLayer { scaleX = lay.pop; scaleY = lay.pop }) {
                    GamePanel(Modifier.widthIn(min = 340.dp)) {
                        // 팝업 안쪽 높이는 화면 안으로 제한 → 넘치는 건 위쪽 내용(캐릭터·이름)만 스크롤되고, 등원/하원 버튼은 항상 아래에 고정돼서 스크롤 없이 보임
                        val contentMaxH = (scrH - 64f).dp
                        if (landscape) {
                            Row(Modifier.heightIn(max = contentMaxH), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) { stageBlock() }
                                Column(Modifier.width(340.dp).heightIn(max = contentMaxH), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { infoBlock() }
                                    Spacer(Modifier.height(16.dp))
                                    actionBlock()
                                }
                            }
                        } else {
                            Column(Modifier.heightIn(max = contentMaxH), horizontalAlignment = Alignment.CenterHorizontally) {
                                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                                    stageBlock()
                                    Spacer(Modifier.height(12.dp))
                                    infoBlock()
                                }
                                Spacer(Modifier.height(16.dp))
                                actionBlock()
                            }
                        }
                    }
                }
                if (adjusting) {
                    PopupAdjustPanel(
                        lay = lay,
                        onChange = { draft = it },
                        onSave = {
                            Repo.saveUiLayout(lay, landscape); draft = null
                            android.widget.Toast.makeText(ctx, "저장했어요 ✔ 모든 기기에 적용돼요", android.widget.Toast.LENGTH_SHORT).show()
                        },
                        onDefault = { draft = PopupLayout() },
                        onDone = { selected = null; withSibs = emptySet() },
                        note = (if (preview) "이 폰 화면 기준이에요. 위치·팝업 크기는 단말기에서 맞추는 게 정확해요. " else "") + "가로·세로 설정은 따로 저장돼요. 기기를 돌려서 각각 맞춰 주세요.",
                        modeLabel = if (landscape) "가로" else "세로",
                        top = panelTop,
                        onToggleSide = { panelTop = !panelTop },
                        maxH = (scrH * 0.45f).dp,
                        modifier = Modifier.align(if (panelTop) Alignment.TopCenter else Alignment.BottomCenter),
                    )
                }
            }
        }
    }

    // 내 보관함 (보석 구경 + 네임플레이트 고르기)
    collectionId?.let { id ->
        val st = allStudents.firstOrNull { it.id == id }
        if (st == null) collectionId = null
        else CollectionDialog(st, startTab = collectionTab, limit = !preview) { collectionId = null }
    }

    // 마이룸 (복셀 방 꾸미기 · 마크 캐릭터)
    roomId?.let { id ->
        val st = allStudents.firstOrNull { it.id == id }
        if (st == null) roomId = null
        else com.jungdo.attend.ui.MyRoomDialog(st) { roomId = null }
    }

    // ── 줄넘기 급 먼저 입력 (12/14) ──
    needJump?.let { st ->
        Dialog(onDismissRequest = { }, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
            GamePanel {
                run {
                    Text("${st.name}, 줄넘기 급을 골라 주세요", fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                    Text("지금 따 놓은 급이에요. 모르면 선생님께 물어보세요.", fontSize = 17.sp, color = gameMuted(), textAlign = TextAlign.Center)
                    Spacer(Modifier.height(14.dp))
                    (listOf("무급") + com.jungdo.attend.data.Belts.JUMP).chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                            row.forEach { g ->
                                GameButton(g, onClick = {
                                    Repo.setJumpGrade(st.id, g)
                                    needJump = null
                                    openCheck(st.copy(jumpGrade = g))
                                }, modifier = Modifier.width(150.dp).height(70.dp), fontSize = 24.sp, sound = null)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    GameTextButton("선생님 (닫기)", 18.sp) { jumpPin = true }
                }
            }
        }
        if (jumpPin) {
            var pin by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { jumpPin = false },
                title = { Text("관장님 비밀번호") },
                text = {
                    OutlinedTextField(pin, { pin = it.filter { c -> c.isDigit() }.take(8) }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                },
                confirmButton = { TextButton(onClick = {
                    if (pin == "0714") { jumpPin = false; needJump = null; selected = st }
                    else android.widget.Toast.makeText(ctx, "비밀번호가 달라요", android.widget.Toast.LENGTH_SHORT).show()
                }) { Text("닫기") } },
                dismissButton = { TextButton(onClick = { jumpPin = false }) { Text("취소") } },
            )
        }
    }

    // 같은 번호를 쓰는 형제 → 누구인지 고르기
    padChoices?.let { list ->
        LaunchedEffect(list) { delay(15_000); padChoices = null }
        Dialog(onDismissRequest = { padChoices = null }) {
            GamePanel {
                run {
                    Text("누구예요?", fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(16.dp))
                    // 12/22 같은 번호를 쓰는 지도진(예: 아이가 다니는 차량 선생님)은 오른쪽에 '선생님'으로 따로
                    val kids = if (staffMode) emptyList() else list.filter { !clocksIn(it) }
                    val teachers = if (staffMode) list else list.filter { clocksIn(it) }
                    @Composable fun kidBtn(st: Student) = GameButton(
                        st.name,
                        onClick = { padChoices = null; withSibs = emptySet(); openKid(st); claimGiftFor(st) },
                        modifier = Modifier.widthIn(min = 260.dp).height(84.dp).padding(vertical = 4.dp),
                        fontSize = 32.sp, sound = null,
                        leading = { RankImage(st.level, 52.dp) },
                    )
                    @Composable fun teacherBtn(st: Student) = GameButton(
                        st.name,
                        onClick = { padChoices = null; staffSel = st },
                        modifier = Modifier.widthIn(min = 260.dp).height(84.dp).padding(vertical = 4.dp),
                        fontSize = 32.sp, sound = null,
                    )
                    if (kids.isNotEmpty() && teachers.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.Top) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("수련생", fontSize = 20.sp, color = Color(0xFF6B7280))
                                kids.forEach { kidBtn(it) }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("선생님 · 출근 퇴근", fontSize = 20.sp, color = Color(0xFF6B7280))
                                teachers.forEach { teacherBtn(it) }
                            }
                        }
                    } else {
                        if (staffMode) teachers.forEach { teacherBtn(it) } else list.forEach { st -> if (clocksIn(st)) teacherBtn(st) else kidBtn(st) }
                    }
                    GameTextButton("취소", 20.sp) { padChoices = null }
                }
            }
        }
    }

    // ── 관장님 선물 도착 (출결번호를 누르자마자) ──
    if (shotFor == null) giftAward?.let { a ->
        LaunchedEffect(a) { delay(if (a.giftPrizes.isNotEmpty()) 10_000 else 7_000); giftAward = null }
        Dialog(onDismissRequest = { giftAward = null }) {
            Box(
                Modifier.clip(RoundedCornerShape(28.dp)).background(Color(0xEE1F2937)).clickable { giftAward = null }.padding(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(a.name, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(10.dp))
                    GiftRow(a)
                    Spacer(Modifier.height(14.dp))
                    Text("눌러서 닫기", fontSize = 15.sp, color = Color(0xFFD1D5DB))
                }
            }
        }
    }

    // ── 지도진 출근 · 퇴근 (12/22) ──
    staffSel?.let { st ->
        LaunchedEffect(st) { delay(30_000); staffSel = null }
        val rec by rememberStaffDay(day, st.id)
        val inAt = (rec?.get("inAt") as? Number)?.toLong()
        val outAt = (rec?.get("outAt") as? Number)?.toLong()
        fun clock(type: String) {
            if (adjusting) { android.widget.Toast.makeText(ctx, "조절·미리보기 중이라 기록되지 않아요", android.widget.Toast.LENGTH_SHORT).show(); return }
            Repo.staffClock(st, type, inAt != null)
            staffSel = null; staffMode = false
            staffDone = Triple(st.name, type, System.currentTimeMillis())
            if (prefs.ttsOn) tts?.speak("${st.name} ${if (type == "IN") "출근" else "퇴근"}", TextToSpeech.QUEUE_FLUSH, null, "staff")
        }
        Dialog(onDismissRequest = { staffSel = null }) {
            GamePanel {
                run {
                    Text(st.grade.ifBlank { "지도진" }, fontSize = 20.sp, color = Color(0xFF6B7280))
                    Text(st.name, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "오늘  출근 " + (inAt?.let { Repo.timeText(it) } ?: "—") + "   ·   퇴근 " + (outAt?.let { Repo.timeText(it) } ?: "—"),
                        fontSize = 22.sp,
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        BigButton("출근", Color(0xFF2563EB), Modifier.width(220.dp)) { clock("IN") }
                        BigButton("퇴근", Color(0xFFEA580C), Modifier.width(220.dp)) { clock("OUT") }
                    }
                    Spacer(Modifier.height(8.dp))
                    GameTextButton("닫기", 20.sp) { staffSel = null }
                }
            }
        }
    }
    staffDone?.let { (name, type, t) ->
        Box(Modifier.fillMaxSize().background(Color(0xDD000000)).clickable { staffDone = null }, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (type == "IN") "출근 완료" else "퇴근 완료", fontSize = 34.sp, fontWeight = FontWeight.Bold,
                    color = if (type == "IN") Color(0xFF93C5FD) else Color(0xFFFDBA74))
                Text(name, fontSize = 48.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(Repo.timeText(t), fontSize = 26.sp, color = Color.White)
            }
        }
    }

    // ── 중복 확인 ──
    dup?.let { (s, type) ->
        AlertDialog(
            onDismissRequest = { dup = null },
            title = { Text("${s.name} 이미 ${EventType.label(type)}했어요", fontSize = 24.sp) },
            text = { Text("조금 전에 ${EventType.label(type)} 버튼을 눌렀어요.\n한 번 더 문자를 보낼까요?", fontSize = 18.sp) },
            confirmButton = { Button(onClick = { attend(s, type, force = true) }) { Text("다시 보내기", fontSize = 18.sp) } },
            dismissButton = { TextButton(onClick = { dup = null }) { Text("아니요", fontSize = 18.sp) } },
        )
    }

    // ── 관리자 비밀번호 ──
    if (showPin) {
        var pin by remember { mutableStateOf("") }
        var wrong by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showPin = false },
            title = { Text("관리자 비밀번호") },
            text = {
                Column {
                    OutlinedTextField(
                        pin, { pin = it; wrong = false }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    )
                    if (wrong) Text("비밀번호가 틀렸어요", color = BadRed)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (pin == prefs.adminPin) { showPin = false; showAdmin = true } else wrong = true
                }) { Text("확인") }
            },
            dismissButton = { TextButton(onClick = { showPin = false }) { Text("취소") } },
        )
    }
}

@Composable
private fun StudentCard(s: Student, last: AttendEvent?, onClick: () -> Unit) {
    val (bg, line) = when (last?.type) {
        EventType.IN -> Color(0xFFDCFCE7) to "등원 ${Repo.timeText(last.clientTime)}"
        EventType.OUT -> Color(0xFFE5E7EB) to "하원 ${Repo.timeText(last.clientTime)}"
        else -> Color.White to " "
    }
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).background(bg).clickable(onClick = onClick)
            .padding(vertical = 18.dp, horizontal = 8.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(s.name, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(line, fontSize = 14.sp, color = if (last?.type == EventType.IN) OkGreen else Muted)
    }
}

@Composable
private fun BigButton(text: String, color: Color, modifier: Modifier, scale: Float = 1f, onClick: () -> Unit) {
    GameButton(text, onClick, modifier.height((110f * scale).dp), color = color, fontSize = (34f * scale).sp, sound = null)
}

/** "홍길동 등원" 음성 안내 */
@Composable
private fun rememberTts(ctx: Context): State<TextToSpeech?> {
    val state = remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(ctx) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.KOREAN
                state.value = engine
            }
        }
        onDispose { engine?.shutdown() }
    }
    return state
}

/** 화면 꺼짐 방지 + 상단/하단 바 숨기기 */
@Composable
private fun KeepScreenOnFullScreen(activity: Activity?) {
    DisposableEffect(activity) {
        val w = activity?.window
        w?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val c = w?.let { WindowCompat.getInsetsController(it, it.decorView) }
        c?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            w?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            c?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}


/** 메인 화면의 출결번호 키패드 — 4자리를 누르면 자동 확인, 연속 5번 틀리면 30초 잠금 */
@Composable
private fun PadPanel(modifier: Modifier, emptyNotice: Boolean, onSubmit: (String) -> Boolean) {
    var input by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var fails by remember { mutableStateOf(0) }
    var locked by remember { mutableStateOf(false) }
    LaunchedEffect(input) { if (input.isNotEmpty()) { delay(15_000); input = "" } } // 15초 동안 입력 없으면 지워짐
    LaunchedEffect(locked) { if (locked) { delay(30_000); locked = false; wrong = false; fails = 0 } }

    fun check() {
        val ok = onSubmit(input)
        input = ""
        if (ok) { wrong = false; fails = 0 } else {
            wrong = true; fails += 1
            if (fails >= 5) locked = true
        }
    }
    fun press(k: String) {
        if (locked) return
        wrong = false
        when (k) {
            "지움" -> input = input.dropLast(1)
            "확인" -> if (input.isNotEmpty()) check()
            else -> if (input.length < 6) {
                input += k
                if (input.length == 4) check()
            }
        }
    }

    val theme = LocalGameTheme.current
    val land = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val numFont = gameNumFont()

    // 제목 + 안내 + 입력한 숫자
    val header: @Composable () -> Unit = {
        Text("출결번호를 눌러 주세요", fontSize = if (land) 40.sp else 34.sp, fontWeight = FontWeight.Bold, color = theme.title, textAlign = TextAlign.Center)
        Text(
            when {
                locked -> "여러 번 틀렸어요. 30초 뒤에 다시 눌러 주세요"
                wrong -> "없는 번호예요. 다시 눌러 주세요"
                else -> "학부모님 휴대폰 번호 끝 4자리"
            },
            color = if (locked || wrong) BadRed else Muted, fontSize = 20.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            input.padEnd(4, '_').chunked(1).joinToString(" "),
            fontSize = if (land) 72.sp else 52.sp, fontWeight = FontWeight.Bold, color = theme.title, fontFamily = numFont,
        )
    }
    // 번호 키패드 (효과음 없음, 진동만)
    val keys: @Composable () -> Unit = {
        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("지움", "0", "확인")).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 5.dp)) {
                row.forEach { k ->
                    GameButton(
                        k, onClick = { press(k) }, enabled = !locked,
                        color = if (k.length > 1) theme.keyAltColor else theme.keyColor,
                        fontSize = if (k.length > 1) 22.sp else 36.sp,
                        sound = null,
                        fontFamily = if (k.length > 1) null else numFont,
                        modifier = Modifier.width(if (land) 130.dp else 110.dp).height(if (land) 84.dp else 76.dp),
                    )
                }
            }
        }
    }
    val notice: @Composable () -> Unit = {
        if (emptyNotice) {
            Spacer(Modifier.height(12.dp))
            Text("등록된 원생이 없습니다.\n위의 도장 이름을 길게 눌러 관리자 화면에서 등록하세요.", fontSize = 16.sp, color = Muted, textAlign = TextAlign.Center)
        }
    }

    if (land) {
        // 태블릿 가로: 왼쪽 제목·숫자, 오른쪽 키패드
        Row(modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { header(); notice() }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { keys() }
        }
    } else {
        Column(
            modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) { header(); Spacer(Modifier.height(8.dp)); keys(); notice() }
    }
}


/** 안에 넣은 것을 scale 배로 키우거나 줄이고, 차지하는 자리도 같이 바꿔 줌 (이름표·계급 같은 칸별 크기 조절용) */
@Composable
private fun ScaleBox(scale: Float, content: @Composable () -> Unit) {
    Box(
        Modifier.layout { measurable, constraints ->
            val p = measurable.measure(constraints)
            val w = (p.width * scale).roundToInt()
            val h = (p.height * scale).roundToInt()
            layout(w, h) {
                p.placeRelativeWithLayer((w - p.width) / 2, (h - p.height) / 2) { scaleX = scale; scaleY = scale }
            }
        },
    ) { content() }
}

/** 관리자가 출결 팝업을 직접 보면서 칸별 크기·위치를 바꾸는 패널 (조절 중에만 뜸. 아래 버튼을 가리면 [위로]로 옮김) */
@Composable
private fun PopupAdjustPanel(
    lay: PopupLayout,
    onChange: (PopupLayout) -> Unit,
    onSave: () -> Unit,
    onDefault: () -> Unit,
    onDone: () -> Unit,
    note: String,
    modeLabel: String,
    top: Boolean,
    onToggleSide: () -> Unit,
    maxH: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(true) }
    Column(
        modifier.fillMaxWidth().widthIn(max = 480.dp).padding(8.dp)
            .background(Color(0xE61F2937), RoundedCornerShape(14.dp)).padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Text("팝업 조절 · $modeLabel 화면", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.weight(1f))
            androidx.compose.material3.TextButton(onClick = onToggleSide) { androidx.compose.material3.Text(if (top) "아래로" else "위로", color = Color.White) }
            androidx.compose.material3.TextButton(onClick = { open = !open }) { androidx.compose.material3.Text(if (open) "접기" else "펼치기", color = Color.White) }
            androidx.compose.material3.TextButton(onClick = onDone) { androidx.compose.material3.Text("끝내기", color = Color(0xFFFCA5A5)) }
        }
        if (open) {
            Column(Modifier.heightIn(max = maxH).verticalScroll(rememberScrollState())) {
                if (note.isNotBlank()) androidx.compose.material3.Text(note, color = Color(0xFFFDE68A), fontSize = 12.sp)
                fun pct(v: Float) = "${(v * 100f).toInt()}%"
                AdjustRow("팝업 전체 크기", lay.pop, UiSize.POP_MIN..UiSize.POP_MAX, pct(lay.pop)) { onChange(lay.copy(pop = it)) }
                AdjustRow("팝업 좌우 위치", lay.x, -UiSize.X_RANGE..UiSize.X_RANGE, "${lay.x.toInt()}") { onChange(lay.copy(x = it)) }
                AdjustRow("팝업 상하 위치", lay.y, -UiSize.Y_RANGE..UiSize.Y_RANGE, "${lay.y.toInt()}") { onChange(lay.copy(y = it)) }
                AdjustRow("캐릭터 박스", lay.box, UiSize.MIN..UiSize.MAX, pct(lay.box)) { onChange(lay.copy(box = it)) }
                AdjustRow("캐릭터 크기", lay.char, UiSize.MIN..UiSize.CHAR_MAX, pct(lay.char)) { onChange(lay.copy(char = it)) }
                AdjustRow("네임플레이트", lay.plate, UiSize.ELEM_MIN..UiSize.ELEM_MAX, pct(lay.plate)) { onChange(lay.copy(plate = it)) }
                AdjustRow("계급·레벨", lay.rank, UiSize.ELEM_MIN..UiSize.ELEM_MAX, pct(lay.rank)) { onChange(lay.copy(rank = it)) }
                AdjustRow("등원/하원 버튼", lay.btn, UiSize.ELEM_MIN..UiSize.ELEM_MAX, pct(lay.btn)) { onChange(lay.copy(btn = it)) }
                AdjustRow("보관함 버튼", lay.sub, UiSize.ELEM_MIN..UiSize.ELEM_MAX, pct(lay.sub)) { onChange(lay.copy(sub = it)) }
                AdjustRow("가방 속 캐릭터", lay.bag, UiSize.ZOOM_MIN..UiSize.ZOOM_MAX, pct(lay.bag)) { onChange(lay.copy(bag = it)) }
                AdjustRow("보관함 왼쪽 캐릭터", lay.inv, UiSize.ZOOM_MIN..UiSize.ZOOM_MAX, pct(lay.inv)) { onChange(lay.copy(inv = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                androidx.compose.material3.Button(onClick = onSave) { androidx.compose.material3.Text("저장 (모든 기기)") }
                androidx.compose.material3.OutlinedButton(onClick = onDefault) { androidx.compose.material3.Text("기본값", color = Color.White) }
            }
        }
    }
}

@Composable
private fun AdjustRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Text(label, color = Color.White, fontSize = 13.sp, modifier = Modifier.width(100.dp))
        androidx.compose.material3.Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range, modifier = Modifier.weight(1f))
        androidx.compose.material3.Text(shown, color = Color.White, fontSize = 13.sp, modifier = Modifier.width(52.dp))
    }
}
