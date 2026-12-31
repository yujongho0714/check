package com.jungdo.attend.data

import android.graphics.Bitmap
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 12/30 등원 사진 색보정 (종호 님 "최대한 자연스럽게"): 파란빛을 덜고 어두우면 조금 밝게. 얼굴이나 옷 모양은 안 건드림
 *  옷 색으로 분실물을 찾으니 색이 확 바뀌지 않게 바꾸는 폭을 좁게 묶어 둠
 */
object Tone {
    private const val WB = 0.9f        // 파란빛 · 노란빛을 덜어 내는 세기
    private const val GAIN_MIN = 0.88f
    private const val GAIN_MAX = 1.15f
    private const val TARGET = 128f    // 가운데(아이)의 밝기를 여기에 가깝게
    private const val GAMMA_MIN = 0.88f // 12/31 0.68 → 0.88: 화질이 안 좋은데 밝게 하면 거칠고 이상하다고 하심. 불을 끈 날도 아주 조금만
    private const val GAMMA_LIT = 0.95f // 불을 켠 날: 검은 옷을 입었다고 전체가 뜨지 않게 거의 그대로
    private const val DARK = 80f        // 사진 전체 밝기가 이 아래면 어두운 날, LIT 위면 밝은 날
    private const val LIT = 130f
    private const val CONTRAST = 0.06f

    fun fix(src: Bitmap): Bitmap = runCatching {
        val sw = 96; val sh = 128
        val s = Bitmap.createScaledBitmap(src, sw, sh, true)
        val px = IntArray(sw * sh); s.getPixels(px, 0, sw, 0, 0, sw, sh)
        val sum = DoubleArray(3); var n = 0; val mid = ArrayList<Float>()
        for (i in px.indices) {
            val r = px[i] shr 16 and 255; val g = px[i] shr 8 and 255; val b = px[i] and 255
            val y = 0.299f * r + 0.587f * g + 0.114f * b
            if (maxOf(r, g, b) < 240 && y > 25) { sum[0] += r; sum[1] += g; sum[2] += b; n++ }
            if (i / sw in 32..121 && i % sw in 24..71) mid.add(y)
        }
        if (n < 500) return src
        val avg = sum.sum() / 3
        val bright = ((avg / n - DARK) / (LIT - DARK)).toFloat().coerceIn(0f, 1f)
        val gain = FloatArray(3) { (1 + (avg / sum[it] - 1) * WB).toFloat().coerceIn(GAIN_MIN, GAIN_MAX) }
        mid.sort()
        val gamma = (ln(TARGET / 255f) / ln(mid[mid.size / 2].coerceIn(20f, 250f) / 255f)).coerceIn(GAMMA_MIN + (GAMMA_LIT - GAMMA_MIN) * bright, 1f)
        val lut = Array(3) { c -> IntArray(256) { v ->
            val t = (v / 255f * gain[c]).coerceIn(0f, 1f).pow(gamma)
            ((t + (t - 0.5f) * 4 * t * (1 - t) * CONTRAST) * 255).roundToInt().coerceIn(0, 255)
        } }
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        val row = IntArray(out.width)
        for (y in 0 until out.height) {
            out.getPixels(row, 0, out.width, 0, y, out.width, 1)
            for (x in row.indices) { val p = row[x]; row[x] = (0xFF shl 24) or (lut[0][p shr 16 and 255] shl 16) or (lut[1][p shr 8 and 255] shl 8) or lut[2][p and 255] }
            out.setPixels(row, 0, out.width, 0, y, out.width, 1)
        }
        out
    }.getOrDefault(src)
}
