package com.jungdo.attend.server

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import com.google.firebase.firestore.FieldValue
import com.jungdo.attend.data.Bulk
import com.jungdo.attend.data.Inbox
import com.jungdo.attend.data.InboxKind
import com.jungdo.attend.data.Repo
import com.jungdo.attend.data.Student
import com.jungdo.attend.data.StudentStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 폰 문자함 전체 → PC [💬 문자]
 *  · 받은 문자 + 내가 직접 보낸(답장한) 문자를 모두 Firestore inbox 에 올려요 (dir = "in" / "out")
 *  · 출결·단체·사유 답장처럼 '이 앱이 보낸 문자'는 빼요 (PC 에는 이미 따로 있어요)
 *  · 처음 한 번은 받은 문자 1년치, 보낸 문자 2주치를 가져오고, 그 뒤로는 새로 생긴 것만 올려요
 *  · 12/7: 매번 3일(보낸 문자는 2시간) 겹쳐 다시 읽어서 늦게 들어온 문자도 놓치지 않아요 · 내가 보낸 긴 문자(MMS)도 올려요
 *  · 같은 문자는 두 번 올라가지 않아요 (문서 번호가 문자 내용으로 정해짐)
 */
object SmsSync {
    private const val SP = "smssync"
    private const val FIRST_IN_DAYS = 365L     // 처음 가져올 받은 문자 기간
    private const val FIRST_OUT_DAYS = 14L     // 처음 가져올 보낸 문자 기간 (그 전 것은 출결 문자와 구분이 안 돼서)
    private const val MAX_PER_RUN = 3000
    private const val DAY_MS = 86_400_000L
    private const val SAME_WINDOW_MS = 15 * 60_000L
    /** 12/7: 매번 마지막으로 읽은 시각보다 3일 앞부터 다시 훑어요.
     *  예전엔 '마지막 시각 이후'만 읽어서, 늦게 도착한 문자(날짜가 보낸 시각으로 찍히는 문자)나
     *  '보내는 중'이었다가 나중에 '보냄'으로 바뀐 문자는 영영 안 올라갔어요. 겹치는 건 이미 올린 것과 비교해서 빼요 */
    private const val OVERLAP_MS = 3 * 86_400_000L
    private const val FIRST_MMS_DAYS = 90L
    /** 보낸 문자는 2시간만 겹쳐 읽어요 ('보내는 중' → '보냄' 으로 바뀌는 시간 정도). 더 길면 출결 문자 장부 밖이라 섞여 들어올 수 있어요 */
    private const val OUT_OVERLAP_MS = 2 * 3_600_000L

    private val busy = AtomicBoolean(false)
    fun isBusy() = busy.get()
    /** 12/15 지난 문자 가져오기 결과: 폰 문자함에서 찾은 받은 문자 수 (SMS · MMS) */
    @Volatile var rangeSms = 0; @Volatile var rangeMms = 0
    /** 12/28 삼성 메시지의 채팅+(RCS) 보관함. 처음 한 번 1년치, 그 뒤로는 3일 겹쳐 새 것만. 읽은 수와 못 읽은 이유를 PC 에 알려요 */
    private val IM_URI = android.net.Uri.parse("content://im/chat")
    private const val FIRST_IM_DAYS = 365L
    @Volatile var imState = ""; @Volatile var rangeIm = 0

    /** 12/3: PC 에 보여 줄 문자 폰 상태 (권한 · 마지막 동기화 · 폰 문자함의 가장 최근 문자 시각) */
    @Volatile var lastRunAt = 0L; @Volatile var lastResult = 0; @Volatile var newestSms = 0L; @Volatile var newestMms = 0L; @Volatile var lastErr = ""
    fun health(ctx: Context): Map<String, Any?> {
        val a = ctx.applicationContext
        val def = runCatching { Telephony.Sms.getDefaultSmsPackage(a) }.getOrNull() ?: ""
        return mapOf(
            "smsRead" to (a.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED),
            "smsRecv" to (a.checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED),
            "syncAt" to lastRunAt, "syncN" to lastResult, "newestSms" to maxOf(newestSms, newestMms), "syncErr" to lastErr, "im" to imState, "smsApp" to def,
            // 12/23: 채팅+ 문자를 읽는 알림 허용 · 연락처 허용 상태도 PC 에 알려요
            "notiOn" to MsgNotiListener.enabled(a), "notiAt" to MsgNotiListener.lastAt, "contactOn" to (a.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED),
        )
    }

    private fun sp(ctx: Context) = ctx.getSharedPreferences(SP, Context.MODE_PRIVATE)
    private fun norm(body: String) = body.filter { !it.isWhitespace() }
    private fun key(kind: String, phone: String, body: String) = "$kind|${Repo.normalizePhone(phone)}|${norm(body).hashCode()}"

    /** 이 앱이 직접 보낸(out) / 받아서 이미 기록한(in) 문자 장부 — 동기화 때 건너뛰기 위해 최근 2000건만 기억 */
    @Synchronized
    fun note(ctx: Context, kind: String, phone: String, body: String, at: Long = System.currentTimeMillis()) {
        val p = sp(ctx.applicationContext)
        val lines = (p.getString("ledger", "") ?: "").split('\n').filter { it.isNotBlank() }.takeLast(1999)
        p.edit().putString("ledger", (lines + "${key(kind, phone, body)}|$at").joinToString("\n")).apply()
    }

    private fun loadLedger(ctx: Context): Map<String, List<Long>> {
        val m = HashMap<String, MutableList<Long>>()
        (sp(ctx).getString("ledger", "") ?: "").split('\n').forEach { ln ->
            val i = ln.lastIndexOf('|'); if (i <= 0) return@forEach
            val t = ln.substring(i + 1).toLongOrNull() ?: return@forEach
            m.getOrPut(ln.substring(0, i)) { ArrayList() }.add(t)
        }
        return m
    }

    private fun sha(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(24)

    private class Row(val dir: String, val phone: String, val at: Long, val body: String, val chat: Boolean = false)
    /** 올렸거나 이미 서버에 있던 문서 번호를 최근 4000개 기억 (겹쳐 읽을 때 서버에 다시 묻지 않게) */
    private fun rememberKnown(p: android.content.SharedPreferences, ids: List<String>) {
        if (ids.isEmpty()) return
        val all = (p.getString("known", "") ?: "").split('\n').filter { it.isNotBlank() } + ids
        p.edit().putString("known", all.takeLast(4000).joinToString("\n")).apply()
    }
    private fun docId(r: Row) = "h" + sha(r.dir + "|" + r.phone + "|" + r.at + "|" + r.body)

    /** MMS 글자 인코딩 번호 → 글자셋 (EUC-KR 로 온 긴 문자가 깨지지 않게) */
    private fun charsetOf(mib: Int): java.nio.charset.Charset = runCatching {
        when (mib) { 38 -> charset("EUC-KR"); 1000 -> Charsets.UTF_16; 3 -> Charsets.US_ASCII; 4 -> Charsets.ISO_8859_1; else -> Charsets.UTF_8 }
    }.getOrDefault(Charsets.UTF_8)

    /** 새 문자를 올리고 올린 건수를 돌려줘요. 권한이 없으면 -1 */
    /** 12/15 지난 문자 가져오기: rangeFrom~rangeTo 사이 받은 문자(SMS · MMS)만 다시 훑어서 없는 것만 올려요. 평소 기록(mark)은 안 건드려요 */
    suspend fun run(ctx: Context, students: List<Student>, rangeFrom: Long? = null, rangeTo: Long? = null): Int = withContext(Dispatchers.IO) {
        val range = rangeFrom != null && rangeTo != null
        if (range) { rangeSms = 0; rangeMms = 0; rangeIm = 0 }
        val app = ctx.applicationContext
        if (app.checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) { lastRunAt = System.currentTimeMillis(); lastResult = -1; lastErr = "문자 읽기 권한 없음"; return@withContext -1 }
        if (!busy.compareAndSet(false, true)) return@withContext 0
        try {
            lastErr = ""
            val p = sp(app); val now = System.currentTimeMillis()
            val first = !p.contains("mark")
            val mark = p.getLong("mark", 0L)
            val inFrom = if (range) rangeFrom!! else if (first) now - FIRST_IN_DAYS * DAY_MS else mark - OVERLAP_MS
            val inTo = if (range) rangeTo!! else Long.MAX_VALUE
            val outFrom = if (first) now - FIRST_OUT_DAYS * DAY_MS else maxOf(mark - OUT_OVERLAP_MS, p.getLong("outStart", 0L))
            if (first && !range) p.edit().putLong("outStart", outFrom).apply()
            val ledger = loadLedger(app)

            // 처음 한 번: 예전에 이 앱이 보낸 출결·단체 문자(문자함에 같이 남아 있음)를 내용으로 알아내서 빼요
            val appBodies = HashSet<Int>()
            if (first && !range) runCatching {
                Repo.events().whereGreaterThanOrEqualTo("day", Repo.dayOf(outFrom)).get().await().documents
                    .forEach { d -> d.getString("message")?.let { appBodies += norm(it).hashCode() } }
                Bulk.col().get().await().documents.forEach { d ->
                    (d.get("items") as? List<*>)?.forEach { (it as? Map<*, *>)?.get("t")?.let { t -> appBodies += norm(t.toString()).hashCode() } }
                }
            }

            val rows = ArrayList<Row>()
            var lastSeen = mark
            app.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.BODY, Telephony.Sms.TYPE),
                "${Telephony.Sms.DATE} > ? AND ${Telephony.Sms.DATE} < ? AND ${Telephony.Sms.TYPE} IN (1,2)", arrayOf(inFrom.toString(), inTo.toString()),
                "${Telephony.Sms.DATE} ASC",
            )?.use { c ->
                while (c.moveToNext() && rows.size < MAX_PER_RUN) {
                    val at = c.getLong(1); lastSeen = maxOf(lastSeen, at)
                    val body = (c.getString(2) ?: "").trim()
                    val out = c.getInt(3) == 2
                    if (range && out) continue                                              // 지난 문자 가져오기는 받은 문자만
                    val phone = Repo.normalizePhone(c.getString(0) ?: "")
                    if (phone.length < 9 || body.isBlank()) continue                       // 인증번호 같은 짧은 번호 제외
                    if (body.contains("(광고)") || body.contains("무료수신거부")) continue
                    if (range) rangeSms++
                    val kind = if (out) "out" else "in"
                    if (!range && ledger[key(kind, phone, body)]?.any { kotlin.math.abs(it - at) <= SAME_WINDOW_MS } == true) continue
                    if (out) {
                        if (at < outFrom) continue
                        if (first && norm(body).hashCode() in appBodies) continue          // 예전 출결·단체 문자
                    }
                    rows += Row(kind, phone, at, body)
                }
            }

            // 가장 최근 문자 시각 (PC 에서 '폰엔 문자가 오는데 안 올라오나?' 확인용)
            runCatching { app.contentResolver.query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms.DATE), "${Telephony.Sms.TYPE} = 1", null, "${Telephony.Sms.DATE} DESC LIMIT 1")?.use { c -> if (c.moveToFirst()) newestSms = c.getLong(0) } }

            // 12/3: 긴 문자 · 사진 문자 · 단체 문자(MMS)도 올려요
            // 12/7: 내가 폰에서 직접 보낸 긴 답장(한글 70자 넘으면 MMS 로 가요)도 올려요 — 예전엔 받은 MMS 만 올라갔어요
            val mmark = p.getLong("mmark", 0L)
            val outMmsNew = !p.getBoolean("mmsOutV", false)                               // 이번 업데이트 처음: 내가 보낸 MMS 2주치 한 번 가져오기
            val mFrom = if (range) rangeFrom!! else minOf(if (mmark == 0L) now - FIRST_MMS_DAYS * DAY_MS else mmark - OVERLAP_MS, if (outMmsNew) now - FIRST_OUT_DAYS * DAY_MS else Long.MAX_VALUE)
            var mLast = mmark
            runCatching {
                app.contentResolver.query(android.net.Uri.parse("content://mms"), arrayOf("_id", "date", "msg_box"),
                    "date > ? AND date < ? AND msg_box IN (1,2)", arrayOf((mFrom / 1000).toString(), (if (range) inTo / 1000 else 99_999_999_999L).toString()), "date ASC")?.use { c ->
                    while (c.moveToNext() && rows.size < MAX_PER_RUN) {
                        val id = c.getLong(0); val at = c.getLong(1) * 1000L; val out = c.getInt(2) == 2
                        mLast = maxOf(mLast, at); if (!out) newestMms = maxOf(newestMms, at)
                        if (range && out) continue
                        if (!range && !out && mmark != 0L && at < mmark - OVERLAP_MS) continue           // 받은 MMS 는 원래 범위만
                        // 받은 문자는 보낸 사람(137), 보낸 문자는 받는 사람(151 · 여러 명일 수 있음)
                        val addrs = ArrayList<String>()
                        app.contentResolver.query(android.net.Uri.parse("content://mms/$id/addr"), arrayOf("address"), "type = ?", arrayOf(if (out) "151" else "137"), null)?.use { a ->
                            while (a.moveToNext()) Repo.normalizePhone(a.getString(0) ?: "").takeIf { it.length >= 9 && it !in addrs }?.let { addrs += it }
                        }
                        if (addrs.isEmpty()) continue
                        val sb = StringBuilder()
                        app.contentResolver.query(android.net.Uri.parse("content://mms/part"), arrayOf("_id", "ct", "text", "chset"), "mid = ?", arrayOf(id.toString()), null)?.use { pc ->
                            while (pc.moveToNext()) {
                                if (pc.getString(1) != "text/plain") continue
                                val t = pc.getString(2) ?: runCatching {
                                    app.contentResolver.openInputStream(android.net.Uri.parse("content://mms/part/" + pc.getLong(0)))?.use { it.readBytes().toString(charsetOf(pc.getInt(3))) }
                                }.getOrNull() ?: ""
                                if (t.isNotBlank()) { if (sb.isNotEmpty()) sb.append('\n'); sb.append(t) }
                            }
                        }
                        val body = sb.toString().trim().ifBlank { "(사진 · 파일 문자)" }
                        if (body.contains("(광고)") || body.contains("무료수신거부")) continue
                        val kind = if (out) "out" else "in"
                        if (out && first && norm(body).hashCode() in appBodies) continue
                        if (range) rangeMms++
                        addrs.forEach { phone ->
                            if (!range && ledger[key(kind, phone, body)]?.any { kotlin.math.abs(it - at) <= SAME_WINDOW_MS } == true) return@forEach
                            rows += Row(kind, phone, at, body)
                        }
                    }
                }
            }.onFailure { lastErr = "MMS: " + (it.message ?: "") }

            // 12/28 채팅+(RCS): 예전에는 알림으로만 읽어서 12/15 전 것과 내가 보낸 것이 PC 에 없었어요
            val imark = p.getLong("imark", 0L)
            var imLast = imark
            runCatching {
                val from = if (range) rangeFrom!! else if (imark == 0L) now - FIRST_IM_DAYS * DAY_MS else imark - OVERLAP_MS
                app.contentResolver.query(IM_URI, null, "date > ?", arrayOf(from.toString()), "date ASC").use { c ->
                    if (c == null) { imState = "보관함 없음"; return@use }
                    fun col(vararg n: String) = n.firstNotNullOfOrNull { k -> c.getColumnIndex(k).takeIf { it >= 0 } } ?: -1
                    val cA = col("address", "remote_uri"); val cD = col("date"); val cB = col("body"); val cT = col("type")
                    if (cA < 0 || cD < 0 || cB < 0 || cT < 0) { imState = "모르는 모양: " + c.columnNames.joinToString(",").take(300); return@use }
                    var n = 0
                    while (c.moveToNext() && rows.size < MAX_PER_RUN) {
                        val at = c.getLong(cD).let { if (it in 1L..99_999_999_999L) it * 1000L else it }
                        if (at >= inTo) continue
                        imLast = maxOf(imLast, at)
                        val type = c.getInt(cT); if (type != 1 && type != 2) continue
                        val out = type == 2
                        if (range && out) continue
                        val addr = c.getString(cA) ?: ""
                        if (addr.contains("bot", true) || addr.contains(',') || addr.contains(';')) continue       // 기업 알림 · 단체 채팅
                        val phone = Repo.normalizePhone(addr); if (phone.length !in 9..12) continue
                        val raw = (c.getString(cB) ?: "").trim()
                        val body = if (raw.isBlank() || raw.startsWith("{") || raw.startsWith("<")) "(사진 · 파일 문자)" else raw
                        if (body.contains("(광고)") || body.contains("무료수신거부")) continue
                        n++; if (range) rangeIm++
                        val kind = if (out) "out" else "in"
                        if (!range && ledger[key(kind, phone, body)]?.any { kotlin.math.abs(it - at) <= SAME_WINDOW_MS } == true) continue
                        rows += Row(kind, phone, at, body, true)
                    }
                    imState = "읽음 $n"
                }
            }.onFailure { imState = "못 읽음: " + (it.message ?: it.javaClass.simpleName).take(200) }

            // 12/7: 이미 올라가 있는 문자는 다시 안 올려요 (겹쳐 읽은 부분 · 앱을 새로 깔았을 때)
            //  · 같은 문서를 다시 쓰면 '처리 완료'·답장 기록이 지워지니까 아예 건너뛰어요
            //  · 문자가 올 때 바로 올린 것(문서 번호가 달라요)은 번호+내용+15분 안이면 같은 문자로 봐요
            val hitMax = rows.size >= MAX_PER_RUN
            val known = (p.getString("known", "") ?: "").split('\n').filter { it.isNotBlank() }.toHashSet()
            if (!range) rows.removeAll { docId(it) in known }   // 지난 문자 가져오기는 PC(서버)에 실제로 있는지만 봐요                                          // 폰이 기억하는 '이미 올린 문자' 먼저 빼고
            val skipped = ArrayList<String>()
            if (rows.isNotEmpty()) {                                                       // 남은 게 있을 때만 서버에 물어봐요 (읽기 횟수 아끼기)
                val minAt = rows.minOf { it.at } - SAME_WINDOW_MS
                val have = HashSet<String>(); val near = HashMap<String, MutableList<Long>>()
                Inbox.col().whereGreaterThanOrEqualTo("at", minAt).get().await().documents.forEach { d ->
                    have += d.id
                    val dir = d.getString("dir") ?: "in"
                    // 알림으로 올린 채팅+ 문자는 보낸 사람이 번호 대신 이름일 수 있어서 내용만으로도 찾아요
                    if (dir == "in" && Repo.normalizePhone(d.getString("from") ?: "").length < 9) near.getOrPut(key("name", "", d.getString("body") ?: "")) { ArrayList() }.add(d.getLong("at") ?: 0L)
                    near.getOrPut(key(dir, d.getString("from") ?: "", d.getString("body") ?: "")) { ArrayList() }.add(d.getLong("at") ?: 0L)
                }
                rows.removeAll { r ->
                    (docId(r) in have || near[key(r.dir, r.phone, r.body)]?.any { kotlin.math.abs(it - r.at) <= SAME_WINDOW_MS } == true ||
                        (r.chat && r.dir == "in" && near[key("name", "", r.body)]?.any { kotlin.math.abs(it - r.at) <= SAME_WINDOW_MS } == true)).also { if (it) skipped += docId(r) }
                }
            }

            var uploaded = 0
            for (chunk in rows.sortedBy { it.at }.chunked(300)) {
                val batch = Repo.db.batch()
                chunk.forEach { r ->
                    val matched = students.filter { s -> s.status != StudentStatus.LEFT && s.phones.any { Repo.normalizePhone(it) == r.phone } }
                    val lb = matched.firstOrNull()?.let { s -> s.phoneLabel(s.phones.indexOfFirst { Repo.normalizePhone(it) == r.phone }) } ?: ""
                    val out = r.dir == "out"
                    batch.set(Inbox.col().document(docId(r)), mapOf(
                        "day" to Repo.dayOf(r.at), "at" to r.at, "from" to r.phone, "body" to r.body,
                        "studentIds" to matched.map { it.id }, "names" to matched.joinToString(", ") { it.name },
                        "label" to lb, "kind" to if (matched.isEmpty()) InboxKind.UNKNOWN else InboxKind.OTHER,
                        "dir" to r.dir, "src" to "sync",
                        "handled" to (out || range || r.at < now - DAY_MS),                             // 최근 하루 안에 온 문자만 '안 읽음'
                        "createdAt" to FieldValue.serverTimestamp(),
                        // 지난 채팅+ 문자를 한꺼번에 올릴 때 옛 결석이 저절로 들어가 수련비가 바뀌지 않게
                    ) + (if (r.chat) mapOf("via" to "채팅+") else emptyMap()) + (if (r.chat && r.at < now - DAY_MS) mapOf("absAutoOff" to true) else emptyMap()))
                }
                batch.commit().await()
                uploaded += chunk.size
                rememberKnown(p, chunk.map { docId(it) })
            }
            rememberKnown(p, skipped)
            if (!range) p.edit().putLong("mark", if (!hitMax) maxOf(lastSeen, if (first) now else mark) else lastSeen).putLong("mmark", maxOf(mLast, mmark, mFrom)).putBoolean("mmsOutV", true).putLong("imark", imLast).apply()   // 올린 데까지 기억
            if (!range) { lastRunAt = System.currentTimeMillis(); lastResult = uploaded }
            uploaded
        } finally { busy.set(false) }
    }
}
