package com.jungdo.attend
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.rule.GrantPermissionRule
import com.jungdo.attend.kiosk.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
class BodyShotTest {
    @get:Rule val perm: GrantPermissionRule = GrantPermissionRule.grant(android.Manifest.permission.CAMERA)
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Test fun shootsAndEnds() {
        var calls = 0; var pic: Bitmap? = null; val t = System.currentTimeMillis(); var took = 0L
        rule.mainClock.autoAdvance = true
        rule.setContent { BodyShotScreen("시험", 6, false) { b -> calls++; pic = b; took = System.currentTimeMillis() - t } }
        rule.waitUntil(40_000) { calls > 0 }
        println("BODYSHOT calls=$calls pic=${pic?.width}x${pic?.height} ms=$took")
        android.util.Log.i("BODYSHOT", "calls=$calls pic=${pic?.width}x${pic?.height} ms=$took")
        assertEquals(1, calls); assertNotNull(pic)
    }
    private fun p(x: Float, y: Float, s: Float = .9f) = floatArrayOf(x, y, s)
    @Test fun judgeRules() {
        fun j(ny: Float = .15f, fy: Float = .88f, x: Float = .5f, fs: Float = .9f, a: Float = 1.6f) = BodyCheck.judge(p(x, ny), p(x + .05f, .3f), p(x - .05f, .3f), p(x + .03f, fy, fs), p(x - .03f, fy, fs), a)
        assertEquals(Body.FULL, j()); assertEquals(Body.FULL, j(a = .625f))
        assertEquals(Body.PART, j(fy = .99f)); assertEquals(Body.PART, j(fs = .2f)); assertEquals(Body.PART, j(ny = .02f))
        assertEquals(Body.PART, j(x = .15f)); assertEquals(Body.PART, j(ny = .5f, fy = .7f)); assertEquals(Body.NONE, BodyCheck.judge(null, null, null, null, null, 1.6f))
    }
}
