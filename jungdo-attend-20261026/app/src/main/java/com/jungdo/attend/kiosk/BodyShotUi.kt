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
import com.jungdo.attend.ui.game.GameTextButton
import kotlinx.coroutines.delay

/**
 * 전신사진 찍는 화면: 카메라 미리보기 + 숫자 세기 → 찍고 onDone(사진). 못 찍으면 onDone(null)
 * 카메라가 안 켜져도 출결이 막히지 않게 정해진 시간이 지나면 무조건 끝나요
 */
@Composable
fun BodyShotScreen(names: String, seconds: Int, back: Boolean, onDone: (Bitmap?) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val finishCb by rememberUpdatedState(onDone)
    var ended by remember { mutableStateOf(false) }
    fun finish(b: Bitmap?) { if (!ended) { ended = true; finishCb(b) } }

    val view = remember { PreviewView(ctx).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FIT_CENTER } }
    val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
    var ready by remember { mutableStateOf(false) }
    var left by remember { mutableIntStateOf(seconds) }
    var shooting by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        var provider: ProcessCameraProvider? = null
        var gone = false
        val preview = Preview.Builder().build()
        val fut = ProcessCameraProvider.getInstance(ctx)
        fut.addListener({
            if (gone) return@addListener
            runCatching {
                val p = fut.get(); provider = p
                val want = if (back) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                val other = if (back) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                preview.surfaceProvider = view.surfaceProvider
                p.bindToLifecycle(owner, if (p.hasCamera(want)) want else other, preview, capture)
                ready = true
            }.onFailure { finish(null) }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose { gone = true; runCatching { provider?.unbind(preview, capture) } }
    }

    LaunchedEffect(ready) {
        if (!ready) { delay(4_000); finish(null); return@LaunchedEffect }
        while (left > 0) { delay(1_000); left-- }
        shooting = true
        runCatching {
            capture.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val out = runCatching {
                        val b = image.toBitmap()
                        val deg = image.imageInfo.rotationDegrees
                        // 큰 사진을 그대로 돌리면 메모리를 많이 써서 줄이면서 돌림
                        val k = minOf(1f, 1600f / maxOf(b.width, b.height))
                        Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postScale(k, k); postRotate(deg.toFloat()) }, true)
                    }.getOrNull()
                    image.close()
                    finish(out)
                }
                override fun onError(e: ImageCaptureException) { finish(null) }
            })
        }.onFailure { finish(null) }
        delay(4_000); finish(null)
    }

    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView({ view }, Modifier.fillMaxSize())
        Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Color(0xB3000000)).padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("$names, 발자국에 서 주세요", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("머리부터 신발까지 나오게 서요", color = Color(0xFFE5E7EB), fontSize = 20.sp)
        }
        Text(
            if (shooting) "찰칵" else if (ready) "$left" else "",
            color = Color.White, fontSize = 150.sp, fontWeight = FontWeight.Black,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 48.dp),
        )
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp).background(Color(0xE6FFFFFF)).padding(horizontal = 18.dp)) {
            GameTextButton("안 찍을래요", 20.sp) { finish(null) }
        }
    }
}

/** 키오스크 관리자 설정: 켜기 · 시간 · 카메라 · 시험 촬영 */
@Composable
fun BodyShotSettings() {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    var on by remember { mutableStateOf(prefs.bodyShotOn) }
    var sec by remember { mutableIntStateOf(prefs.bodyShotSec) }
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
    Text("등원을 누르면 하루 한 번 전신사진을 찍어요. ${BodyShot.KEEP_DAYS}일 뒤에 저절로 지워져요. 부모님 동의를 받은 다음 켜 주세요.", color = Muted, fontSize = 13.sp)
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
        Text("물러설 시간", fontSize = 16.sp)
        listOf(3, 5, 7).forEach { n -> FilterChip(selected = sec == n, onClick = { sec = n; prefs.bodyShotSec = n }, label = { Text("${n}초") }) }
        Spacer(Modifier.width(12.dp))
        Text("카메라", fontSize = 16.sp)
        listOf(false to "앞쪽", true to "뒤쪽").forEach { (v, l) -> FilterChip(selected = back == v, onClick = { back = v; prefs.bodyShotBack = v }, label = { Text(l) }) }
    }
    Button(onClick = { if (BodyShot.allowed(ctx)) testing = true else { forTest = true; ask.launch(Manifest.permission.CAMERA) } }) { Text("시험으로 찍어 보기 (저장 안 함)") }
    if (msg.isNotBlank()) Text(msg, color = BadRed)

    if (testing) Dialog(onDismissRequest = { testing = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BodyShotScreen("시험 촬영", sec, back) { b -> testing = false; if (b == null) msg = "사진을 찍지 못했어요" else { msg = ""; result = BodyShot.crop(b, 1) } }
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
