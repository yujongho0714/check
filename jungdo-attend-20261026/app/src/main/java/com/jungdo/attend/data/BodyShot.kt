package com.jungdo.attend.data

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Base64
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayOutputStream

/**
 * 12/29 등원 전신사진 (분실물 주인 찾기용)
 *  bodyShot/{날짜_원생id}    : studentId, name, day, at, thumb(작은 사진) — 폰에서 색을 비교할 때 읽는 가벼운 칸
 *  bodyShotImg/{날짜_원생id} : day, b64(큰 사진) — 사진을 눌러 볼 때만 읽음
 *  config/bodyShot           : off(찍지 않을 원생 id 목록)
 *  KEEP_DAYS 가 지난 사진은 키오스크와 폰 화면(lost.html)이 지워요. 두 곳의 숫자를 같게 둘 것.
 */
object BodyShot {
    const val KEEP_DAYS = 14
    private const val BIG = 960
    private const val SMALL = 160
    @Volatile private var off: Set<String> = emptySet()
    @Volatile private var offLoaded = false

    private fun shots() = Repo.db.collection("bodyShot")
    private fun images() = Repo.db.collection("bodyShotImg")

    fun startSync(): ListenerRegistration = Repo.db.collection("config").document("bodyShot").addSnapshotListener { snap, _ ->
        if (snap == null) return@addSnapshotListener
        off = (snap.get("off") as? List<*>)?.mapNotNull { it as? String }?.toSet() ?: emptySet()
        // 인터넷이 끊긴 채 켜져서 목록을 모르면 찍지 않음 (찍지 않기로 한 아이를 찍는 일 방지)
        if (snap.exists() || !snap.metadata.isFromCache) offLoaded = true
    }

    fun hasCamera(ctx: Context) = ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    fun allowed(ctx: Context) = ctx.checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun doneIds(p: Prefs): Set<String> =
        p.bodyShotDone.split('|').let { if (it.size == 2 && it[0] == Repo.today()) it[1].split(',').filter(String::isNotBlank).toSet() else emptySet() }

    /** 이번에 찍을 아이들. 하루 한 번만, 찍지 않기로 한 아이는 빼고 (관장님 0714 는 시험용이라 여러 번) */
    fun targets(ctx: Context, p: Prefs, group: List<Student>): List<Student> {
        if (!p.bodyShotOn || !offLoaded || !allowed(ctx)) return emptyList()
        // 형제 중 한 명이라도 찍지 않기로 했으면 같이 찍힐 수 있으니 모두 안 찍음
        if (group.any { it.id in off }) return emptyList()
        val done = doneIds(p)
        return group.filter { it.name.trim() == "유종호" || (!it.isStaff && it.id !in done) }
    }

    private fun jpeg(src: Bitmap, long: Int, q: Int): String {
        val k = minOf(1f, long.toFloat() / maxOf(src.width, src.height))
        val b = Bitmap.createScaledBitmap(src, maxOf(1, (src.width * k).toInt()), maxOf(1, (src.height * k).toInt()), true)
        val bos = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.JPEG, q, bos)
        return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
    }

    /** 가로로 찍힌 사진은 가운데(세로 4:3)만 남김. 형제가 같이 서면 넓게 */
    fun crop(b: Bitmap, people: Int): Bitmap {
        val w = minOf(b.width, (b.height * (if (people > 1) 1.2f else 0.75f)).toInt())
        return if (w >= b.width) b else Bitmap.createBitmap(b, (b.width - w) / 2, 0, w, b.height)
    }

    /** 저장. 화면이 멈추지 않게 뒤쪽 스레드에서 부를 것. 인터넷이 끊기면 보관했다가 나중에 올라가요 */
    fun save(p: Prefs, group: List<Student>, photo: Bitmap) {
        val now = System.currentTimeMillis()
        val day = Repo.dayOf(now)
        val c = crop(photo, group.size)
        val big = jpeg(c, BIG, 72)
        val small = jpeg(c, SMALL, 78)
        group.forEach { s ->
            val id = "${day}_${s.id}"
            val batch = Repo.db.batch()
            batch.set(images().document(id), mapOf("day" to day, "b64" to big))
            batch.set(shots().document(id), mapOf("studentId" to s.id, "name" to s.name, "day" to day, "at" to now, "n" to group.size, "thumb" to small), SetOptions.merge())
            batch.commit()
        }
        p.bodyShotDone = Repo.today() + "|" + (doneIds(p) + group.map { it.id }).joinToString(",")
    }

    /** 오래된 사진 지우기 (하루 한 번) */
    suspend fun cleanup() {
        val lim = Repo.shiftDay(Repo.today(), -KEEP_DAYS)
        for (col in listOf(shots(), images())) {
            while (true) {
                val q = col.whereLessThan("day", lim).limit(20).get().await()
                if (q.isEmpty) break
                val b = Repo.db.batch()
                q.documents.forEach { b.delete(it.reference) }
                b.commit().await()
            }
        }
    }
}
