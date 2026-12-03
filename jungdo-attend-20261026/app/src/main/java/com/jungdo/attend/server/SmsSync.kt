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
 *  · 같은 문자는 두 번 올라가지 않아요 (문서 번호가 문자 내용으로 정해짐)
 */
object SmsSync {
    private const val SP = "smssync"
    private const val FIRST_IN_DAYS = 365L     // 처음 가져올 받은 문자 기간
    private const val FIRST_OUT_DAYS = 14L     // 처음 가져올 보낸 문자 기간 (그 전 것은 출결 문자와 구분이 안 돼서)
    private const val MAX_PER_RUN = 3000
    private const val DAY_MS = 86_400_000L
    private const val SAME_WINDOW_MS = 15 * 60_000L

    private val busy = AtomicBoolean(false)

    /** 12/3: PC 에 보여 줄 문자 폰 상태 (권한 · 마지막 동기화 · 폰 문자함의 가장 최근 문자 시각) */
    @Volatile var lastRunAt = 0L; @Volatile var lastResult = 0; @Volatile var newestSms = 0L; @Volatile var newestMms = 0L; @Volatile var lastErr = ""
    fun health(ctx: Context): Map<String, Any?> {
        val a = ctx.applicationContext
        val def = runCatching { Telephony.Sms.getDefaultSmsPackage(a) }.getOrNull() ?: ""
        return mapOf(
            "smsRead" to (a.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED),
            "smsRecv" to (a.checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED),
            "syncAt" to lastRunAt, "syncN" to lastResult, "newestSms" to maxOf(newestSms, newestMms), "syncErr" to lastErr, "smsApp" to def,
        )
    }

    private fun sp(ctx: Context) = ctx.getSharedPreferences(SP, Context.MODE_PRIVATE)
    private fun norm(body: String) = body.filter { !it.isWhitespace() }
    private fun key(kind: String, phone: String, body: String) = "$kind|${Repo.normalizePhone(phone)}|${norm(body).hashCode()}"

    /** 이 앱이 직접 보낸(out) / 받아서 이미 기록한(in) 문자 장부 — 동기화 때 건너뛰기 위해 최근 800건만 기억 */
    @Synchronized
    fun note(ctx: Context, kind: String, phone: String, body: String, at: Long = System.currentTimeMillis()) {
        val p = sp(ctx.applicationContext)
        val lines = (p.getString("ledger", "") ?: "").split('\n').filter { it.isNotBlank() }.takeLast(799)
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

    private class Row(val dir: String, val phone: String, val at: Long, val body: String)

    /** 새 문자를 올리고 올린 건수를 돌려줘요. 권한이 없으면 -1 */
    suspend fun run(ctx: Context, students: List<Student>): Int = withContext(Dispatchers.IO) {
        val app = ctx.applicationContext
        if (app.checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) { lastRunAt = System.currentTimeMillis(); lastResult = -1; lastErr = "문자 읽기 권한 없음"; return@withContext -1 }
        if (!busy.compareAndSet(false, true)) return@withContext 0
        try {
            val p = sp(app); val now = System.currentTimeMillis()
            val first = !p.contains("mark")
            val mark = p.getLong("mark", 0L)
            val inFrom = if (first) now - FIRST_IN_DAYS * DAY_MS else mark
            val outFrom = if (first) now - FIRST_OUT_DAYS * DAY_MS else mark
            val ledger = loadLedger(app)

            // 처음 한 번: 예전에 이 앱이 보낸 출결·단체 문자(문자함에 같이 남아 있음)를 내용으로 알아내서 빼요
            val appBodies = HashSet<Int>()
            if (first) runCatching {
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
                "${Telephony.Sms.DATE} > ? AND ${Telephony.Sms.TYPE} IN (1,2)", arrayOf(inFrom.toString()),
                "${Telephony.Sms.DATE} ASC",
            )?.use { c ->
                while (c.moveToNext() && rows.size < MAX_PER_RUN) {
                    val at = c.getLong(1); lastSeen = maxOf(lastSeen, at)
                    val body = (c.getString(2) ?: "").trim()
                    val out = c.getInt(3) == 2
                    val phone = Repo.normalizePhone(c.getString(0) ?: "")
                    if (phone.length < 9 || body.isBlank()) continue                       // 인증번호 같은 짧은 번호 제외
                    if (body.contains("(광고)") || body.contains("무료수신거부")) continue
                    val kind = if (out) "out" else "in"
                    if (ledger[key(kind, phone, body)]?.any { kotlin.math.abs(it - at) <= SAME_WINDOW_MS } == true) continue
                    if (out) {
                        if (at < outFrom) continue
                        if (first && norm(body).hashCode() in appBodies) continue          // 예전 출결·단체 문자
                    }
                    rows += Row(kind, phone, at, body)
                }
            }

            // 가장 최근 문자 시각 (PC 에서 '폰엔 문자가 오는데 안 올라오나?' 확인용)
            runCatching { app.contentResolver.query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms.DATE), "${Telephony.Sms.TYPE} = 1", null, "${Telephony.Sms.DATE} DESC LIMIT 1")?.use { c -> if (c.moveToFirst()) newestSms = c.getLong(0) } }

            // 12/3: 긴 문자 · 사진 문자 · 단체 문자(MMS)도 올려요 — 예전엔 일반 문자(SMS)만 올라갔어요
            val mmark = p.getLong("mmark", 0L)
            val mFrom = if (mmark == 0L) now - 30 * DAY_MS else mmark
            var mLast = mmark
            runCatching {
                app.contentResolver.query(android.net.Uri.parse("content://mms"), arrayOf("_id", "date", "msg_box"),
                    "date > ? AND msg_box = 1", arrayOf((mFrom / 1000).toString()), "date ASC")?.use { c ->
                    while (c.moveToNext() && rows.size < MAX_PER_RUN) {
                        val id = c.getLong(0); val at = c.getLong(1) * 1000L; mLast = maxOf(mLast, at); newestMms = maxOf(newestMms, at)
                        var from = ""
                        app.contentResolver.query(android.net.Uri.parse("content://mms/$id/addr"), arrayOf("address", "type"), "type = 137", null, null)?.use { a -> if (a.moveToFirst()) from = a.getString(0) ?: "" }
                        val sb = StringBuilder()
                        app.contentResolver.query(android.net.Uri.parse("content://mms/part"), arrayOf("_id", "ct", "text"), "mid = ?", arrayOf(id.toString()), null)?.use { pc ->
                            while (pc.moveToNext()) {
                                if (pc.getString(1) != "text/plain") continue
                                val t = pc.getString(2) ?: runCatching { app.contentResolver.openInputStream(android.net.Uri.parse("content://mms/part/" + pc.getLong(0)))?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull() ?: ""
                                if (t.isNotBlank()) { if (sb.isNotEmpty()) sb.append('\n'); sb.append(t) }
                            }
                        }
                        val phone = Repo.normalizePhone(from); val body = sb.toString().trim().ifBlank { "(사진 · 파일 문자)" }
                        if (phone.length < 9) continue
                        if (body.contains("(광고)") || body.contains("무료수신거부")) continue
                        if (ledger[key("in", phone, body)]?.any { kotlin.math.abs(it - at) <= SAME_WINDOW_MS } == true) continue
                        rows += Row("in", phone, at, body)
                    }
                }
            }.onFailure { lastErr = "MMS: " + (it.message ?: "") }

            var uploaded = 0
            for (chunk in rows.sortedBy { it.at }.chunked(300)) {
                val batch = Repo.db.batch()
                chunk.forEach { r ->
                    val matched = students.filter { s -> s.status != StudentStatus.LEFT && s.phones.any { Repo.normalizePhone(it) == r.phone } }
                    val lb = matched.firstOrNull()?.let { s -> s.phoneLabel(s.phones.indexOfFirst { Repo.normalizePhone(it) == r.phone }) } ?: ""
                    val out = r.dir == "out"
                    batch.set(Inbox.col().document("h" + sha(r.dir + "|" + r.phone + "|" + r.at + "|" + r.body)), mapOf(
                        "day" to Repo.dayOf(r.at), "at" to r.at, "from" to r.phone, "body" to r.body,
                        "studentIds" to matched.map { it.id }, "names" to matched.joinToString(", ") { it.name },
                        "label" to lb, "kind" to if (matched.isEmpty()) InboxKind.UNKNOWN else InboxKind.OTHER,
                        "dir" to r.dir, "src" to "sync",
                        "handled" to (out || r.at < now - DAY_MS),                             // 최근 하루 안에 온 문자만 '안 읽음'
                        "createdAt" to FieldValue.serverTimestamp(),
                    ))
                }
                batch.commit().await()
                uploaded += chunk.size
            }
            p.edit().putLong("mark", if (rows.size < MAX_PER_RUN) maxOf(lastSeen, if (first) now else mark) else lastSeen).putLong("mmark", maxOf(mLast, mFrom)).apply()   // 올린 데까지 기억
            lastRunAt = System.currentTimeMillis(); lastResult = uploaded; lastErr = if (lastErr.startsWith("MMS")) lastErr else ""
            uploaded
        } finally { busy.set(false) }
    }
}
