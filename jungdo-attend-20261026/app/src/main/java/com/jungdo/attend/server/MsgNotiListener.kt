package com.jungdo.attend.server

import android.Manifest
import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.google.firebase.firestore.FieldValue
import com.jungdo.attend.data.Inbox
import com.jungdo.attend.data.InboxKind
import com.jungdo.attend.data.Repo
import com.jungdo.attend.data.StudentStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

/**
 * 12/15: 채팅+(RCS)로 온 학부모 문자는 폰 문자함(SMS·MMS)에 남지 않아서 PC [문자]로 못 올라갔어요.
 *  · 메시지 앱(삼성 메시지 · 구글 메시지) 알림을 읽어요
 *  · 90초 기다렸다가 문자함이나 PC 문자함에 같은 내용이 이미 있으면(일반 문자라 동기화가 올린 것) 건너뛰어요
 *  · 없으면(채팅+ 문자) PC 문자함에 올려요
 *  · 보낸 사람이 연락처 이름으로만 보이면 연락처에서 번호를 찾아요 (연락처 읽기 권한)
 */
class MsgNotiListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val seen = LinkedHashSet<String>()

    companion object {
        val PKGS = setOf("com.samsung.android.messaging", "com.google.android.apps.messaging", "com.android.mms")
        private const val WAIT_MS = 30_000L
        /** 12/23: 폰이 앱을 재웠다 깨운 사이에 온 문자도 놓치지 않게, 알림에 남아 있는 3시간 안의 문자까지 봐요 (이미 올린 것은 아래에서 걸러요) */
        private const val OLD_MS = 3 * 3_600_000L
        private const val SAME_MS = 15 * 60_000L
        @Volatile var lastAt = 0L
        @Volatile var lastN = 0

        fun enabled(ctx: Context): Boolean {
            val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
            return flat.split(':').any { ComponentName.unflattenFromString(it)?.packageName == ctx.packageName }
        }
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    private fun norm(s: String) = s.filter { !it.isWhitespace() }

    /** 12/23: 삼성 메시지는 보낸 사람 이름 앞뒤에 보이지 않는 글자(U+2068 · U+2069)를 붙여서 연락처 이름과 안 맞았어요 */
    private fun clean(s: String) = s.filter { it !in '\u2066'..'\u2069' && it !in '\u202A'..'\u202E' && it != '\u200E' && it != '\u200F' }.trim()

    /** 같은 문자인지: 내용이 똑같거나, 긴 문자(12자 이상)가 다른 쪽에 통째로 들어 있을 때만. 예전엔 '네' 같은 짧은 답이 다른 문자에 들어 있으면 버려졌어요 */
    private fun same(a: String, b: String) = a.isNotEmpty() && (a == b || (minOf(a.length, b.length) >= 12 && (a.contains(b) || b.contains(a))))

    /** 다시 켜졌을 때: 아직 알림창에 남아 있는 문자부터 확인 */
    override fun onListenerConnected() {
        runCatching { activeNotifications?.forEach { onNotificationPosted(it) } }
    }

    private fun sha(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(24)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            if (sbn.packageName !in PKGS) return
            val n = sbn.notification ?: return
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
            val ex = n.extras ?: return
            val title = (ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) ?: ex.getCharSequence(Notification.EXTRA_TITLE))?.toString()?.let { clean(it) }.orEmpty()
            val now = System.currentTimeMillis()
            val items = ArrayList<Triple<String, String, Long>>()
            val msgs = ex.getParcelableArray(Notification.EXTRA_MESSAGES)
            if (msgs != null && msgs.isNotEmpty()) {
                msgs.forEach { p ->
                    val b = p as? Bundle ?: return@forEach
                    val text = b.getCharSequence("text")?.toString()?.trim().orEmpty()
                    val sender = clean(b.getCharSequence("sender")?.toString().orEmpty())
                    if (text.isBlank() || sender.isBlank()) return@forEach          // 보낸 사람이 없으면 내가 보낸 문자
                    val t = b.getLong("time", sbn.postTime)
                    items += Triple(sender, text, if (t > 0) t else sbn.postTime)
                }
            } else {
                val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
                if (text.isNotBlank() && title.isNotBlank()) items += Triple(title, text, sbn.postTime)
            }
            items.forEach { (sender, text, at) ->
                if (at < now - OLD_MS) return@forEach                        // 오래된 문자(알림 다시 뜬 것)는 빼요
                if (text.contains("(광고)") || text.contains("무료수신거부")) return@forEach
                val k = "$sender|${norm(text)}|${at / 60_000L}"
                synchronized(seen) {
                    if (!seen.add(k)) return@forEach
                    if (seen.size > 500) seen.remove(seen.first())
                }
                scope.launch {
                    delay(WAIT_MS)
                    runCatching { handle(sender, text, at) }.onFailure { android.util.Log.w("MsgNoti", "알림 문자 올리기 실패: ${it.message}") }
                }
            }
        } catch (e: Exception) { android.util.Log.w("MsgNoti", "알림 읽기 실패: ${e.message}") }
    }

    private fun phoneOf(sender: String, students: List<com.jungdo.attend.data.Student>): String {
        val d = Repo.normalizePhone(sender)
        if (d.length >= 9) return d
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return ""
        // 연락처를 훑어서 띄어쓰기 · 보이지 않는 글자를 뺀 이름이 같은 번호를 모아요
        val want = norm(clean(sender)); if (want.isEmpty()) return ""
        val nums = LinkedHashSet<String>()
        runCatching {
            contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null,
            )?.use { c -> while (c.moveToNext()) if (norm(clean(c.getString(0) ?: "")) == want) Repo.normalizePhone(c.getString(1) ?: "").takeIf { it.length >= 9 }?.let { nums += it } }
        }
        if (nums.size <= 1) return nums.firstOrNull() ?: ""
        // 같은 이름에 번호가 여러 개면 원생 명단에 있는 번호가 하나일 때만 그 번호. 아니면 짐작하지 않아요 (PC 가 이름으로 보여 줘요)
        return nums.filter { n -> students.any { s -> s.phones.any { Repo.normalizePhone(it) == n } } }.singleOrNull() ?: ""
    }

    /** 문자함(일반 문자)에 같은 내용이 이미 있으면 true — 그건 문자함 동기화가 올려요 */
    private fun inSmsBox(phone: String, text: String, at: Long): Boolean {
        if (checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) return false
        val want = norm(text)
        return runCatching {
            contentResolver.query(
                Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms.BODY, Telephony.Sms.ADDRESS),
                "${Telephony.Sms.DATE} > ? AND ${Telephony.Sms.DATE} < ? AND ${Telephony.Sms.TYPE} = 1",
                arrayOf((at - SAME_MS).toString(), (at + SAME_MS).toString()), null,
            )?.use { c ->
                var hit = false
                while (!hit && c.moveToNext()) { val a = Repo.normalizePhone(c.getString(1) ?: ""); if ((phone.isEmpty() || a == phone) && same(norm(c.getString(0) ?: ""), want)) hit = true }
                hit
            } ?: false
        }.getOrDefault(false)
    }

    private suspend fun handle(sender: String, text: String, at: Long) {
        val students = Repo.students().get().await().documents.mapNotNull { runCatching { Repo.toStudent(it) }.getOrNull() }
        val phone = phoneOf(sender, students)
        if (inSmsBox(phone, text, at)) return
        val want = norm(text)
        val near = Inbox.col().whereGreaterThanOrEqualTo("at", at - SAME_MS).get().await().documents
        // 보낸 사람까지 같아야 같은 문자 (두 분이 똑같이 '네 알겠습니다'라고 보내도 둘 다 올라가게)
        if (near.any { d -> d.getString("dir") != "out" && (phone.isEmpty() || clean(d.getString("from") ?: "").let { it == phone || it == sender }) && same(norm(d.getString("body") ?: ""), want) && kotlin.math.abs((d.getLong("at") ?: 0L) - at) <= SAME_MS }) return
        val matched = students.filter { s -> s.status != StudentStatus.LEFT && s.phones.any { Repo.normalizePhone(it) == phone } }
        val lb = matched.firstOrNull()?.let { s -> s.phoneLabel(s.phones.indexOfFirst { Repo.normalizePhone(it) == phone }) } ?: ""
        Inbox.col().document("n" + sha("in|$sender|$at|$text")).set(mapOf(
            "day" to Repo.dayOf(at), "at" to at, "from" to (phone.ifEmpty { sender }), "body" to text,
            "studentIds" to matched.map { it.id }, "names" to matched.joinToString(", ") { it.name },
            "label" to lb, "kind" to if (matched.isEmpty()) InboxKind.UNKNOWN else InboxKind.OTHER,
            "dir" to "in", "src" to "noti", "via" to "채팅+",
            "handled" to false,
            "createdAt" to FieldValue.serverTimestamp(),
        )).await()
        lastAt = System.currentTimeMillis(); lastN++
    }
}
