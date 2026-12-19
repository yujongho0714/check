package com.jungdo.attend.data

import com.google.firebase.firestore.FieldValue
import java.security.MessageDigest

/**
 * 포켓몬 어드벤처 출석 뽑기 (yujongho0714.github.io/attack/poke)
 *  - 포켓몬 뽑기 10골드 · 기술 뽑기 5골드 · 처음 한 번씩은 무료 (students/{id}.pokeFree 에 "P","M" 기록)
 *  - 뽑은 것은 원생 가방(students/{id}.pokeBag)에 먼저 들어감 → 가방에서 [사용]을 누르고 본인 번호를 넣으면
 *    그 번호로 선물 코드 + 게임 주소 + 설치 방법 문자가 바로 감 (단체 문자 대기열 bulk 를 통해 문자 폰이 보냄)
 *  - 코드: PK-AAAA-BBBB-CCCC = 내용 8글자 + 확인 4글자(본인 번호로 만든 도장). 게임(6b_gift.js)과 똑같은 방식
 *  - MOVES 순서는 게임의 GMOVES 와 같아야 함 (절대 바꾸지 말고 뒤에만 추가)
 */
object PokeGift {
    const val SEC = "jd2-poke-gift-v2"
    private const val B32 = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    const val PRICE_P = 10
    const val PRICE_M = 5
    const val GAME_URL = "yujongho0714.github.io/attack/poke"
    val RAR = listOf("일반", "희귀", "영웅", "전설", "신화", "환상", "유일")
    val RARC = longArrayOf(0xFF8A9AA0, 0xFF4AA8FF, 0xFFC070FF, 0xFFFFB020, 0xFFFF3B6B, 0xFF14C8B8, 0xFFFF2AA0)
    /** 확률 (10000분율, 게임 카드팩과 같음): 일반 68.5% · 희귀 22% · 영웅 7% · 전설 1.8% · 신화(메가진화) 0.5% · 환상(거다이맥스) 0.15% · 유일(원시회귀 · 무한다이맥스) 0.05% */
    private val W = intArrayOf(6850, 2200, 700, 180, 50, 15, 5)
    private val LV = intArrayOf(5, 8, 12, 15, 20, 25, 30)

    class Mon(val dex: Int, val name: String, val rar: Int)
    /** 신화 = 메가진화 포켓몬 (게임 src/6fz_mega.js 와 같은 순서) · 코드 번호는 1100 + 순서 */
    private const val MEGA_RAW = "6:X;65:;80:;94:;115:;142:;150:Y;208:;227:;229:;248:;254:;282:;302:;303:;308:;310:;319:;323:;334:;354:;358:;359:;362:;380:;381:;384:;428:;448:;475:;491:;530:;560:;604:;670:;691:;701:;718:;719:;780:;807:;978:"
    val MEGA: List<Pair<Int, String>> by lazy { MEGA_RAW.split(';').map { val a = it.split(':'); a[0].toInt() to a.getOrElse(1) { "" } } }
    /** 환상 = 거다이맥스 (게임 rzforms.json 순서 그대로) · 코드 번호는 1200 + 순서 */
    private const val GMAX_RAW = "3:이상해꽃;9:거북왕;12:버터플;25:피카츄;52:나옹;68:괴력몬;94:팬텀;99:킹크랩;131:라프라스;133:이브이;143:잠만보;569:더스트나;809:멜메탈;812:고릴타;815:에이스번;818:인텔리레온;823:아머까오;826:이올브;834:갈가부기;841:애프룡;842:단지래플;844:사다이사;849:스트린더 하이;849:스트린더 로우;851:다태우지네;858:브리무음;861:오롱털;879:대왕끼리동;884:두랄루돈;892:우라오스 일격;892:우라오스 연격;6:리자몽;869:마휘핑"
    val GMAX: List<Pair<Int, String>> by lazy { GMAX_RAW.split(';').map { val a = it.split(':'); a[0].toInt() to a[1] } }
    /** 유일 = 원시회귀 · 무한다이맥스 · 코드 번호는 1250 + 순서 */
    val UNQ: List<Pair<Int, String>> = listOf(382 to "원시가이오가", 383 to "원시그란돈", 483 to "원시디아루가", 890 to "무한다이맥스 무한다이노")
    fun baseDex(idx: Int): Int = when {
        idx in 1250..1299 -> UNQ.getOrNull(idx - 1250)?.first ?: idx
        idx in 1200..1249 -> GMAX.getOrNull(idx - 1200)?.first ?: idx
        idx >= 1100 -> MEGA.getOrNull(idx - 1100)?.first ?: idx
        else -> idx }
    fun megaName(idx: Int): String? {
        if (idx in 1250..1299) return UNQ.getOrNull(idx - 1250)?.second
        if (idx in 1200..1249) return GMAX.getOrNull(idx - 1200)?.let { "거다이맥스 " + it.second }
        val e = MEGA.getOrNull(idx - 1100) ?: return null; return "메가" + (MONS.firstOrNull { it.dex == e.first }?.name ?: "포켓몬") + e.second }
    class Mv(val id: String, val name: String, val rar: Int)
    val MONS: List<Mon> by lazy { M_RAW.split(';').mapNotNull { p -> val a = p.split(':'); if (a.size < 3) null else Mon(a[0].toInt(), a[1], a[2].toInt()) } }
    val MOVES: List<Mv> by lazy { V_RAW.split(';').mapNotNull { p -> val a = p.split(':'); if (a.size < 3) null else Mv(a[0], a[1], a[2].toInt()) } }

    /** 가방 한 칸: "아이템id|P or M|번호|레벨|이로치|등급|일련|코드|보낸번호" (코드·보낸번호는 사용 전엔 빈칸) */
    data class Item(val id: String, val kind: String, val idx: Int, val lv: Int, val sh: Int, val rar: Int, val serial: Int, val code: String = "", val sentTo: String = "") {
        fun raw() = listOf(id, kind, idx, lv, sh, rar, serial, code, sentTo).joinToString("|")
        val used get() = code.isNotBlank()
        val label: String get() = if (kind == "P") (if (sh == 1) "✨이로치 " else "") + (megaName(idx) ?: MONS.firstOrNull { it.dex == idx }?.name ?: "포켓몬") + " Lv.$lv" else "📀 기술 카드: " + (MOVES.getOrNull(idx)?.name ?: "?")
    }
    fun parse(raw: String): Item? { val p = raw.split('|'); if (p.size < 7) return null
        return runCatching { Item(p[0], p[1], p[2].toInt(), p[3].toInt(), p[4].toInt(), p[5].toInt(), p[6].toInt(), p.getOrElse(7) { "" }, p.getOrElse(8) { "" }) }.getOrNull() }

    private fun pickRar(): Int { var u = (Math.random() * W.sum()).toInt(); for (i in W.indices) { u -= W[i]; if (u < 0) return i }; return 0 }
    fun roll(kind: String): Item {
        val r0 = pickRar()
        val id = "p" + System.currentTimeMillis().toString(36) + (Math.random() * 1000).toInt()
        val serial = (Math.random() * 262144).toInt()
        return if (kind == "P") {
            if (r0 == 6) { val j = UNQ.indices.random(); return Item(id, "P", 1250 + j, LV[6], if (Math.random() < 0.02) 1 else 0, 6, serial) }
            if (r0 == 5 && GMAX.isNotEmpty()) { val j = GMAX.indices.random(); return Item(id, "P", 1200 + j, LV[5], if (Math.random() < 0.02) 1 else 0, 5, serial) }
            if (r0 == 4 && MEGA.isNotEmpty()) { val j = MEGA.indices.random(); return Item(id, "P", 1100 + j, LV[4], if (Math.random() < 0.02) 1 else 0, 4, serial) }
            var r = r0.coerceAtMost(3); var pool = MONS.filter { it.rar == r }; while (pool.isEmpty() && r > 0) { r--; pool = MONS.filter { it.rar == r } }
            val m = pool.random(); Item(id, "P", m.dex, LV[r], if (Math.random() < 0.02) 1 else 0, r, serial)
        } else {
            var r = r0.coerceAtMost(3); var pool = MOVES.withIndex().filter { it.value.rar == r }; while (pool.isEmpty() && r > 0) { r--; pool = MOVES.withIndex().filter { it.value.rar == r } }
            val m = pool.random(); Item(id, "M", m.index, 1, 0, r, serial)
        }
    }

    private fun b32(v0: Long, n: Int): String { var v = v0; val sb = StringBuilder(); repeat(n) { sb.insert(0, B32[(v % 32).toInt()]); v /= 32 }; return sb.toString() }
    fun norm(num: String) = num.filter { it.isDigit() }
    /** 가방 전부를 QR 하나로: 게임주소/?gb=<8글자×n>.<확인 8글자> (게임 src/6f_qr.js 와 같아야 함) */
    fun payload(it: Item): String {
        val kind = if (it.kind == "M") 1L else 0L
        var v = kind; v = v * 2048 + it.idx; v = v * 128 + it.lv.coerceIn(1, 127); v = v * 2 + it.sh; v = v * 4 + it.rar.coerceAtMost(3); v = v * 262144 + it.serial
        return b32(v, 8)
    }
    fun bulkLink(items: List<Item>, num: String): String {
        val p = items.joinToString("") { payload(it) }
        val h = MessageDigest.getInstance("SHA-256").digest("jd2-poke-bulk-v2|${norm(num)}|$p".toByteArray(Charsets.UTF_8))
        var v = 0L; for (i in 0 until 5) v = v * 256 + (h[i].toInt() and 255)
        return "https://$GAME_URL/?gb=$p.${b32(v, 8)}"
    }
    /** 도장 연동: 계급 레벨 · 연속 출석 · 띠를 QR 링크에 붙여요 (게임에서 보상 · 내 번호로 도장 찍어서 고칠 수 없어요) */
    fun dojoParam(level: Int, streak: Int, belt: String, num: String): String {
        val bc = if (belt.isBlank()) "0" else (Math.abs(belt.hashCode()) % 46656).toString(36).uppercase()
        val dj = "L${level}S${streak}B$bc"
        val h = MessageDigest.getInstance("SHA-256").digest("jd2-poke-bulk-v2|${norm(num)}|DJ$dj".toByteArray(Charsets.UTF_8))
        var v = 0L; for (i in 0 until 5) v = v * 256 + (h[i].toInt() and 255)
        return "dj=$dj.${b32(v, 8)}&bn=" + java.net.URLEncoder.encode(belt, "UTF-8")
    }
    /** 출결 → 게임 보상 연결표: 원생마다 정해진 11글자 (원생 문서 id 로 만들어서 밖에서는 알 수 없어요). QR 링크의 at= 로 게임에 한 번 전해져요 */
    fun attToken(studentId: String): String {
        val h = MessageDigest.getInstance("SHA-256").digest("jd2-poke-att-v1|$studentId".toByteArray(Charsets.UTF_8))
        var v = 0L; for (i in 0 until 7) v = v * 256 + (h[i].toInt() and 255)
        return b32(v, 11)
    }
    /** 등원 · 하원을 누를 때마다 게임이 읽는 공개 칸(pokeRank/att-연결표)에 "날짜 + I/O" 만 남겨요. 이름 · 전화번호는 안 들어가요 */
    fun attMark(studentId: String, type: String, streak: Int) {
        runCatching {
            val key = Repo.today().replace("-", "") + (if (type == "IN") "I" else "O")
            val f = HashMap<String, Any>()
            f["e"] = FieldValue.arrayUnion(key)
            f["st"] = streak
            f["t"] = System.currentTimeMillis()
            Repo.db.collection("pokeRank").document("att-" + attToken(studentId)).set(f, com.google.firebase.firestore.SetOptions.merge())
        }
    }
    /** 끝말 오락실 출석 보너스: 공개 칸(pokeRank/arc-출결번호)에 원생마다 계급 · 장착 보석 등급만 남겨요.
     *  이름은 가운데를 가리고(홍*동), 전화번호 · 원생 문서 id 는 안 들어가요. 형제는 같은 번호 칸에 같이 들어가요. */
    /** 카드·출석 칸에 쓰는 출결번호 (관장님은 늘 0714) */
    fun cardNo(s: Student): String = if (s.name.trim() == "유종호") "0714" else s.attendNo.filter { it.isDigit() }

    fun arcMark(s: Student) {
        runCatching {
            val no = cardNo(s)
            if (no.length < 4) return
            val gr = if (s.gem.isBlank()) "" else Loot.rarityOf(s.gem).code
            val one = hashMapOf<String, Any>("n" to maskName(s.name), "lv" to s.level, "gr" to gr, "st" to s.streak, "t" to System.currentTimeMillis())
            val f = hashMapOf<String, Any>("s" to hashMapOf(attToken(s.id) to one))
            Repo.db.collection("pokeRank").document("arc-$no").set(f, com.google.firebase.firestore.SetOptions.merge())
            arcWeb(s, gr, System.currentTimeMillis())
        }
    }

    /** 정도 카드(웹)에서 출결번호로 찾을 수 있게 카드 서버에도 적어 둬요 (로그인 없이 읽는 곳). t=0 이면 출석 시간은 안 바꿔요 */
    fun arcWeb(s: Student, gr: String = if (s.gem.isBlank()) "" else Loot.rarityOf(s.gem).code, t: Long = 0L) {
        runCatching {
            val no = cardNo(s)
            if (no.length < 4 || s.name.isBlank()) return
            val tok = attToken(s.id)
            val o = org.json.JSONObject().put("n", s.name.trim()).put("lv", s.level).put("gr", gr).put("st", s.streak)
            if (t > 0) o.put("t", t)
            val body = o.toString()
            Thread {
                runCatching {
                    val c = java.net.URL("https://taekwondo-wordgame-default-rtdb.asia-southeast1.firebasedatabase.app/cardz/arc/$no/$tok.json?x-http-method-override=PATCH").openConnection() as java.net.HttpURLConnection
                    c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 8000; c.readTimeout = 8000
                    c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    c.responseCode; c.disconnect()
                }
            }.start()
        }
    }
    private fun maskName(n: String): String {
        val t = n.trim()
        return when {
            t.length <= 1 -> t
            t.length == 2 -> "${t.first()}*"
            else -> "${t.first()}${"*".repeat(t.length - 2)}${t.last()}"
        }
    }
    /** 선물 코드 만들기 (본인 번호로 도장) */
    fun code(it: Item, num: String): String {
        val kind = if (it.kind == "M") 1L else 0L
        var v = kind; v = v * 2048 + it.idx; v = v * 128 + it.lv.coerceIn(1, 127); v = v * 2 + it.sh; v = v * 4 + it.rar.coerceAtMost(3); v = v * 262144 + it.serial
        val p = b32(v, 8)
        val h = MessageDigest.getInstance("SHA-256").digest("$SEC|${norm(num)}|$p".toByteArray(Charsets.UTF_8))
        val m = ((h[0].toInt() and 255) shl 12) or ((h[1].toInt() and 255) shl 4) or ((h[2].toInt() and 255) shr 4)
        val c = p + b32(m.toLong(), 4)
        return "PK-" + c.substring(0, 4) + "-" + c.substring(4, 8) + "-" + c.substring(8, 12)
    }
    fun smsText(name: String, it: Item, code: String) =
        "🎁 [정도2관] ${name} 출석 뽑기!\n[${RAR[it.rar]}] ${it.label}\n\n선물 코드: $code\n게임: $GAME_URL\n\n처음이면 주소를 열고 「홈 화면에 설치」 → 이름과 내 폰 번호를 넣어 시작해요.\n게임 메뉴 → 🎁 선물 코드 → 코드를 넣으면 가방에 들어와요. (코드는 내 번호에서만, 한 번만 쓸 수 있어요)"

    /** 뽑기: 서버 값 기준으로 골드를 빼고 가방에 넣음. 첫 1회(포켓몬·기술 각각)는 무료 */
    fun pull(studentId: String, kind: String, onDone: (Item?, String?) -> Unit) {
        val ref = Repo.students().document(studentId)
        val price = if (kind == "P") PRICE_P else PRICE_M
        Repo.db.runTransaction { tx ->
            val d = tx.get(ref)
            val gold = (d.getLong("gold") ?: 0L).toInt()
            val free = !(d.getString("pokeFree") ?: "").contains(kind)
            if (!free && gold < price) return@runTransaction null
            val it = roll(kind)
            val f = HashMap<String, Any>()
            f["pokeBag"] = FieldValue.arrayUnion(it.raw())
            if (free) f["pokeFree"] = (d.getString("pokeFree") ?: "") + kind else f["gold"] = FieldValue.increment(-price.toLong())
            tx.update(ref, f); it
        }.addOnSuccessListener { r -> if (r == null) onDone(null, "골드가 모자라요") else onDone(r, null) }
         .addOnFailureListener { onDone(null, "인터넷을 확인하고 다시 눌러 주세요") }
    }

    /** 10회 뽑기: 골드 10번 값 · 한 번에 가방에 10개 */
    fun pull10(studentId: String, kind: String, onDone: (List<Item>?, String?) -> Unit) {
        val ref = Repo.students().document(studentId)
        val price = (if (kind == "P") PRICE_P else PRICE_M) * 10
        Repo.db.runTransaction { tx ->
            val d = tx.get(ref)
            val gold = (d.getLong("gold") ?: 0L).toInt()
            if (gold < price) return@runTransaction null
            val L = (1..10).map { roll(kind) }
            tx.update(ref, mapOf("pokeBag" to FieldValue.arrayUnion(*L.map { it.raw() }.toTypedArray()), "gold" to FieldValue.increment(-price.toLong()))); L
        }.addOnSuccessListener { r -> if (r == null) onDone(null, "골드가 모자라요 (10회는 ${price}골드)") else onDone(r, null) }
         .addOnFailureListener { onDone(null, "인터넷을 확인하고 다시 눌러 주세요") }
    }

    /** 사용: 본인 번호로 코드를 만들어 가방에 기록하고, 그 번호로 문자를 보냄 (다시 보내기도 같은 함수) */
    /** QR로 보낸 것들을 가방에서 "QR로 보냄"으로 표시해요 (QR엔 가방 전체가 들어가고, 게임은 이미 받은 건 다시 안 넣어요) */
    fun markQr(studentId: String, num: String) {
        val ref = Repo.students().document(studentId)
        Repo.db.runTransaction { tx ->
            val d = tx.get(ref)
            @Suppress("UNCHECKED_CAST") val bag = (d.get("pokeBag") as? List<String>)?.toMutableList() ?: return@runTransaction false
            var ch = false
            for (i in bag.indices) { val it = parse(bag[i]) ?: continue; if (!it.used) { bag[i] = it.copy(code = "QR", sentTo = norm(num)).raw(); ch = true } }
            if (ch) tx.update(ref, mapOf("pokeBag" to bag)); ch
        }
    }

    fun send(studentId: String, name: String, raw: String, phone: String, onSent: (String) -> Unit = {}, onDone: (String?, String?) -> Unit) {
        val it = parse(raw) ?: return onDone(null, "가방 정보가 이상해요")
        val num = norm(phone)
        if (num.length < 10 || !num.startsWith("01")) return onDone(null, "휴대폰 번호를 다시 확인해 주세요")
        val c = code(it, num)
        val nw = it.copy(code = c, sentTo = num).raw()
        val ref = Repo.students().document(studentId)
        Repo.db.runTransaction { tx ->
            val d = tx.get(ref)
            @Suppress("UNCHECKED_CAST") val bag = (d.get("pokeBag") as? List<String>)?.toMutableList() ?: mutableListOf()
            val i = bag.indexOfFirst { r -> r.substringBefore('|') == it.id }
            if (i < 0) return@runTransaction false
            bag[i] = nw; tx.update(ref, mapOf("pokeBag" to bag)); true
        }.addOnSuccessListener { ok ->
            if (ok != true) { onDone(null, "가방에서 찾지 못했어요"); return@addOnSuccessListener }
            onSent(Bulk.create("포켓몬 선물 · $name", listOf(BulkItem(name, num, smsText(name, it, c)))))
            onDone(c, null)
        }.addOnFailureListener { onDone(null, "인터넷을 확인하고 다시 눌러 주세요") }
    }

    private const val M_RAW = "1:이상해씨:0;2:이상해풀:1;3:이상해꽃:2;4:파이리:0;5:리자드:1;6:리자몽:2;7:꼬부기:0;8:어니부기:1;9:거북왕:2;10:캐터피:0;11:단데기:0;12:버터플:0;13:뿔충이:0;14:딱충이:0;15:독침붕:0;16:구구:0;17:피죤:0;18:피죤투:1;19:꼬렛:0;20:레트라:1;21:깨비참:0;22:깨비드릴조:1;23:아보:0;24:아보크:1;25:피카츄:0;26:라이츄:1;27:모래두지:0;28:고지:1;29:니드런♀:0;30:니드리나:0;31:니드퀸:2;32:니드런♂:0;33:니드리노:0;34:니드킹:2;35:삐삐:0;36:픽시:1;37:식스테일:0;38:나인테일:2;39:푸린:0;40:푸크린:1;41:주뱃:0;42:골뱃:1;43:뚜벅쵸:0;44:냄새꼬:0;45:라플레시아:1;46:파라스:0;47:파라섹트:1;48:콘팡:0;49:도나리:1;50:디그다:0;51:닥트리오:1;52:나옹:0;53:페르시온:1;54:고라파덕:0;55:골덕:2;56:망키:0;57:성원숭:1;58:가디:0;59:윈디:2;60:발챙이:0;61:슈륙챙이:0;62:강챙이:2;63:캐이시:0;64:윤겔라:1;65:후딘:2;66:알통몬:0;67:근육몬:1;68:괴력몬:2;69:모다피:0;70:우츠동:0;71:우츠보트:1;72:왕눈해:0;73:독파리:2;74:꼬마돌:0;75:데구리:0;76:딱구리:1;77:포니타:1;78:날쌩마:2;79:야돈:0;80:야도란:1;81:코일:0;82:레어코일:1;83:파오리:0;84:두두:0;85:두트리오:1;86:쥬쥬:0;87:쥬레곤:1;88:질퍽이:0;89:질뻐기:2;90:셀러:0;91:파르셀:2;92:고오스:0;93:고우스트:1;94:팬텀:2;95:롱스톤:0;96:슬리프:0;97:슬리퍼:1;98:크랩:0;99:킹크랩:1;100:찌리리공:0;101:붐볼:1;102:아라리:0;103:나시:2;104:탕구리:0;105:텅구리:1;106:시라소몬:1;107:홍수몬:1;108:내루미:0;109:또가스:0;110:또도가스:1;111:뿔카노:0;112:코뿌리:1;113:럭키:1;114:덩쿠리:1;115:캥카:1;116:쏘드라:0;117:시드라:1;118:콘치:0;119:왕콘치:1;120:별가사리:0;121:아쿠스타:2;122:마임맨:1;123:스라크:2;124:루주라:1;125:에레브:1;126:마그마:1;127:쁘사이저:2;128:켄타로스:1;129:잉어킹:0;130:갸라도스:2;131:라프라스:2;132:메타몽:0;133:이브이:0;134:샤미드:2;135:쥬피썬더:2;136:부스터:2;137:폴리곤:0;138:암나이트:0;139:암스타:1;140:투구:0;141:투구푸스:1;142:프테라:2;143:잠만보:2;144:프리져:3;145:썬더:3;146:파이어:3;147:미뇽:0;148:신뇽:1;149:망나뇽:3;150:뮤츠:3;151:뮤:3;152:치코리타:0;153:베이리프:1;154:메가니움:2;155:브케인:0;156:마그케인:1;157:블레이범:2;158:리아코:0;159:엘리게이:1;160:장크로다일:2;161:꼬리선:0;162:다꼬리:1;163:부우부:0;164:야부엉:1;165:레디바:0;166:레디안:0;167:페이검:0;168:아리아도스:1;169:크로뱃:2;170:초라기:0;171:랜턴:1;172:피츄:0;173:삐:0;174:푸푸린:0;175:토게피:0;176:토게틱:1;177:네이티:0;178:네이티오:1;179:메리프:0;180:보송송:0;181:전룡:2;182:아르코:1;183:마릴:0;184:마릴리:1;185:꼬지모:1;186:왕구리:2;187:통통코:0;188:두코:0;189:솜솜코:1;190:에이팜:0;191:해너츠:0;192:해루미:1;193:왕자리:0;194:우파:0;195:누오:1;196:에브이:2;197:블래키:2;198:니로우:1;199:야도킹:1;200:무우마:1;201:안농:0;202:마자용:1;203:키링키:1;204:피콘:0;205:쏘콘:1;206:노고치:1;207:글라이거:1;208:강철톤:2;209:블루:0;210:그랑블루:1;211:침바루:1;212:핫삼:2;213:단단지:2;214:헤라크로스:2;215:포푸니:1;216:깜지곰:0;217:링곰:2;218:마그마그:0;219:마그카르고:1;220:꾸꾸리:0;221:메꾸리:1;222:코산호:1;223:총어:0;224:대포무노:1;225:딜리버드:0;226:만타인:1;227:무장조:1;228:델빌:0;229:헬가:2;230:킹드라:2;231:코코리:0;232:코리갑:2;233:폴리곤2:2;234:노라키:1;235:루브도:0;236:베루키:0;237:카포에라:1;238:뽀뽀라:0;239:에레키드:0;240:마그비:0;241:밀탱크:1;242:해피너스:2;243:라이코:3;244:엔테이:3;245:스이쿤:3;246:애버라스:0;247:데기라스:1;248:마기라스:3;249:루기아:3;250:칠색조:3;251:세레비:3;252:나무지기:0;253:나무돌이:1;254:나무킹:2;255:아차모:0;256:영치코:1;257:번치코:2;258:물짱이:0;259:늪짱이:1;260:대짱이:2;261:포챠나:0;262:그라에나:1;263:지그제구리:0;264:직구리:1;265:개무소:0;266:실쿤:0;267:뷰티플라이:0;268:카스쿤:0;269:독케일:0;270:연꽃몬:0;271:로토스:0;272:로파파:1;273:도토링:0;274:잎새코:0;275:다탱구:1;276:테일로:0;277:스왈로:1;278:갈모매:0;279:패리퍼:1;280:랄토스:0;281:킬리아:0;282:가디안:2;283:비구술:0;284:비나방:1;285:버섯꼬:0;286:버섯모:1;287:게을로:0;288:발바로:1;289:게을킹:3;290:토중몬:0;291:아이스크:1;292:껍질몬:0;293:소곤룡:0;294:노공룡:0;295:폭음룡:1;296:마크탕:0;297:하리뭉:1;298:루리리:0;299:코코파스:0;300:에나비:0;301:델케티:1;302:깜까미:0;303:입치트:0;304:가보리:0;305:갱도라:1;306:보스로라:2;307:요가랑:0;308:요가램:1;309:썬더라이:0;310:썬더볼트:1;311:플러시:1;312:마이농:1;313:볼비트:1;314:네오비트:1;315:로젤리아:1;316:꼴깍몬:0;317:꿀꺽몬:1;318:샤프니아:0;319:샤크니아:1;320:고래왕자:1;321:고래왕:2;322:둔타:0;323:폭타:1;324:코터스:1;325:피그점프:0;326:피그킹:1;327:얼루기:0;328:톱치:0;329:비브라바:0;330:플라이곤:2;331:선인왕:0;332:밤선인:1;333:파비코:0;334:파비코리:1;335:쟝고:1;336:세비퍼:1;337:루나톤:1;338:솔록:1;339:미꾸리:0;340:메깅:1;341:가재군:0;342:가재장군:1;343:오뚝군:0;344:점토도리:2;345:릴링:0;346:릴리요:1;347:아노딥스:0;348:아말도:1;349:빈티나:0;350:밀로틱:2;351:캐스퐁:1;352:켈리몬:1;353:어둠대신:0;354:다크펫:1;355:해골몽:0;356:미라몽:1;357:트로피우스:1;358:치렁:1;359:앱솔:1;360:마자:0;361:눈꼬마:0;362:얼음귀신:1;363:대굴레오:0;364:씨레오:1;365:씨카이저:2;366:진주몽:0;367:헌테일:1;368:분홍장이:1;369:시라칸:1;370:사랑동이:0;371:아공이:0;372:쉘곤:1;373:보만다:3;374:메탕:0;375:메탕구:1;376:메타그로스:3;377:레지락:3;378:레지아이스:3;379:레지스틸:3;380:라티아스:3;381:라티오스:3;382:가이오가:3;383:그란돈:3;384:레쿠쟈:3;385:지라치:3;386:테오키스:3;387:모부기:0;388:수풀부기:1;389:토대부기:2;390:불꽃숭이:0;391:파이숭이:1;392:초염몽:2;393:팽도리:0;394:팽태자:1;395:엠페르트:2;396:찌르꼬:0;397:찌르버드:0;398:찌르호크:1;399:비버니:0;400:비버통:1;401:귀뚤뚜기:0;402:귀뚤톡크:0;403:꼬링크:0;404:럭시오:0;405:렌트라:2;406:꼬몽울:0;407:로즈레이드:2;408:두개도스:0;409:램펄드:1;410:방패톱스:0;411:바리톱스:1;412:도롱충이:0;413:도롱마담:1;414:나메일:1;415:세꿀버리:0;416:비퀸:1;417:파치리스:1;418:브이젤:0;419:플로젤:1;420:체리버:0;421:체리꼬:1;422:깝질무:0;423:트리토돈:1;424:겟핸보숭:1;425:흔들풍손:0;426:둥실라이드:1;427:이어롤:0;428:이어롭:1;429:무우마직:1;430:돈크로우:2;431:나옹마:0;432:몬냥이:1;433:랑딸랑:0;434:스컹뿡:0;435:스컹탱크:1;436:동미러:0;437:동탁군:2;438:꼬지지:0;439:흉내내:0;440:핑복:0;441:페라페:1;442:화강돌:1;443:딥상어동:0;444:한바이트:1;445:한카리아스:3;446:먹고자:0;447:리오르:0;448:루카리오:2;449:히포포타스:0;450:하마돈:2;451:스콜피:0;452:드래피온:2;453:삐딱구리:0;454:독개굴:1;455:무스틈니:1;456:형광어:0;457:네오라이트:1;458:타만타:0;459:눈쓰개:0;460:눈설왕:1;461:포푸니라:2;462:자포코일:2;463:내룸벨트:2;464:거대코뿌리:2;465:덩쿠림보:2;466:에레키블:2;467:마그마번:2;468:토게키스:2;469:메가자리:2;470:리피아:2;471:글레이시아:2;472:글라이온:2;473:맘모꾸리:2;474:폴리곤Z:2;475:엘레이드:2;476:대코파스:2;477:야느와르몽:2;478:눈여아:1;479:로토무:1;480:유크시:3;481:엠라이트:3;482:아그놈:3;483:디아루가:3;484:펄기아:3;485:히드런:3;486:레지기가스:3;487:기라티나:3;488:크레세리아:3;489:피오네:1;490:마나피:3;491:다크라이:3;492:쉐이미:3;493:아르세우스:3;494:비크티니:3;495:주리비얀:0;496:샤비:1;497:샤로다:2;498:뚜꾸리:0;499:차오꿀:1;500:염무왕:2;501:수댕이:0;502:쌍검자비:1;503:대검귀:2;504:보르쥐:0;505:보르그:1;506:요테리:0;507:하데리어:0;508:바랜드:2;509:쌔비냥:0;510:레파르다스:1;511:야나프:0;512:야나키:1;513:바오프:0;515:앗차프:0;517:몽나:0;518:몽얌나:1;519:콩둘기:0;521:켄호로우:1;524:단굴:0;525:암트르:0;526:기가이어스:2;527:또르박쥐:0;528:맘박쥐:1;529:두더류:0;530:몰드류:2;531:다부니:1;532:으랏차:0;533:토쇠골:1;534:노보청:2;535:동챙이:0;536:두까비:0;537:두빅굴:2;539:타격귀:1;540:두르보:0;541:두르쿤:0;542:모아머:2;543:마디네:0;544:휠구:0;545:펜드라:1;546:소미안:0;547:엘풍:1;548:치릴리:0;549:드레디어:1;550:배쓰나이:1;551:깜눈크:0;552:악비르:0;553:악비아르:2;554:달막화:0;555:불비달마:1;556:마라카치:1;557:돌살이:0;559:곤율랭:0;560:곤율거니:1;561:심보러:1;562:데스마스:0;563:데스니칸:1;566:아켄:1;567:아케오스:2;568:깨봉이:0;569:더스트나:1;570:조로아:0;571:조로아크:2;572:치라미:0;573:치라치노:1;574:고디탱:0;575:고디보미:0;576:고디모아젤:1;577:유니란:0;578:듀란:0;579:란쿨루스:1;580:꼬지보리:0;581:스완나:1;582:바닐프티:0;583:바닐리치:0;584:배바닐라:2;585:사철록:0;586:바라철록:1;587:에몽가:1;588:딱정곤:0;589:슈바르고:1;590:깜놀버슬:0;593:탱탱겔:1;594:맘복치:1;595:파쪼옥:0;596:전툴라:1;597:철시드:0;598:너트령:1;599:기어르:0;600:기기어르:1;601:기기기어르:2;602:저리어:0;603:저리릴:1;604:저리더프:2;605:리그레:0;606:벰크:1;607:불켜미:0;608:램프라:0;609:샹델라:2;610:터검니:0;611:액슨도:1;612:액스라이즈:2;613:코고미:0;614:툰베어:2;615:프리지오:2;617:어지리더:1;619:비조푸:0;620:비조도:2;621:크리만:1;622:골비람:0;623:골루그:1;624:자망칼:0;625:절각참:1;627:수리둥보:0;628:워글:2;629:벌차이:0;630:버랜지나:2;631:앤티골:1;632:아이앤트:1;633:모노두:0;634:디헤드:1;635:삼삼드래:3;636:활화르바:0;637:불카모스:2;638:코바르온:3;639:테라키온:3;640:비리디온:3;641:토네로스:3;642:볼트로스:3;643:레시라무:3;644:제크로무:3;645:랜드로스:3;646:큐레무:3;647:케르디오:3;648:메로엣타:3;649:게노세크트:3;650:도치마론:0;651:도치보구:1;652:브리가론:2;653:푸호꼬:0;654:테르나:1;655:마폭시:2;656:개구마르:0;657:개굴반장:1;658:개굴닌자:2;659:파르빗:0;660:파르토:1;661:화살꼬빈:0;662:불화살빈:0;663:파이어로:1;664:분이벌레:0;665:분떠도리:0;666:비비용:1;667:레오꼬:0;669:플라베베:0;670:플라엣테:0;671:플라제스:2;672:메이클:0;673:고고트:2;674:판짱:0;675:부란다:1;676:트리미앙:1;677:냐스퍼:0;678:냐오닉스:1;679:단칼빙:0;680:쌍검킬:1;681:킬가르도:2;682:슈쁘:0;684:나룸퍼프:0;685:나루림:1;686:오케이징:0;687:칼라마네로:1;688:거북손손:0;689:거북손데스:2;690:수레기:0;691:드래캄:1;692:완철포:0;693:블로스터:2;694:목도리키텔:0;695:일레도리자드:1;696:티고라스:0;697:견고라스:2;698:아마루스:0;699:아마루르가:2;700:님피아:2;701:루차불:2;702:데덴네:1;703:멜리시:2;704:미끄메라:0;705:미끄네일:1;706:미끄래곤:3;707:클레피:1;708:나목령:0;709:대로트:1;710:호바귀:0;711:펌킨인:1;712:꽁어름:0;713:크레베이스:2;714:음뱃:0;715:음번:2;716:제르네아스:3;717:이벨타르:3;718:지가르데:3;719:디안시:3;720:후파:3;721:볼케니온:3;722:나몰빼미:0;723:빼미스로우:1;724:모크나이퍼:2;725:냐오불:0;726:냐오히트:1;727:어흥염:2;728:누리공:0;729:키요공:1;730:누리레느:2;731:콕코구리:0;734:영구스:0;736:턱지충이:0;737:전지충이:1;738:투구뿌논:2;739:오기지게:0;740:모단단게:1;741:춤추새:1;742:에블리:0;743:에리본:1;744:암멍이:0;745:루가루암:1;746:약어리:0;747:시마사리:0;748:더시마사리:1;749:머드나기:0;750:만마드:2;751:물거미:0;752:깨비물거미:1;753:짜랑랑:0;754:라란티스:1;755:자마슈:0;757:야도뇽:0;758:염뉴트:1;759:포곰곰:0;760:이븐곰:2;761:달콤아:0;762:달무리나:0;763:달코퀸:2;764:큐아링:1;766:내던숭이:1;767:꼬시레:0;768:갑주무사:2;769:모래꿍:0;770:모래성이당:1;771:해무기:1;772:타입널:2;773:실버디:2;774:메테노:2;775:자말라:1;776:폭거북스:1;777:토게데마루:1;778:따라큐:1;779:치갈기:1;780:할비롱:1;781:타타륜:2;782:짜랑꼬:0;783:짜랑고우:1;784:짜랑고우거:3;785:카푸꼬꼬꼭:2;786:카푸나비나:2;787:카푸브루루:2;788:카푸느지느:2;789:코스모그:0;790:코스모움:1;791:솔가레오:3;792:루나아라:3;793:텅비드:2;794:매시붕:2;795:페로코체:2;796:전수목:2;797:철화구야:2;798:종이신도:2;799:악식킹:2;800:네크로즈마:3;801:마기아나:3;802:마샤도:3;803:베베놈:1;804:아고용:2;805:차곡차곡:2;806:두파팡:2;807:제라오라:3;808:멜탄:0;809:멜메탈:3;810:흥나숭:0;811:채키몽:1;812:고릴타:2;813:염버니:0;814:래비풋:1;815:에이스번:2;816:울머기:0;817:누겔레온:1;818:인텔리레온:2;819:탐리스:0;820:요씽리스:1;821:파라꼬:0;822:파크로우:0;823:아머까오:1;824:두루지벌레:0;825:레돔벌레:0;826:이올브:2;827:훔처우:0;828:폭슬라이:1;829:꼬모카:0;830:백솜모카:1;831:우르:0;832:배우르:1;833:깨물부기:0;834:갈가부기:1;835:멍파치:0;836:펄스멍:1;837:탄동:0;840:과사삭벌레:0;841:애프룡:1;842:단지래플:1;843:모래뱀:0;844:사다이사:2;845:윽우지:1;846:찌로꼬치:0;847:꼬치조:1;848:일레즌:0;849:스트린더:2;850:태우지네:0;851:다태우지네:2;852:때때무노:0;853:케오퍼스:1;854:데인차:0;855:포트데스:2;856:몸지브림:0;857:손지브림:0;858:브리무음:2;859:메롱꿍:0;860:쏘겨모:0;861:오롱털:2;862:가로막구리:2;863:나이킹:1;864:산호르곤:2;865:창파나이트:2;867:데스판:1;868:마빌크:0;869:마휘핑:1;871:찌르성게:1;872:누니머기:0;873:모스노우:1;874:돌헨진:1;875:빙큐보:1;876:에써르:1;877:모르페코:1;878:Cufant:0;879:대왕끼리동:2;880:파치래곤:2;881:파치르돈:2;882:어래곤:2;883:어치르돈:2;884:두랄루돈:2;885:드라꼰:0;886:드래런치:1;887:드래펄트:3;888:자시안:3;889:자마젠타:3;890:무한다이노:3;891:치고마:0;892:우라오스:2;894:레지에레키:3;895:레지드라고:3;896:블리자포스:3;897:레이스포스:3;898:버드렉스:2;899:신비록:2;900:사마자르:2;901:다투곰:2;902:대쓰여너:2;903:포푸니크:2;904:장침바루:2;905:러브로스:3;906:나오하:0;907:나로테:1;908:마스카나:2;909:뜨아거:0;910:악뜨거:1;911:라우드본:2;912:꾸왁스:0;913:아꾸왁:1;914:웨이니발:2;915:맛보돈:0;916:퍼퓨돈:1;917:타랜툴라:0;918:트래피더:1;919:콩알뚜기:0;920:엑스레그:1;921:빠모:0;922:빠모트:0;923:빠르모트:1;924:두리쥐:0;925:파밀리쥐:1;926:쫀도기:0;927:바우첼:1;928:미니브:0;930:올리르바:2;932:베베솔트:0;933:스태솔트:0;934:콜로솔트:2;935:카르본:0;936:카디나르마:2;937:파라블레이즈:2;938:빈나두:0;939:찌리배리:1;940:찌리비:0;941:찌리비크:1;946:그푸리:0;948:들눈해:0;951:캡싸이:0;952:스코빌런:1;953:구르데:0;955:하느라기:0;957:어리짱:0;958:벼리짱:0;959:두드리짱:2;960:바다그다:0;961:바닥트리오:1;962:Bombirdier:0;963:맨돌핀:0;964:돌핀맨:1;965:부르롱:0;966:부르르룸:2;967:모토마:2;968:꿈트렁:1;969:초롱순:0;970:킬라플로르:2;971:망망이:0;972:묘두기:1;974:터벅고래:0;975:우락고래:2;976:가비루사:1;977:어써러셔:2;978:싸리용:1;979:저승갓숭:2;980:토오:1;981:키키링:2;982:노고고치:2;983:대도각참:2;984:위대한엄니:2;985:우렁찬꼬리:2;987:날개치는머리:2;988:땅을기는날개:2;989:모래털가죽:2;991:무쇠보따리:2;992:무쇠손:2;994:무쇠독나방:2;995:무쇠가시:2;996:드니차:0;997:드니꽁:1;998:드닐레이브:3;1000:타부자고:2;1004:위유이:2;1005:고동치는달:3;1006:무쇠무인:3;1007:코라이돈:3;1009:굽이치는물결:3;1010:무쇠잎새:3;1011:과미르:1;1012:차데스:0;1013:그우린차:2;1015:이야후:2;1016:기로치:2;1017:오거폰:2;1018:브리두라스:3;1019:과미드라:2;1024:테라파고스:1;1025:복숭악동:3"
    private const val V_RAW = "tackle:몸통박치기:0;headbutt:박치기:1;hyperbeam:파괴광선:3;ember:불꽃세례:0;flamewheel:화염자동차:1;flamethrower:화염방사:2;watergun:물대포:0;bubblebeam:거품광선:1;surf:파도타기:2;vinewhip:덩굴채찍:0;razorleaf:잎날가르기:0;energyball:에너지볼:2;thundershock:전기쇼크:0;spark:스파크:1;thunderbolt:10만볼트:2;powdersnow:눈싸라기:0;icepunch:냉동펀치:1;icebeam:냉동빔:2;karatechop:태권당수:0;brickbreak:깨트리기:1;closecombat:인파이트:3;acid:용해액:0;poisonjab:독찌르기:1;sludgebomb:오물폭탄:2;mudshot:머드숏:0;bulldoze:땅고르기:1;earthquake:지진:2;peck:쪼기:0;wingattack:날개치기:1;airslash:에어슬래시:1;confusion:염동력:0;psybeam:환상빔:1;psychic:사이코키네시스:2;bugbite:벌레먹음:1;xscissor:시저크로스:1;bugbuzz:벌레의야단법석:2;rockthrow:돌떨구기:0;ancientpower:원시의힘:1;stoneedge:스톤에지:2;lick:핥기:0;shadowclaw:섀도크루:1;shadowball:섀도볼:1;dragonbreath:용의숨결:1;dragonclaw:드래곤크루:1;outrage:역린:3;bite:물기:1;crunch:깨물어부수기:1;darkpulse:악의파동:1;metalclaw:메탈크로우:0;ironhead:아이언헤드:1;flashcannon:러스터캐논:1;fairywind:요정의바람:0;drainingkiss:드레인키스:0;moonblast:문포스:2;watershuriken:물수리검:1;doubleteam:그림자분신:1;dragondance:용의춤:0;aquatail:아쿠아테일:2;bodyslam:누르기:1;dig:구멍파기:1;fly:공중날기:2;fireblast:대문자:2;inferno:불기둥:2;firespin:회오리불꽃:0;blastburn:블래스트번:3;thunder:번개:2;volttackle:볼트태클:3;hydropump:하이드로펌프:2;waterpulse:물의파동:1;solarbeam:솔라빔:3;aurasphere:파동탄:1;earthpower:대지의힘:2;rockslide:스톤샤워:1;hurricane:폭풍:2;hypnosis:최면술:0;willowisp:도깨비불:0;nightslash:깜짝베기:1;dracometeor:용성군:3;dragonpulse:용의파동:1;bulletpunch:불릿펀치:0;dazzlinggleam:매지컬샤인:1;extremespeed:신속:1;doubleedge:이판사판태클:3;blizzard:눈보라:2;meteormash:코멧펀치:2;bravebird:브레이브버드:3;steelwing:강철날개:1;irontail:아이언테일:2;powerwhip:파워휩:3;leafblade:리프블레이드:2;leafstorm:리프스톰:3;gigadrain:기가드레인:1;aircutter:에어커터:1;aerialace:제비반환:1;drillpeck:회전부리:1;cut:풀베기:0;feintattack:속여때리기:1;astonish:놀래키기:0;ominouswind:괴상한바람:1;drainpunch:드레인펀치:1;counter:카운터:1;firepunch:불꽃펀치:1;thunderpunch:번개펀치:1;nuzzle:볼부비부비:0;wildcharge:와일드볼트:2;sludgewave:오물웨이브:2;crosspoison:크로스포이즌:1;icywind:얼어붙은바람:0;playrough:치근거리기:2;zenheadbutt:사념의박치기:1;extrasensory:신통력:1;powergem:파워젬:1;strength:괴력:1;takedown:돌진:2;hiddenpower:잠재파워:1;leechlife:흡혈:1;quickattack:전광석화:0;scratch:할퀴기:0"
}
