package com.jungdo.attend.ui

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebViewClient
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jungdo.attend.data.PokeGift
import com.jungdo.attend.data.Repo
import com.jungdo.attend.data.Student
import com.jungdo.attend.ui.game.GameButton
import com.jungdo.attend.ui.game.LocalGameTheme
import com.jungdo.attend.ui.game.PixelText
import com.jungdo.attend.ui.game.gameMuted

/**
 * 보관함의 "⚡ 포켓몬" 탭: 포켓몬 어드벤처 출석 뽑기
 *  - 포켓몬 뽑기 / 기술 뽑기 (처음 한 번씩 무료) → 가방에 들어감
 *  - 가방에서 [사용] → 본인 휴대폰 번호 입력 → 그 번호로 선물 코드 + 게임 주소 문자가 바로 감
 *  - 실수로 닫혀도 가방에 남아 있고, 보낸 코드는 계속 보이며 [다시 보내기] 가능
 */
@Composable
fun PokeGiftPanel(s: Student, modifier: Modifier = Modifier) {
    val theme = LocalGameTheme.current
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var last by remember { mutableStateOf<PokeGift.Item?>(null) }
    var sendRaw by remember { mutableStateOf<String?>(null) }
    var anim by remember { mutableStateOf<PokeGift.Item?>(null) }
    var qrAsk by remember { mutableStateOf(false) }
    var qrNum by remember { mutableStateOf<String?>(null) }
    var smsId by remember { mutableStateOf<String?>(null) }
    var instQr by remember { mutableStateOf(false) }
    var cardQr by remember { mutableStateOf(false) }
    val freeP = !s.pokeFree.contains("P")
    val freeM = !s.pokeFree.contains("M")
    val bag = s.pokeBag.mapNotNull { r -> PokeGift.parse(r)?.let { r to it } }.sortedWith(compareBy({ it.second.used }, { -it.second.rar }))
    var showGot by remember { mutableStateOf(false) }
    val newBag = bag.filter { !it.second.used } // 받은 것(QR·문자)은 목록에서 숨겨요
    val shown = if (showGot) bag else newBag

    fun pull(kind: String) {
        if (busy) return
        busy = true; msg = ""
        PokeGift.pull(s.id, kind) { r, err -> busy = false; last = r; if (err != null) msg = err else if (r != null) anim = r }
    }
    fun pull10(kind: String) {
        if (busy) return
        busy = true; msg = ""
        PokeGift.pull10(s.id, kind) { L, err -> busy = false
            if (err != null) msg = err else if (L != null) {
                val best = L.maxWith(compareBy({ it.rar }, { it.sh })); last = best; anim = best
                val c = L.groupingBy { it.rar }.eachCount()
                msg = "10회 뽑기 결과: " + c.keys.sortedDescending().joinToString(" · ") { "${PokeGift.RAR[it]} ${c[it]}" } + " · 가방에 10개 넣었어요"
            } }
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        PixelText("포켓몬 어드벤처로 받기", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text("포켓몬은 이제 '정도 카드팩'에서 카드를 뽑으면 게임에 자동으로 들어가요. 예전에 뽑아 둔 것은 아래에서 받을 수 있어요.", color = gameMuted(), fontSize = 13.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        GameButton("📱 QR로 한 번에 받기 (새 포켓몬·기술 ${newBag.size}개 + 내 캐릭터·장비 + 도장 미션)", onClick = { qrAsk = true },
            modifier = Modifier.fillMaxWidth().height(56.dp), color = theme.secondary, fontSize = 18.sp, sound = null)
        Spacer(Modifier.height(6.dp))
        GameButton("🎮 게임 설치 QR (처음 한 번)", onClick = { instQr = true }, modifier = Modifier.fillMaxWidth().height(50.dp), color = theme.primary, fontSize = 17.sp, sound = null)
        Spacer(Modifier.height(6.dp))
        GameButton("정도 카드팩 · 내 폰으로 이어 하기 QR", onClick = { cardQr = true }, modifier = Modifier.fillMaxWidth().height(54.dp), color = theme.secondary, fontSize = 18.sp, sound = null)
        smsId?.let { SmsStatusText(it) }
        if (busy) Text("뽑는 중…", color = gameMuted(), fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
        if (msg.isNotBlank()) Text(msg, color = BadRed, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
        last?.let { it ->
            Text("🎉 [${PokeGift.RAR[it.rar]}] ${it.label}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(PokeGift.RARC[it.rar]), modifier = Modifier.padding(top = 6.dp))
            Text("가방에 들어갔어요! 아래에서 [사용]을 눌러 내 폰으로 받으세요.", color = gameMuted(), fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("🎒 아직 안 받은 것 ${newBag.size}개", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
            if (bag.size > newBag.size) TextButton(onClick = { showGot = !showGot }) { Text(if (showGot) "받은 것 숨기기" else "받은 것 보기 (${bag.size - newBag.size})", fontSize = 15.sp) }
        }
        if (shown.isEmpty()) Text("다 받았어요!", color = gameMuted(), fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        LazyColumn(Modifier.weight(1f, fill = true).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(shown, key = { it.second.id }) { (raw, it) ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (it.used) Color(0x14808080) else Color(0x2222C55E)).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("[${PokeGift.RAR[it.rar]}] ${it.label}", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(PokeGift.RARC[it.rar]))
                        if (it.code == "QR") Text("QR로 보냈어요 · 게임에서 QR을 찍으면 들어가요", fontSize = 13.sp, color = gameMuted())
                        else if (it.used) Text("코드 ${it.code} · ${mask(it.sentTo)}(으)로 보냄", fontSize = 13.sp, color = gameMuted())
                        else Text("아직 안 받았어요", fontSize = 13.sp, color = gameMuted())
                    }
                    GameButton(if (it.used) "다시 보내기" else "사용", onClick = { sendRaw = raw }, modifier = Modifier.height(52.dp), color = if (it.used) theme.secondary else theme.primary, fontSize = 17.sp)
                }
            }
        }
    }

    anim?.let { a -> PackOpenDialog(a) { anim = null } }
    if (instQr) InstallQrDialog { instQr = false }
    if (cardQr) CardPackQrDialog(s) { cardQr = false }

    if (qrAsk) {
        var phone by remember { mutableStateOf(bag.mapNotNull { it.second.sentTo.takeIf { t -> t.isNotBlank() } }.firstOrNull() ?: "") }
        var err by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { qrAsk = false },
            title = { Text("내 휴대폰 번호", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("게임에 넣은 내 번호와 같아야 받을 수 있어요. (부모님 번호 말고 내 번호!)", fontSize = 15.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = phone, onValueChange = { v -> phone = v.filter { c -> c.isDigit() }.take(11) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), placeholder = { Text("01012345678") })
                    if (err.isNotBlank()) Text(err, color = BadRed, fontSize = 14.sp)
                }
            },
            confirmButton = { TextButton(onClick = {
                val n = PokeGift.norm(phone)
                if (n.length < 10 || !n.startsWith("01")) err = "휴대폰 번호를 다시 확인해 주세요" else { qrAsk = false; qrNum = n }
            }) { Text("QR 보기", fontSize = 17.sp, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { qrAsk = false }) { Text("닫기") } },
        )
    }
    qrNum?.let { n ->
        val items = bag.map { it.second }
        val me = if (s.dress.isNotEmpty() || s.dressEquip.isNotEmpty()) com.jungdo.attend.data.MeCode.code(s.dress, s.dressEquip, n) else null
        val dj = PokeGift.dojoParam(s.level, s.streak, s.belt, n)
        val link = (if (items.isNotEmpty()) PokeGift.bulkLink(items, n) + (me?.let { "&me=$it" } ?: "") else "https://${PokeGift.GAME_URL}/?" + (me?.let { "me=$it&" } ?: "")) + (if (items.isNotEmpty()) "&" else "") + dj + "&at=" + PokeGift.attToken(s.id)
        LaunchedEffect(n) { if (items.isNotEmpty()) PokeGift.markQr(s.id, n) }
        BulkQrDialog(link, bag.size, me != null) { qrNum = null }
    }

    sendRaw?.let { raw ->
        var phone by remember(raw) { mutableStateOf(PokeGift.parse(raw)?.sentTo ?: "") }
        var err by remember(raw) { mutableStateOf("") }
        var sending by remember(raw) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!sending) sendRaw = null },
            title = { Text("내 휴대폰 번호", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("내 폰 번호를 써 주세요. (부모님 번호 말고 내 번호!)\n게임에서도 같은 번호를 넣어야 선물을 받을 수 있어요.", fontSize = 15.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = phone, onValueChange = { v -> phone = v.filter { c -> c.isDigit() }.take(11) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), placeholder = { Text("01012345678") })
                    if (err.isNotBlank()) Text(err, color = BadRed, fontSize = 14.sp)
                    if (sending) Text("보내는 중…", color = gameMuted(), fontSize = 14.sp)
                }
            },
            confirmButton = {
                TextButton(enabled = !sending, onClick = {
                    sending = true; err = ""
                    PokeGift.send(s.id, s.name, raw, phone, onSent = { smsId = it }) { code, e ->
                        sending = false
                        if (e != null) err = e else { msg = "📩 ${mask(PokeGift.norm(phone))}(으)로 문자 요청 · 코드 $code"; sendRaw = null }
                    }
                }) { Text("문자로 받기", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(enabled = !sending, onClick = { sendRaw = null }) { Text("닫기") } },
        )
    }
}

private fun mask(n: String) = if (n.length >= 10) n.take(3) + "-****-" + n.takeLast(4) else n

/**
 * 뽑기 직후 카드팩 뜯기 연출: 앱 안 assets/cardpack (게임과 같은 연출 · 인터넷 없이 바로 떠요. 초상화만 인터넷)
 * 혹시 웹뷰가 안 그려지면 앱 안의 간단한 연출(NativePackReveal)로 바꿔요.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun PackOpenDialog(item: PokeGift.Item, onDone: () -> Unit) {
    fun e(v: String) = java.net.URLEncoder.encode(v, "UTF-8")
    val name = if (item.kind == "P") PokeGift.megaName(item.idx) ?: PokeGift.MONS.firstOrNull { it.dex == item.idx }?.name ?: "포켓몬" else PokeGift.MOVES.getOrNull(item.idx)?.name ?: "기술"
    val sub = if (item.kind == "P") "Lv.${item.lv}" else "기술 카드"
    val img = if (item.kind == "P") "https://${PokeGift.GAME_URL}/pk/portrait/" + PokeGift.baseDex(item.idx).toString().padStart(4, '0') + "/Normal.png" else ""
    val url = "https://appassets.androidplatform.net/assets/cardpack/index.html?k=${item.kind}&r=${item.rar}&sh=${item.sh}&n=${e(name)}&s=${e(sub)}&img=${e(img)}"
    var failed by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF05050C))) {
            if (failed) {
                NativePackReveal(item, onDone)
            } else {
                AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
                    val loader = androidx.webkit.WebViewAssetLoader.Builder()
                        .addPathHandler("/assets/", androidx.webkit.WebViewAssetLoader.AssetsPathHandler(ctx)).build()
                    WebView(ctx).apply {
                        layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        setBackgroundColor(0xFF05050C.toInt())
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? = loader.shouldInterceptRequest(r.url)
                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (request.isForMainFrame) failed = true
                            }
                            override fun onPageFinished(view: WebView, u: String?) {
                                view.postDelayed({
                                    view.evaluateJavascript("(function(){return document.querySelectorAll('canvas').length})()") { r -> if (r?.trim('"') == "0") failed = true }
                                }, 2500)
                            }
                        }
                        addJavascriptInterface(object { @JavascriptInterface fun packDone() { post { onDone() } } }, "Android")
                        loadUrl(url)
                    }
                })
            }
            TextButton(onClick = onDone, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) { Text("✕ 닫기", color = Color.White, fontSize = 18.sp) }
        }
    }
}


/** 인터넷 없이도 보이는 앱 안 카드팩 연출: 팩이 흔들림 → 눌러서 뜯기 → 카드가 튀어나옴 → 눌러서 닫기 */
@Composable
private fun NativePackReveal(item: PokeGift.Item, onDone: () -> Unit) {
    var opened by remember { mutableStateOf(false) }
    val inf = rememberInfiniteTransition()
    val wob by inf.animateFloat(-7f, 7f, infiniteRepeatable(tween(240, easing = LinearEasing), RepeatMode.Reverse))
    val sc = remember { Animatable(0.15f) }
    LaunchedEffect(opened) { if (opened) sc.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 170f)) }
    val col = Color(PokeGift.RARC[item.rar])
    Box(
        Modifier.fillMaxSize().clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { if (!opened) opened = true else onDone() },
        contentAlignment = Alignment.Center,
    ) {
        if (!opened) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🎁", fontSize = 140.sp, modifier = Modifier.graphicsLayer { rotationZ = wob })
                Text("눌러서 뜯기!", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            Column(
                Modifier.graphicsLayer { scaleX = sc.value; scaleY = sc.value }
                    .clip(RoundedCornerShape(24.dp)).background(Color(0xFF14142A)).border(4.dp, col, RoundedCornerShape(24.dp)).padding(horizontal = 40.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("★".repeat(item.rar + 1), color = col, fontSize = 30.sp)
                Text(if (item.kind == "P") (if (item.sh == 1) "✨" else "⚡") else "📀", fontSize = 100.sp)
                Text(item.label, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("[${PokeGift.RAR[item.rar]}]", color = col, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text("가방에 들어갔어요!\n화면을 누르면 닫혀요", color = Color(0xFFCCCCDD), fontSize = 16.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

/** 문자 실제로 나갔는지 보여주기 (출석 문자 보내는 폰 = 서버가 보내요) */
@Composable
fun SmsStatusText(id: String) {
    var st by remember(id) { mutableStateOf("⏳ 문자 보내는 중… (도장 서버 폰이 보내요)") }
    var col by remember(id) { mutableStateOf(Color(0xFF6B7280)) }
    DisposableEffect(id) {
        val reg = com.jungdo.attend.data.Bulk.col().document(id).addSnapshotListener { d, _ ->
            if (d == null || !d.exists()) return@addSnapshotListener
            val r = (d.get("results") as? Map<*, *>)?.get("0") as? String
            when {
                r == "OK" -> { st = "✅ 문자 보냈어요! 내 폰 문자함을 확인해요"; col = Color(0xFF16A34A) }
                r != null -> { st = "❌ 문자 실패: $r\n→ 위의 📱 QR로 받기를 써 주세요"; col = Color(0xFFE5484D) }
                d.getString("status") == "SENDING" -> st = "📤 서버 폰이 보내는 중…"
            }
        }
        onDispose { reg.remove() }
    }
    LaunchedEffect(id) {
        kotlinx.coroutines.delay(45_000)
        if (st.startsWith("⏳")) { st = "⚠️ 아직 안 나갔어요. 도장 서버 폰(문자 보내는 폰)이 켜져 있는지 확인해 주세요.\n지금 바로 받으려면 📱 QR로 받기!"; col = Color(0xFFE5484D) }
    }
    Text(st, color = col, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
}


/** 정도 카드팩을 키오스크 안에서 바로 열어요 (출결번호 + 원생 연결표로 자동 로그인 · kiosk=1 이면 앞사람 기록을 안 보여 줌) */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CardPackPanel(s: Student, modifier: Modifier = Modifier) {
    val no = PokeGift.cardNo(s)
    val url = "https://yujongho0714.github.io/attack/cards/?no=$no&tk=${PokeGift.attToken(s.id)}&n=${java.net.URLEncoder.encode(s.name.trim(), "UTF-8")}&kiosk=1"
    LaunchedEffect(s.id) { PokeGift.arcMark(s) }   // 폰에서 출결번호로 들어올 때 찾을 수 있게
    var failed by remember(s.id) { mutableStateOf(false) }
    val sid = s.id
    val goldNow = remember(s.id) { java.util.concurrent.atomic.AtomicInteger(s.gold) }
    SideEffect { goldNow.set(s.gold) }
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFFEAF2FF))) {
        if (failed) {
            Column(Modifier.align(Alignment.Center).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("카드팩을 못 불러왔어요", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1B2747))
                Text("인터넷 연결을 확인하고 다시 눌러 주세요", fontSize = 15.sp, color = Color(0xFF5D6B8F))
                TextButton(onClick = { failed = false }) { Text("다시 열기", fontSize = 18.sp) }
            }
        } else {
            androidx.compose.runtime.key(sid) { AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                    setBackgroundColor(0xFFEAF2FF.toInt())
                    val wv = this
                    addJavascriptInterface(object {
                        @android.webkit.JavascriptInterface fun gold(): Int = goldNow.get()
                        // 12/30 팩 뜯기는 키오스크에서 하루 한 번 (구경은 언제든)
                        @android.webkit.JavascriptInterface fun canPull(): Boolean = com.jungdo.attend.data.OnceADay.canPull(ctx, s, com.jungdo.attend.data.OnceADay.CARD)
                        @android.webkit.JavascriptInterface fun pulled() { com.jungdo.attend.data.OnceADay.pulled(ctx, s, com.jungdo.attend.data.OnceADay.CARD) }
                        @android.webkit.JavascriptInterface fun spend(n: Int, cb: String) {
                            val f = cb.filter { it.isLetterOrDigit() || it == '_' }
                            Repo.spendGoldSafe(sid, n) { ok, left ->
                                if (left >= 0) goldNow.set(left)
                                wv.post { wv.evaluateJavascript("window.$f && window.$f($ok,$left)", null) }
                            }
                        }
                    }, "JDKiosk")
                    webViewClient = object : WebViewClient() {
                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                            if (request.isForMainFrame) failed = true
                        }
                    }
                    loadUrl(url)
                }
            }, onRelease = { it.stopLoading(); it.destroy() }) }
        }
    }
}

/** 정도 카드팩 QR: 찍으면 내 폰에서 바로 내 카드 기록으로 열려요 (출결번호 + 원생 연결표, 이름 · 전화번호는 안 들어가요) */
@Composable
fun CardPackQrDialog(s: Student, onDone: () -> Unit) {
    val no = PokeGift.cardNo(s)
    val link = "https://yujongho0714.github.io/attack/cards/?no=$no&tk=${PokeGift.attToken(s.id)}&n=${java.net.URLEncoder.encode(s.name.trim(), "UTF-8")}"
    LaunchedEffect(s.id) { PokeGift.arcMark(s) }
    val bmp = remember { qrBmp(link) }
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFFEAF2FF)).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("정도 카드팩", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1B2747))
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.Image(bitmap = bmp, contentDescription = "QR", modifier = Modifier.size(320.dp).clip(RoundedCornerShape(12.dp)))
            Spacer(Modifier.height(8.dp))
            Text("내 폰 카메라로 찍고 뜨는 링크를 누르면\n집에서도 내 카드로 팩을 뜯을 수 있어요", fontSize = 15.sp, textAlign = TextAlign.Center, color = Color(0xFF1B2747))
            TextButton(onClick = onDone) { Text("닫기", fontSize = 18.sp, color = Color(0xFF1B2747)) }
        }
    }
}

/** 보관함 왼쪽 계급·학년 밑: 폰으로 내 카드함 바로 열기 QR (12/24 관장님 "왼쪽 계급 밑에 qr 넣으면 되지"). 누르면 크게.
 *  주소에는 출결번호와 연결표만 들어가고 이름은 안 넣어요. 관장님 계정은 안 보여 줌 */
@Composable
fun CardQrSide(s: Student, width: androidx.compose.ui.unit.Dp) {
    val no = PokeGift.cardNo(s)
    if (no.isBlank() || no == "0714") return
    val link = "https://yujongho0714.github.io/attack/cards/?v=binder&no=$no&tk=${PokeGift.attToken(s.id)}"
    val bmp = remember(link) { runCatching { qrModules(link) }.getOrNull() } ?: return
    var big by remember(s.id) { mutableStateOf(false) }
    if (big) CardPackQrDialog(s) { big = false }
    Column(
        Modifier.padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).clickable { big = true },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.Image(
            bitmap = bmp, contentDescription = "내 카드함 QR",
            filterQuality = androidx.compose.ui.graphics.FilterQuality.None,
            modifier = Modifier.size(minOf(width, 210.dp)).clip(RoundedCornerShape(10.dp)),
        )
        Text("폰으로 찍으면\n내 카드함이 열려요", fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            color = gameMuted(), modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
    }
}

/** QR 을 칸 하나 = 점 하나로 만들어요 (화면에서 또렷하게 키움, 바로 그려져서 안 버벅임) */
private fun qrModules(link: String): androidx.compose.ui.graphics.ImageBitmap {
    val m = com.google.zxing.qrcode.QRCodeWriter().encode(link, com.google.zxing.BarcodeFormat.QR_CODE, 0, 0,
        mapOf(com.google.zxing.EncodeHintType.MARGIN to 3, com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M))
    val px = IntArray(m.width * m.height) { if (m.get(it % m.width, it / m.width)) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    return android.graphics.Bitmap.createBitmap(px, m.width, m.height, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** 게임 설치 QR: 폰 카메라로 찍으면 설치 안내 화면이 떠요 */
@Composable
fun InstallQrDialog(onDone: () -> Unit) {
    val link = "https://${PokeGift.GAME_URL}/?install=1"
    val bmp = remember { qrBmp(link) }
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFFFFD23F)).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🎮 포켓몬 어드벤처 설치", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1C2550))
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.Image(bitmap = bmp, contentDescription = "QR", modifier = Modifier.size(320.dp).clip(RoundedCornerShape(12.dp)))
            Spacer(Modifier.height(8.dp))
            Text("내 폰 카메라로 찍고 → 뜨는 링크 누르기\n안드로이드: [📲 지금 설치하기]  ·  아이폰: 공유 → 홈 화면에 추가", fontSize = 15.sp, textAlign = TextAlign.Center, color = Color(0xFF1C2550))
            TextButton(onClick = onDone) { Text("닫기", fontSize = 18.sp, color = Color(0xFF1C2550)) }
        }
    }
}

private fun qrBmp(link: String): androidx.compose.ui.graphics.ImageBitmap {
    val m = com.google.zxing.qrcode.QRCodeWriter().encode(link, com.google.zxing.BarcodeFormat.QR_CODE, 640, 640,
        mapOf(com.google.zxing.EncodeHintType.MARGIN to 2, com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M))
    val b = android.graphics.Bitmap.createBitmap(m.width, m.height, android.graphics.Bitmap.Config.RGB_565)
    for (y in 0 until m.height) for (x in 0 until m.width) b.setPixel(x, y, if (m.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
    return b.asImageBitmap()
}

/** 가방 전부를 QR 하나로 (게임: 메뉴 → 🎁 선물 → 📷 QR 찍기, 또는 폰 카메라로 찍기) */
@Composable
private fun BulkQrDialog(link: String, count: Int, withMe: Boolean, onDone: () -> Unit) {
    val bmp = remember(link) {
        val m = com.google.zxing.qrcode.QRCodeWriter().encode(link, com.google.zxing.BarcodeFormat.QR_CODE, 720, 720,
            mapOf(com.google.zxing.EncodeHintType.MARGIN to 2, com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.L))
        val b = android.graphics.Bitmap.createBitmap(m.width, m.height, android.graphics.Bitmap.Config.RGB_565)
        for (y in 0 until m.height) for (x in 0 until m.width) b.setPixel(x, y, if (m.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        b.asImageBitmap()
    }
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("📱 포켓몬·기술 ${count}개" + (if (withMe) " + 내 캐릭터·장비" else "") + " 한 번에 받기", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2C3050))
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.Image(bitmap = bmp, contentDescription = "QR", modifier = Modifier.size(340.dp))
            Spacer(Modifier.height(8.dp))
            Text("내 폰 포켓몬 게임 → 메뉴 → 🎁 선물 → 📷 QR 찍기\n(또는 폰 카메라로 찍고 뜨는 링크 누르기)", fontSize = 15.sp, textAlign = TextAlign.Center, color = Color(0xFF2C3050))
            Text("이미 받은 건 다시 안 들어가요. 새로 뽑으면 또 찍으면 돼요!", fontSize = 13.sp, color = Color(0xFF6B7280))
            TextButton(onClick = onDone) { Text("닫기", fontSize = 18.sp) }
        }
    }
}
