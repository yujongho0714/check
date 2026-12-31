package com.jungdo.attend.kiosk

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jungdo.attend.data.BodyShot
import com.jungdo.attend.data.Prefs
import com.jungdo.attend.ui.BadRed
import com.jungdo.attend.ui.Muted
import com.jungdo.attend.ui.SectionTitle
import kotlinx.coroutines.delay

/** 번호를 누르고 이만큼은 안 찍고 기다림 (12/30 종호 님 "누르고 5초 뒤부터 찍히게") */
private const val MIN_SEC = 5
/** 지난번에 맞춘 카메라 밝기 칸. 다음 아이는 여기서 시작해서 처음부터 안 번쩍임 */
private var lastEv = 0
/** 이때부터 카메라가 스스로 밝기를 못 바꾸게 잠금 (자리를 잡은 뒤) */
private const val LOCK_MS = 3_000

@androidx.annotation.OptIn(androidx.camera.camera2.interop.ExperimentalCamera2Interop::class)
private fun lockLight(cam: androidx.camera.core.Camera, on: Boolean) { runCatching {
    androidx.camera.camera2.interop.Camera2CameraControl.from(cam.cameraControl).setCaptureRequestOptions(
        androidx.camera.camera2.interop.CaptureRequestOptions.Builder().setCaptureRequestOption(android.hardware.camera2.CaptureRequest.CONTROL_AE_LOCK, on).build())
} }

/** 사람은 보이는데 전신이 아닐 때 기다리는 시간 */
private const val PART_SEC = 20

/**
 * 전신사진 찍는 화면: 머리부터 발까지 다 보이면 저절로 찍고 onDone(사진). 못 찍으면 onDone(null)
 *  - 전신이 아니면 안 찍음. 시간이 지나면 onDone(null) → 등원만 되고 폰의 '사진 없는 아이'에 나옴
 *  - 카메라가 안 켜져도 정해진 시간이 지나면 무조건 끝나서 등원이 막히지 않아요
 *  - extra: 화면 아래에 같이 보여 줄 버튼 (형제 · 하원 · 취소)
 */
@Composable
fun BodyShotScreen(names: String, maxSec: Int, back: Boolean, solo: Boolean = true, say: (String) -> Unit = {}, extra: @Composable () -> Unit = {}, onDone: (Bitmap?) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val finishCb by rememberUpdatedState(onDone)
    val sayCb by rememberUpdatedState(say)
    val soloNow by rememberUpdatedState(solo)
    var checker by remember { mutableStateOf<BodyCheck?>(null) }
    var ended by remember { mutableStateOf(false) }
    fun finish(b: Bitmap?) { if (!ended) { ended = true; finishCb(b) } }

    val view = remember { PreviewView(ctx).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FIT_CENTER } }
    val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build() }
    var ready by remember { mutableStateOf(false) }
    var body by remember { mutableStateOf(Body.NONE) }
    var camera by remember { mutableStateOf<androidx.camera.core.Camera?>(null) }
    var shooting by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }   // 전신 확인이 한 번이라도 됐는지 (안 되는 기기면 시간이 됐을 때 그냥 찍음)
    var count by remember { mutableIntStateOf(MIN_SEC) }   // 찍기 시작할 때까지 남은 초

    DisposableEffect(Unit) {
        var provider: ProcessCameraProvider? = null
        var gone = false
        val main = ContextCompat.getMainExecutor(ctx)
        val pool = java.util.concurrent.Executors.newSingleThreadExecutor()
        val preview = Preview.Builder().build()
        // 전신 확인이 안 되는 기기에서도 시간이 되면 찍히게, 확인 부품이 없으면 그냥 넘어감
        val check = runCatching { BodyCheck { r -> main.execute { if (!gone) { body = r; checked = true } } } }.getOrNull()
        checker = check
        val analysis = androidx.camera.core.ImageAnalysis.Builder().setBackpressureStrategy(androidx.camera.core.ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        if (check != null) analysis.setAnalyzer(pool, check)
        val fut = ProcessCameraProvider.getInstance(ctx)
        fut.addListener({
            if (gone) return@addListener
            runCatching {
                val p = fut.get(); provider = p
                val want = if (back) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                val other = if (back) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val cam = if (p.hasCamera(want)) want else other
                preview.surfaceProvider = view.surfaceProvider
                camera = runCatching { p.bindToLifecycle(owner, cam, preview, capture, analysis) }
                    .getOrElse { p.unbind(preview, capture, analysis); p.bindToLifecycle(owner, cam, preview, capture) }
                ready = true
            }.onFailure { finish(null) }
        }, main)
        onDispose {
            gone = true
            runCatching { provider?.unbind(preview, capture, analysis) }
            analysis.clearAnalyzer(); check?.close(); pool.shutdown()
        }
    }

    // 카메라 밝기 맞추기: 하얗게 날아가면 내리고, 자리를 잡은 뒤엔 갑자기 안 바뀌게 잠금. 안 되는 기기면 아무것도 안 함
    LaunchedEffect(camera) {
        val cam = camera ?: return@LaunchedEffect
        val st = runCatching { cam.cameraInfo.exposureState }.getOrNull() ?: return@LaunchedEffect
        if (!st.isExposureCompensationSupported) return@LaunchedEffect
        val step = st.exposureCompensationStep.toFloat(); val low = st.exposureCompensationRange.lower
        var ev = lastEv.coerceIn(minOf(low, 0), 0); var ms = 0; var locked = false
        runCatching { cam.cameraControl.setExposureCompensationIndex(ev) }
        while (!shooting) {
            delay(300); ms += 300
            val l = checker?.light ?: continue
            if (!locked && ms >= LOCK_MS && body != Body.NONE) { locked = true; lockLight(cam, true) }
            val to = Light.next(ev, low, step, l)
            if (locked && ev == 0 && l.mean < 60f) { locked = false; ms = 0; lockLight(cam, false) }   // 불이 꺼지는 등 너무 어두워지면 다시 맞춤
            if (to != ev) { ev = to; lastEv = ev; runCatching { cam.cameraControl.setExposureCompensationIndex(ev) } }
        }
    }

    LaunchedEffect(ready) {
        if (!ready) { delay(4_000); finish(null); return@LaunchedEffect }
        var full = 0; var passed = 0; var said = 0
        // 처음 5초는 자리 잡는 시간(MIN_SEC). 그 뒤로 전신이 0.5초쯤 이어서 보일 때만 찍음
        // 12/30 종호 님 "전신아닌데 왜찍혀": 전신이 아니면 안 찍음. 사람이 보이면 20초까지 기다리며 3초마다 말해 주고, 그래도 안 되면 사진 없이 등원만
        while (true) {
            delay(100); passed += 100
            count = maxOf(0, MIN_SEC - passed / 1000)
            full = if (body == Body.FULL) full + 1 else 0
            if (passed >= MIN_SEC * 1000 && full >= 5) break
            if (body == Body.PART && passed >= 3_000 && passed - said >= 3_500) { said = passed; sayCb("뒤로 가 주세요. 발까지 보여야 찍혀요") }
            if (body == Body.TURNED && passed >= MIN_SEC * 1000 && passed - said >= 3_500) { said = passed; sayCb("카메라를 봐 주세요") }
            if (body == Body.TURNED && passed >= maxSec * 1000) break   // 전신은 됐는데 계속 다른 데를 보면 시간이 됐을 때 그냥 찍음
            if (!checked && passed >= maxSec * 1000) break
            if (passed >= (if (body == Body.NONE) maxSec else maxOf(maxSec, PART_SEC)) * 1000) { finish(null); return@LaunchedEffect }
        }
        shooting = true
        val spot = if (soloNow && (body == Body.FULL || body == Body.TURNED)) checker?.spot else null   // 형제가 같이 서면 안 자름
        runCatching {
            capture.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val out = runCatching {
                        val b = image.toBitmap()
                        val deg = image.imageInfo.rotationDegrees
                        // 큰 사진을 그대로 돌리면 메모리를 많이 써서 줄이면서 돌림
                        val k = minOf(1f, 2560f / maxOf(b.width, b.height))
                        Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postScale(k, k); postRotate(deg.toFloat()) }, true).let { all ->
                            if (spot == null) all else { val c = BodyCheck.cropBox(all.width, all.height, spot); Bitmap.createBitmap(all, c[0], c[1], c[2], c[3]) }
                        }
                    }.getOrNull()
                    image.close()
                    finish(out)
                }
                override fun onError(e: ImageCaptureException) { finish(null) }
            })
        }.onFailure { finish(null) }
        delay(4_000); finish(null)
    }

    val good = body == Body.FULL || shooting
    Box(Modifier.fillMaxSize().background(Color.Black).border(14.dp, if (good) Color(0xFF22C55E) else Color(0xFFF5C518)), contentAlignment = Alignment.Center) {
        AndroidView({ view }, Modifier.fillMaxSize().padding(14.dp))
        Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(14.dp).background(Color(0xB3000000)).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(names, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(
                if (shooting) "찰칵" else if (good) "좋아요, 그대로 서 있어요" else if (body == Body.TURNED) "좋아요! 이제 카메라를 봐요" else if (body == Body.PART) "더 뒤로! 발까지 보여야 찍혀요" else "뒤로 가서 발자국에 서 주세요",
                color = if (good) Color(0xFF86EFAC) else Color.White, fontSize = 38.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
            )
        }
        if (ready && !shooting && count > 0) Text(
            "$count", color = Color.White, fontSize = 150.sp, fontWeight = FontWeight.Black,
            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 24f)),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 40.dp, bottom = 90.dp),
        )
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp).background(Color(0xF2FFFFFF)).padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) { if (!shooting) extra() }
    }
}

/** 키오스크 관리자 설정: 켜기 · 시간 · 카메라 · 시험 촬영 */
@Composable
fun BodyShotSettings() {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    var on by remember { mutableStateOf(prefs.bodyShotOn) }
    var sec by remember { mutableIntStateOf(prefs.bodyShotWait) }
    var back by remember { mutableStateOf(prefs.bodyShotBack) }
    var msg by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Bitmap?>(null) }
    var forTest by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) msg = "카메라 허용이 꺼져 있어요. 태블릿 설정 → 앱 → 정도 출결 → 권한에서 카메라를 허용해 주세요"
        else { msg = ""; if (forTest) testing = true else { on = true; prefs.bodyShotOn = true } }
    }

    SectionTitle("등원 전신사진 (분실물 찾기)")
    Text("아이가 그날 처음 번호를 누르면 카메라가 켜지고, ${MIN_SEC}초 뒤부터 전신이 다 보이고 얼굴이 정면이면 저절로 찍고 등원돼요. 전신이 안 보이면 안 찍고 등원만 돼요. 하원과 지도진은 안 찍어요. ${BodyShot.KEEP_DAYS}일 뒤에 저절로 지워져요. ", color = Muted, fontSize = 13.sp)
    if (!BodyShot.hasCamera(ctx)) { Text("이 기기에는 카메라가 없어요", color = BadRed); return }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("등원할 때 전신사진 찍기", fontSize = 18.sp, modifier = Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = { v ->
            if (!v) { on = false; prefs.bodyShotOn = false }
            else if (BodyShot.allowed(ctx)) { on = true; prefs.bodyShotOn = true }
            else { forTest = false; ask.launch(Manifest.permission.CAMERA) }
        })
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("최대 기다릴 시간", fontSize = 16.sp)
        listOf(6, 8, 10).forEach { n -> FilterChip(selected = sec == n, onClick = { sec = n; prefs.bodyShotWait = n }, label = { Text("${n}초") }) }
        Spacer(Modifier.width(12.dp))
        Text("카메라", fontSize = 16.sp)
        listOf(false to "앞쪽", true to "뒤쪽").forEach { (v, l) -> FilterChip(selected = back == v, onClick = { back = v; prefs.bodyShotBack = v }, label = { Text(l) }) }
    }
    Button(onClick = { if (BodyShot.allowed(ctx)) testing = true else { forTest = true; ask.launch(Manifest.permission.CAMERA) } }) { Text("시험으로 찍어 보기 (저장 안 함)") }
    if (msg.isNotBlank()) Text(msg, color = BadRed)

    if (testing) Dialog(onDismissRequest = { testing = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BodyShotScreen("시험 촬영", sec, back, extra = { com.jungdo.attend.ui.game.GameTextButton("그만하기", 20.sp) { testing = false } }) { b -> testing = false; if (b == null) msg = "전신이 안 보여서 안 찍었어요. 더 뒤에 서서 다시 해 보세요" else { msg = ""; result = BodyShot.crop(b, 1) } }
    }
    result?.let { b ->
        Dialog(onDismissRequest = { result = null }) {
            Column(Modifier.background(Color.White).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("이렇게 저장돼요. 머리와 신발이 다 보이나요?", color = Color.Black, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Image(b.asImageBitmap(), null, Modifier.weight(1f, fill = false))
                Button(onClick = { result = null }) { Text("닫기") }
            }
        }
    }
}
