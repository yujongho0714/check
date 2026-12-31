package com.jungdo.attend.kiosk

import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions

/** 카메라에 보이는 몸 상태: 없음 · 일부 · 전신인데 얼굴이 정면이 아님 · 전신 + 정면 */
enum class Body { NONE, PART, TURNED, FULL }

/**
 * 12/31 종호 님 "출결 때 카메라 갑자기 왜 밝아져": 어두운 옷을 입은 아이가 서면 카메라가 스스로 밝기를 올려 바닥 · 벽이 하얗게 날아가던 것.
 *  화면 가운데 밝기를 재서 너무 밝으면 카메라 밝기를 조금씩 내림. 원래보다 더 밝게는 절대 안 올림
 *  mean: 평균 밝기(0~255), blown: 하얗게 날아간 곳의 비율(0~1)
 */
class Light(val mean: Float, val blown: Float) {
    companion object {
        // 기준 숫자는 여기 한곳에
        private const val WHITE = 240          // 이보다 밝으면 하얗게 날아간 것
        private const val TOO_BLOWN = 0.05f
        private const val TOO_BRIGHT = 150f
        private const val OK_BLOWN = 0.015f
        private const val TOO_DARK = 85f       // 아이까지 어두워지지 않게 (창문이 뒤에 있을 때)
        private const val STEP_EV = 0.34f      // 한 번에 바꾸는 폭
        private const val LOWEST_EV = -2f

        fun measure(p: ImageProxy): Light {
            val y = p.planes[0]; val buf = y.buffer; val rs = y.rowStride; val ps = y.pixelStride
            var sum = 0L; var hi = 0; var n = 0
            for (r in p.height / 6 until p.height * 5 / 6 step 6) for (c in p.width / 6 until p.width * 5 / 6 step 6) {
                val v = buf.get(r * rs + c * ps).toInt() and 255
                sum += v; if (v >= WHITE) hi++; n++
            }
            return if (n == 0) Light(120f, 0f) else Light(sum.toFloat() / n, hi.toFloat() / n)
        }

        /** 다음 밝기 칸. now: 지금 칸(0이 원래 밝기), lowest: 카메라가 되는 가장 낮은 칸, stepEv: 한 칸의 크기 */
        fun next(now: Int, lowest: Int, stepEv: Float, l: Light): Int {
            if (stepEv <= 0f || lowest >= 0) return 0
            val by = maxOf(1, Math.round(STEP_EV / stepEv)); val floor = maxOf(lowest, Math.round(LOWEST_EV / stepEv))
            return when {
                l.mean > TOO_BRIGHT || (l.blown > TOO_BLOWN && l.mean > TOO_DARK + 15f) -> now - by
                l.mean < TOO_DARK || (l.blown < OK_BLOWN && l.mean < TOO_DARK + 20f) -> now + by
                else -> now
            }.coerceIn(floor, 0)
        }
    }
}

/** 12/30 전신 확인: 머리부터 발까지 다 보이면 FULL. 태블릿 안에서만 계산해요 */
class BodyCheck(private val onResult: (Body) -> Unit) : ImageAnalysis.Analyzer {
    private val detector = PoseDetection.getClient(PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build())

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(proxy: ImageProxy) {
        val img = proxy.image
        if (img == null) { proxy.close(); return }
        runCatching { light = Light.measure(proxy) }
        val deg = proxy.imageInfo.rotationDegrees
        val w = if (deg % 180 == 0) proxy.width else proxy.height
        val h = if (deg % 180 == 0) proxy.height else proxy.width
        runCatching {
            detector.process(InputImage.fromMediaImage(img, deg))
                .addOnSuccessListener { onResult(judge(it, w, h)) }
                .addOnCompleteListener { proxy.close() }
        }.onFailure { proxy.close() }
    }

    /** 지금 화면 밝기 (카메라 밝기를 맞출 때 씀) */
    @Volatile var light: Light? = null
        private set

    /** 마지막으로 전신이 보인 자리 [코 세로, 발목 세로, 가운데 가로] (0~1). 사진을 아이 쪽으로 자를 때 씀 */
    @Volatile var spot: FloatArray? = null
        private set

    fun close() { runCatching { detector.close() } }

    private fun judge(p: Pose, w: Int, h: Int): Body {
        fun pt(t: Int): FloatArray? = p.getPoseLandmark(t)?.let { floatArrayOf(it.position.x / w, it.position.y / h, it.inFrameLikelihood) }
        return judge(
            nose = pt(PoseLandmark.NOSE), shoulderL = pt(PoseLandmark.LEFT_SHOULDER), shoulderR = pt(PoseLandmark.RIGHT_SHOULDER),
            footL = pt(PoseLandmark.LEFT_ANKLE), footR = pt(PoseLandmark.RIGHT_ANKLE), aspect = w.toFloat() / h,
        ).let { if (it == Body.FULL && !front(pt(PoseLandmark.NOSE), pt(PoseLandmark.LEFT_EAR), pt(PoseLandmark.RIGHT_EAR), pt(PoseLandmark.LEFT_SHOULDER), pt(PoseLandmark.RIGHT_SHOULDER), (maxOf(p.getPoseLandmark(PoseLandmark.LEFT_ANKLE)?.position?.y ?: 0f, p.getPoseLandmark(PoseLandmark.RIGHT_ANKLE)?.position?.y ?: 0f) - (p.getPoseLandmark(PoseLandmark.NOSE)?.position?.y ?: 0f)) / w)) Body.TURNED else it }
            .also { r -> if (r == Body.FULL || r == Body.TURNED) spot = floatArrayOf(pt(PoseLandmark.NOSE)!![1], maxOf(pt(PoseLandmark.LEFT_ANKLE)!![1], pt(PoseLandmark.RIGHT_ANKLE)!![1]), (pt(PoseLandmark.LEFT_SHOULDER)!![0] + pt(PoseLandmark.RIGHT_SHOULDER)!![0]) / 2) }
    }

    companion object {
        /** 아이가 크게 나오게 세로 4 : 가로 3 으로 자를 자리 [왼쪽, 위, 너비, 높이]. 머리 위 · 신발 아래 · 양옆(가방)은 넉넉히 남김 */
        fun cropBox(w: Int, h: Int, s: FloatArray): IntArray {
            val tall = (s[1] - s[0]) * h
            val top = s[0] * h - 0.16f * tall
            val bottom = s[1] * h + 0.08f * tall
            val hh = minOf((bottom - top) * 1.16f, h.toFloat(), w / 0.75f)
            val ww = hh * 0.75f
            val x = (s[2] * w - ww / 2).coerceIn(0f, w - ww)
            val y = ((top + bottom) / 2 - hh / 2).coerceIn(0f, h - hh)
            return intArrayOf(x.toInt(), y.toInt(), ww.toInt(), hh.toInt())
        }

        // 기준 숫자는 여기 한곳에
        private const val SURE = 0.6f      // 그 부위가 화면 안에 있다고 믿는 정도
        private const val TOP = 0.05f      // 코는 이보다 아래 (머리 끝이 안 잘리게)
        private const val BOTTOM = 0.95f   // 발목은 이보다 위 (신발이 안 잘리게)
        private const val MIN_TALL = 0.35f // 코에서 발목까지가 화면 높이의 이만큼은 돼야 함 (뒤에 멀리 지나가는 아이 거르기)

        private const val TURN = 0.28f     // 코가 두 귀 가운데에서 이만큼(귀 사이 길이 기준) 넘게 치우치면 옆을 본 것
        private const val FACE_W = 0.22f   // 두 귀 사이가 어깨 너비의 이만큼은 돼야 정면 (옆모습은 귀가 겹침)

        private const val BODY_W = 0.12f   // 어깨 너비가 코~발목 길이의 이만큼은 돼야 정면 (몸이 옆으로 돌면 어깨가 겹침)

        /** tall: 코에서 발목까지 길이 (가로 1 기준). 얼굴이 정면인지. 카메라를 보고 서면 왼쪽 어깨 · 귀가 사진의 오른쪽에 있음 (뒤돌아 있으면 반대). 분석용 사진은 좌우가 안 뒤집힘 */
        fun front(nose: FloatArray?, earL: FloatArray?, earR: FloatArray?, shoulderL: FloatArray?, shoulderR: FloatArray?, tall: Float): Boolean {
            if (nose == null || earL == null || earR == null || shoulderL == null || shoulderR == null) return false
            val face = earL[0] - earR[0]; val body = shoulderL[0] - shoulderR[0]
            if (face <= 0f || body <= 0f || face < body * FACE_W || body < tall * BODY_W) return false
            return kotlin.math.abs(nose[0] - (earL[0] + earR[0]) / 2) <= face * TURN
        }

        /** 각 점은 [가로 0~1, 세로 0~1, 확실한 정도] */
        fun judge(nose: FloatArray?, shoulderL: FloatArray?, shoulderR: FloatArray?, footL: FloatArray?, footR: FloatArray?, aspect: Float): Body {
            fun seen(a: FloatArray?) = a != null && a[2] >= SURE && a[0] in 0f..1f && a[1] in 0f..1f
            if (!seen(shoulderL) && !seen(shoulderR) && !seen(nose)) return Body.NONE
            if (!seen(nose) || !seen(shoulderL) || !seen(shoulderR) || !seen(footL) || !seen(footR)) return Body.PART
            val foot = maxOf(footL!![1], footR!![1])
            if (nose!![1] < TOP || foot > BOTTOM || foot - nose[1] < MIN_TALL) return Body.PART
            // 가로로 넓은 화면은 가운데(세로 4 : 가로 3)만 저장하니 그 안에 서 있어야 함
            val half = minOf(0.5f, 0.375f / aspect)
            val xs = listOf(shoulderL!![0], shoulderR!![0], footL[0], footR[0])
            return if (xs.all { it in (0.5f - half)..(0.5f + half) }) Body.FULL else Body.PART
        }
    }
}
