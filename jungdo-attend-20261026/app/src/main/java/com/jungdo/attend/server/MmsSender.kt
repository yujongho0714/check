package com.jungdo.attend.server

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/** 12/28 사진 문자(MMS) 보내기: PC [단체 문자]에서 사진을 붙였을 때. @return null 이면 통신사가 받음, 아니면 실패 이유 */
object MmsSender {
    private const val ACTION_SENT = "com.jungdo.attend.MMS_SENT"
    /** 갔는지 모르는 것. PC 가 이 말로 시작하면 [실패만 다시]에서 한 번 더 물어봐요 */
    const val UNSURE = "확인 필요:"
    private const val MAX_BYTES = 300 * 1024      // 통신사 기본 한도
    private val seq = AtomicInteger(500_000)

    suspend fun send(ctx: Context, phone: String, text: String, jpeg: ByteArray): String? {
        val app = ctx.applicationContext
        val token = "m${System.currentTimeMillis()}${seq.incrementAndGet()}"
        val pdu = MmsPdu.build(phone, text, jpeg, token, System.currentTimeMillis())
        if (pdu.size > MAX_BYTES) return "사진 용량이 너무 큼"
        // 문자함 동기화가 이 문자를 PC 에 한 번 더 올리지 않게 (사진만 보내면 문자함에는 '(사진 · 파일 문자)'로 읽혀요)
        SmsSync.note(ctx, "out", phone, text.trim().ifBlank { "(사진 · 파일 문자)" })
        val file = File(File(app.cacheDir, "mms").apply { mkdirs() }, "$token.pdu")
        file.parentFile?.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86_400_000L }?.forEach { it.delete() }
        var receiver: BroadcastReceiver? = null
        var late = false      // 결과를 못 받았으면 폰이 뒤늦게 읽을 수 있어서 파일을 하루 남겨 둬요
        try {
            file.writeBytes(pdu)
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", file)
            runCatching { app.grantUriPermission("com.android.phone", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val r = withTimeoutOrNull(120_000L) {
                suspendCancellableCoroutine<String> { cont ->
                    val rc = object : BroadcastReceiver() {
                        override fun onReceive(c: Context, i: Intent) {
                            if (i.getStringExtra("token") != token) return
                            if (!cont.isActive) return
                            // 통신사가 '받았어요'라고 답했는지까지 봐요 (연결은 됐는데 거절하는 경우가 있어요)
                            val st = i.getByteArrayExtra(SmsManager.EXTRA_MMS_DATA)?.let { MmsPdu.responseStatus(it) }
                            cont.resume(when {
                                resultCode != Activity.RESULT_OK -> errorText(resultCode)
                                st != null && st != 0x80 -> "통신사가 거절함 (코드 $st)"
                                else -> ""
                            })
                        }
                    }
                    receiver = rc
                    ContextCompat.registerReceiver(app, rc, IntentFilter(ACTION_SENT), ContextCompat.RECEIVER_NOT_EXPORTED)
                    val sent = PendingIntent.getBroadcast(app, seq.incrementAndGet(),
                        Intent(ACTION_SENT).setPackage(app.packageName).putExtra("token", token),
                        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)   // 통신사 응답을 담아 와야 해서 MUTABLE
                    try {
                        val sms = if (Build.VERSION.SDK_INT >= 31) app.getSystemService(SmsManager::class.java)
                            else @Suppress("DEPRECATION") SmsManager.getDefault()
                        sms.sendMultimediaMessage(app, uri, null, null, sent)
                    } catch (e: Exception) {
                        if (cont.isActive) cont.resume("발송 오류: ${e.message}")
                    }
                }
            }
            if (r == null) { late = true; return "$UNSURE 2분 안에 결과가 안 옴" }
            return r.ifEmpty { null }
        } finally {
            receiver?.let { runCatching { app.unregisterReceiver(it) } }
            if (!late) file.delete()
        }
    }

    private fun errorText(code: Int) = when (code) {
        2, 7 -> "통신사 사진 문자 설정(APN) 확인 필요"
        3, 4 -> "통신사 연결 실패 (모바일 데이터가 켜져 있는지 확인)"
        5 -> "사진 문자 파일 오류"
        6 -> "통신사가 바빠서 못 보냄 (다시 보내기)"
        8, 11 -> "문자 폰의 모바일 데이터가 꺼져 있음"
        9, 10 -> "유심 확인 필요"
        else -> "사진 문자 실패 코드 $code"
    }
}
