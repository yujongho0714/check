package com.jungdo.attend.server

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jungdo.attend.data.Belts
import com.jungdo.attend.data.Bulk
import com.jungdo.attend.data.BulkJob
import com.jungdo.attend.data.BulkStatus
import com.jungdo.attend.data.Messages
import com.jungdo.attend.data.Prefs
import com.jungdo.attend.data.Repo
import com.jungdo.attend.data.Student
import com.jungdo.attend.data.StudentStatus
import com.jungdo.attend.data.gradeRank
import com.jungdo.attend.data.rememberBulkJobs
import com.jungdo.attend.data.rememberGroups
import com.jungdo.attend.ui.BadRed
import com.jungdo.attend.ui.Muted
import com.jungdo.attend.ui.Navy
import com.jungdo.attend.ui.OkGreen
import com.jungdo.attend.ui.OutOrange
import com.jungdo.attend.ui.Pill
import com.jungdo.attend.ui.SectionTitle
import com.jungdo.attend.ui.dayLabel

/** 단체 문자: 받는 사람(그룹·학년·직접 선택) 고르기 → 문자 쓰기 → 발송 기록 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BulkTab(students: List<Student>) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val groups by rememberGroups()
    val jobs by rememberBulkJobs()
    val running by SmsService.running.collectAsState()
    val active = remember(students) { students.filter { it.status != StudentStatus.LEFT } }

    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var groupId by remember { mutableStateOf<String?>(null) }
    var gradeSel by remember { mutableStateOf<Set<String>>(emptySet()) }   // 학년 필터 (비어 있으면 전체 학년)
    var choSel by remember { mutableStateOf<Set<String>>(emptySet()) }     // 초성 필터 (비어 있으면 전체)
    var beltSel by remember { mutableStateOf<Set<String>>(emptySet()) }     // 띠 필터
    var jumpSel by remember { mutableStateOf<Set<String>>(emptySet()) }     // 줄넘기 급 필터
    var kukSel by remember { mutableStateOf<Set<String>>(emptySet()) }      // 국기원 문자 바로 고르기
    var tgSel by remember { mutableStateOf("") }                            // 12/7 다음 심사 대상 (kuk 국기원 / jr 줄넘기 주니어)
    var byGiven by remember { mutableStateOf(false) }                      // 초성 기준: false=성(이름 첫 글자), true=성 뺀 이름
    var saveDlg by remember { mutableStateOf(false) }
    var dlgName by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var groupName by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var allPhones by remember { mutableStateOf(prefs.smsAllPhones) }
    var confirm by remember { mutableStateOf(false) }
    var delGroup by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }

    val kids = active.filter { it.id in selected }
    val (items, noPhone) = remember(text, selected, allPhones, active) { Bulk.buildItems(text.ifBlank { " " }, kids, allPhones) }
    val grades = remember(active) { active.map { it.grade }.filter { it.isNotBlank() }.distinct().sortedBy { gradeRank(it) } }
    // 학년 · 초성 · 검색을 겹쳐서 걸러 보기 (아무것도 안 누르면 전체). 고른 사람은 필터를 바꿔도 계속 남아요
    val belts = remember(active) { active.map { Belts.norm(it.belt) }.filter { it.isNotBlank() }.distinct().sortedBy { Belts.rank(it) } }
    val jumps = remember(active) { active.map { it.jumpGrade }.filter { it.isNotBlank() }.distinct().sortedByDescending { it.filter(Char::isDigit).toIntOrNull() ?: 0 } }
    val shownPick = active.filter { s ->
        (gradeSel.isEmpty() || s.grade in gradeSel) &&
            (beltSel.isEmpty() || Belts.norm(s.belt) in beltSel) &&
            (jumpSel.isEmpty() || s.jumpGrade in jumpSel) &&
            (choSel.isEmpty() || choOf((if (byGiven) Messages.givenName(s.name) else s.name.trim()).firstOrNull())?.let { it in choSel } == true) &&
            (query.isBlank() || s.name.contains(query.trim()) || s.grade.contains(query.trim()))
    }.sortedWith(compareBy<Student>({ gradeRank(it.grade) }, { it.name }))

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("① 받는 사람")
        Text("그룹을 누르면 그 그룹 사람들이 선택돼요. 학년 버튼은 그 학년 전체를 더하고, 아래 \"직접 고르기\"로 한 명씩 더하고 뺄 수 있어요.", color = Muted, fontSize = 13.sp)
        if (groups.isNotEmpty()) {
            Text("내 그룹", fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                groups.forEach { g ->
                    Pill("${g.name} ${g.studentIds.count { id -> active.any { it.id == id } }}명", groupId == g.id, 15.sp) {
                        groupId = g.id; groupName = g.name
                        kukSel = emptySet()
                        selected = g.studentIds.filter { id -> active.any { it.id == id } }.toSet()
                    }
                }
            }
        }
        Text("빠르게 선택", fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill("전체 원생", false, 15.sp) { selected = active.map { it.id }.toSet(); groupId = null }
            Pill("선택 해제", false, 15.sp) { selected = emptySet(); groupId = null; kukSel = emptySet() }
        }
        // 국기원 문자: 띠만 누르면 그 띠 아이들이 모두 선택 (여러 개 눌러도 돼요)
        Text("🥋 국기원 문자", fontWeight = FontWeight.Bold)
        // 12/7 다음 심사 대상: 국기원(3·6·9·12월) 1품 1급·2품 1급·3품 1급·빨검띠 / 줄넘기 주니어(매달) 1급·주니어 급
        val kukM = run { val m = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH) + 1; listOf(3, 6, 9, 12).firstOrNull { it > m } ?: 3 }
        val jrM = run { val m = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH) + 1; if (m == 12) 1 else m + 1 }
        val isKuk: (Student) -> Boolean = { st -> Belts.norm(st.belt) in Belts.KUKKIWON || Regex("[123]\\s*품\\s*1\\s*급|빨검|빨간\\s*검정").containsMatchIn(st.belt) }
        val isJr: (Student) -> Boolean = { st -> Regex("^1급$|주니어").containsMatchIn(st.jumpGrade.trim()) }
        var autoDone by remember { mutableStateOf(false) }
        LaunchedEffect(active.size) { if (!autoDone && active.isNotEmpty()) { autoDone = true; if (selected.isEmpty()) { tgSel = "kuk"; selected = active.filter(isKuk).map { it.id }.toSet() } } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill("${kukM}월 국기원 대상 ${active.count(isKuk)}명", tgSel == "kuk", 15.sp) {
                kukSel = emptySet(); groupId = null
                if (tgSel == "kuk") { tgSel = ""; selected = emptySet() } else { tgSel = "kuk"; selected = active.filter(isKuk).map { it.id }.toSet() }
            }
            Pill("${jrM}월 줄넘기 주니어 심사 대상 ${active.count(isJr)}명", tgSel == "jr", 15.sp) {
                kukSel = emptySet(); groupId = null
                if (tgSel == "jr") { tgSel = ""; selected = emptySet() } else { tgSel = "jr"; selected = active.filter(isJr).map { it.id }.toSet() }
            }
        }
        Text("띠를 누르면 그 띠 아이들이 모두 선택돼요. 여러 개 눌러도 되고, 다시 누르면 빠져요.", color = Muted, fontSize = 12.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Belts.KUKKIWON.forEach { b ->
                val n = active.count { Belts.norm(it.belt) == b }
                Pill("$b ${n}명", b in kukSel, 15.sp) {
                    val next = if (b in kukSel) kukSel - b else kukSel + b
                    kukSel = next; groupId = null; tgSel = ""
                    selected = active.filter { Belts.norm(it.belt) in next }.map { it.id }.toSet()
                }
            }
        }
        if (active.none { it.belt.isNotBlank() }) Text("⚠ 아직 띠가 들어간 원생이 없어요. [명단·형제] 탭 맨 위 '통합관리 띠 연동'에 비밀번호를 넣어 주세요.", color = OutOrange, fontSize = 12.sp)
        Text("선택됨: ${kids.size}명" + if (kids.isNotEmpty() && kids.size <= 8) " (${kids.joinToString(", ") { it.name }})" else "", fontWeight = FontWeight.Bold, color = Navy)

        // 학년 → 초성으로 찾기 (학년만, 초성만, 둘 다 가능 / 여러 개 눌러도 돼요)
        HorizontalDivider()
        Text("학년 · 띠 · 초성으로 찾기", fontWeight = FontWeight.Bold)
        Text("학년만, 초성만, 둘 다 눌러도 돼요. 아래 목록에서 사람을 고르면 선택에 더해지고, 조건을 바꿔도 이미 고른 사람은 그대로 남아요.", color = Muted, fontSize = 12.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            grades.forEach { g -> Pill(g, g in gradeSel, 15.sp) { gradeSel = if (g in gradeSel) gradeSel - g else gradeSel + g } }
            if (gradeSel.isNotEmpty()) Pill("학년 해제", false, 15.sp) { gradeSel = emptySet() }
        }
        if (belts.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            belts.forEach { b -> Pill(b, b in beltSel, 14.sp) { beltSel = if (b in beltSel) beltSel - b else beltSel + b } }
            if (beltSel.isNotEmpty()) Pill("띠 해제", false, 14.sp) { beltSel = emptySet() }
        }
        if (jumps.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("줄넘기", color = Muted, fontSize = 13.sp)
            jumps.forEach { g -> Pill(g, g in jumpSel, 14.sp) { jumpSel = if (g in jumpSel) jumpSel - g else jumpSel + g } }
            if (jumpSel.isNotEmpty()) Pill("줄넘기 해제", false, 14.sp) { jumpSel = emptySet() }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("초성 기준", color = Muted, fontSize = 13.sp)
            Pill("성(첫 글자)", !byGiven, 14.sp) { byGiven = false }
            Pill("이름(성 뺀)", byGiven, 14.sp) { byGiven = true }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CHO_LIST.forEach { c -> Pill(c, c in choSel, 15.sp) { choSel = if (c in choSel) choSel - c else choSel + c } }
            if (choSel.isNotEmpty()) Pill("초성 해제", false, 15.sp) { choSel = emptySet() }
        }
        OutlinedTextField(query, { query = it }, label = { Text("이름 검색 (선택)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("찾은 사람 ${shownPick.size}명", color = Muted, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = shownPick.isNotEmpty(), onClick = { selected = selected + shownPick.map { it.id }; groupId = null }) { Text("찾은 ${shownPick.size}명 모두 선택") }
            OutlinedButton(enabled = shownPick.isNotEmpty(), onClick = { selected = selected - shownPick.map { it.id }.toSet(); groupId = null }) { Text("모두 해제") }
        }
        shownPick.forEach { s ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (s.id in selected) Color(0xFFE0E7FF) else Color(0xFFF3F4F6))
                    .clickable { selected = if (s.id in selected) selected - s.id else selected + s.id }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = s.id in selected, onCheckedChange = { selected = if (it) selected + s.id else selected - s.id })
                Text(s.name, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text(s.grade, color = Muted)
                if (s.belt.isNotBlank()) { Spacer(Modifier.width(8.dp)); com.jungdo.attend.ui.BeltTag(s.belt) }
                if (s.jumpGrade.isNotBlank()) Text("  줄넘기 ${s.jumpGrade}", color = Muted, fontSize = 12.sp)
            }
        }
        HorizontalDivider()

        // 명단 저장 (그룹 이름은 저장 누를 때 정함)
        Text("이 선택을 그룹으로 저장 (국기원 심사, 줄넘기, 현장체험학습, 특강 …)", fontWeight = FontWeight.Bold)
        Button(enabled = selected.isNotEmpty(), onClick = { dlgName = groupName; saveDlg = true }, modifier = Modifier.fillMaxWidth()) {
            Text("명단 저장 (${selected.size}명)")
        }
        Text("저장할 때 그룹 이름을 정해요. 같은 이름이 있으면 그 그룹을 덮어써요. 명단이 바뀌어도 퇴관한 아이는 자동으로 빠져요.", color = Muted, fontSize = 12.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            msg?.let { Text(it, color = OkGreen, modifier = Modifier.weight(1f)) } ?: Spacer(Modifier.weight(1f))
            if (groupId != null && groups.any { it.id == groupId }) TextButton(onClick = { delGroup = true }) { Text("이 그룹 삭제", color = BadRed) }
        }

        HorizontalDivider()
        SectionTitle("② 문자 쓰기")
        Text("{이름} 아이 이름(성 뺀 이름, 형제면 '윤우, 서연')  {성명} 전체 이름  {호칭} 어머님/아버님  {날짜}", color = Muted, fontSize = 13.sp)
        OutlinedTextField(text, { text = it }, label = { Text("문자 내용 (예: {호칭}, {이름} 국기원 심사는 12월 7일 오전 9시입니다)") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 130.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("등록된 번호 모두에게", fontWeight = FontWeight.Bold)
                Text(if (allPhones) "어머님·아버님 등 번호마다 1통씩" else "대표 번호(첫 번째) 1개에만", color = Muted, fontSize = 13.sp)
            }
            Switch(allPhones, { allPhones = it })
        }
        if (text.isNotBlank() && items.isNotEmpty()) {
            val sample = items.first()
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFEF9C3)).padding(12.dp)) {
                Text("미리보기 (${sample.names}) · ${sample.text.length}자 · 문자 ${Messages.smsCount(sample.text)}통", color = Muted, fontSize = 13.sp)
                Text(sample.text, fontSize = 16.sp)
            }
            Text("받는 번호 ${items.size}곳 (아이 ${kids.size}명). 같은 번호(형제)는 1통만 가요.", fontWeight = FontWeight.Bold)
        }
        if (noPhone.isNotEmpty()) Text("⚠ 번호가 없어 못 보내는 아이: ${noPhone.joinToString(", ")}", color = OutOrange, fontSize = 13.sp)
        if (!running) Text("⚠ 문자 서버가 꺼져 있어요. [상태·기록]에서 서버를 켜면 그때부터 보내져요.", color = OutOrange, fontSize = 13.sp)
        Button(enabled = text.isNotBlank() && items.isNotEmpty(), onClick = { confirm = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("보내기 (${items.size}곳)", fontSize = 17.sp)
        }
        Text("출석 문자(등원·하원)가 먼저 나가고 단체 문자는 그 사이사이에 한 통씩 천천히 나가요. 폰이 30건 넘게 보낼 때 뜨는 허용 창이 나오면 \"항상 허용\"을 누르세요.", color = Muted, fontSize = 12.sp)

        HorizontalDivider()
        SectionTitle("③ 보낸 기록")
        if (jobs.isEmpty()) Text("아직 보낸 단체 문자가 없어요.", color = Muted)
        jobs.forEach { j -> JobCard(j) }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("${items.size}곳에 보낼까요?") },
            text = { Text("아이 ${kids.size}명 · 한 곳당 문자 ${Messages.smsCount(items.firstOrNull()?.text ?: "")}통\n\n" + (items.firstOrNull()?.text ?: "")) },
            confirmButton = {
                Button(onClick = {
                    val gName = groups.firstOrNull { it.id == groupId }?.name
                        ?: if (kukSel.isNotEmpty()) "국기원 문자(${kukSel.joinToString("·")})" else "직접 선택 ${kids.size}명"
                    Bulk.create("$gName · ${text.trim().take(15)}", items)
                    confirm = false; text = ""; msg = "보내기 목록에 올렸어요 ✔ 아래 [보낸 기록]에서 진행 상황을 볼 수 있어요"
                }) { Text("보내기") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("취소") } },
        )
    }
    if (saveDlg) {
        val nm = dlgName.trim()
        val same = groups.firstOrNull { it.name == nm }
        AlertDialog(
            onDismissRequest = { saveDlg = false },
            title = { Text("그룹 이름을 정해 주세요") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(dlgName, { dlgName = it }, label = { Text("그룹 이름 (예: 국기원 심사)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("${selected.size}명을 저장해요." + if (same != null) "\n⚠ 같은 이름의 그룹이 있어요. 저장하면 그 그룹을 덮어써요." else "", color = if (same != null) OutOrange else Muted, fontSize = 13.sp)
                    if (groups.isNotEmpty()) {
                        Text("이미 있는 그룹 (누르면 이름이 들어가요)", color = Muted, fontSize = 12.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            groups.forEach { g -> Pill(g.name, g.name == nm, 14.sp) { dlgName = g.name } }
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = nm.isNotBlank() && selected.isNotEmpty(), onClick = {
                    groupId = Bulk.saveGroup(same?.id, nm, active.filter { it.id in selected }.map { it.id })
                    groupName = nm
                    msg = if (same != null) "'$nm' 그룹을 ${selected.size}명으로 바꿔 저장했어요 ✔" else "'$nm' 그룹을 만들었어요 ✔ (${selected.size}명)"
                    saveDlg = false
                }) { Text("저장") }
            },
            dismissButton = { TextButton(onClick = { saveDlg = false }) { Text("취소") } },
        )
    }
    if (delGroup) {
        val g = groups.firstOrNull { it.id == groupId }
        AlertDialog(
            onDismissRequest = { delGroup = false },
            title = { Text("'${g?.name}' 그룹을 삭제할까요?") },
            text = { Text("그룹 묶음만 지워져요. 원생 명단은 그대로예요.") },
            confirmButton = {
                Button(colors = ButtonDefaults.buttonColors(containerColor = BadRed), onClick = {
                    g?.let { Bulk.deleteGroup(it.id) }; groupId = null; groupName = ""; delGroup = false
                }) { Text("삭제") }
            },
            dismissButton = { TextButton(onClick = { delGroup = false }) { Text("취소") } },
        )
    }
}

@Composable
private fun JobCard(j: BulkJob) {
    var open by remember { mutableStateOf(false) }
    val total = j.items.size
    val done = j.results.size
    val failed = j.failedIdx.size
    val state = when { j.status == BulkStatus.DONE -> "완료"; j.status == BulkStatus.SENDING -> "보내는 중"; else -> "대기" }
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(12.dp), modifier = Modifier.clickable { open = !open }) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(j.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text(state, color = if (j.status == BulkStatus.DONE) OkGreen else OutOrange, fontWeight = FontWeight.Bold)
            }
            Text("${dayLabel(Repo.dayOf(j.createdMs))} ${Repo.timeText(j.createdMs)} · 성공 ${j.sent} / ${total}" + if (failed > 0) " · 실패 $failed" else "", color = if (failed > 0) BadRed else Muted, fontSize = 13.sp)
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFE5E7EB))) {
                Box(Modifier.fillMaxWidth(if (total == 0) 0f else done.toFloat() / total).height(8.dp).background(if (failed > 0) OutOrange else Navy))
            }
            if (failed > 0 && j.status == BulkStatus.DONE) {
                OutlinedButton(onClick = { Bulk.retryFailed(j) }) { Text("실패 ${failed}건만 다시 보내기") }
            }
            if (open) {
                HorizontalDivider()
                j.items.firstOrNull()?.let { Text(it.text, fontSize = 14.sp, color = Muted) }
                j.items.forEachIndexed { i, it ->
                    val r = j.results[i]
                    Row {
                        Text(when { r == null -> "…"; r == "OK" -> "✔"; else -> "✖" }, modifier = Modifier.width(24.dp), color = if (r != null && r != "OK") BadRed else Muted)
                        Text("${it.names} · ${Repo.prettyPhone(it.phone)}" + if (r != null && r != "OK") "\n   $r" else "", fontSize = 13.sp)
                    }
                }
                if (j.status == BulkStatus.DONE) TextButton(onClick = { Bulk.delete(j.id) }) { Text("이 기록 삭제", color = BadRed) }
            }
        }
    }
}

private val CHO_ALL = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
private val CHO_LIST = listOf("ㄱ", "ㄴ", "ㄷ", "ㄹ", "ㅁ", "ㅂ", "ㅅ", "ㅇ", "ㅈ", "ㅊ", "ㅋ", "ㅌ", "ㅍ", "ㅎ")

/** 글자의 초성 (ㄲ→ㄱ, ㄸ→ㄷ, ㅃ→ㅂ, ㅆ→ㅅ, ㅉ→ㅈ 로 묶음). 한글이 아니면 null */
private fun choOf(c: Char?): String? {
    if (c == null || c !in '가'..'힣') return null
    return when (val ch = CHO_ALL[(c - '가') / 588]) {
        'ㄲ' -> "ㄱ"; 'ㄸ' -> "ㄷ"; 'ㅃ' -> "ㅂ"; 'ㅆ' -> "ㅅ"; 'ㅉ' -> "ㅈ"
        else -> ch.toString()
    }
}
