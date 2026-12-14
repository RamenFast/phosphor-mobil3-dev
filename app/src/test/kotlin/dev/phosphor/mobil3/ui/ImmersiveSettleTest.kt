package dev.phosphor.mobil3.ui

import dev.phosphor.mobil3.IMMERSIVE_SETTLE_MS
import java.io.File
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

// Ben, 2026-12-13: after an app switch the bottom bar's keys can sit under the navigation bar.
// The likeliest cause is bars left showing while the window is told they are hidden, where a
// second hide() is a no-op (docs/dev/bar-after-app-switch.md). Unproven until he has used it.
class ImmersiveSettleTest {
    @Test
    fun sourceOnlyFocusReturnSettlesTheBarsByAskingThenHiding() {
        val activity = source("MainActivity.kt")
        val focus = method(activity, "override fun onWindowFocusChanged(hasFocus: Boolean)")
        val gained = focus.substringAfter("if (hasFocus) {").substringBefore("} else {")
        assertTrue(gained.contains("applyImmersive()"))
        assertTrue(gained.contains("tick.removeCallbacks(settleImmersive)"))
        assertTrue(gained.contains("tick.postDelayed(settleImmersive, IMMERSIVE_SETTLE_MS)"))
        assertTrue(focus.substringAfter("} else {").contains("tick.removeCallbacks(settleImmersive)"))
        assertTrue(method(activity, "override fun onStop()").contains("tick.removeCallbacks(settleImmersive)"))

        val settle = activity.substringAfter("private val settleImmersive = Runnable {")
            .substringBefore("\n    }")
        assertTrue(settle.contains("if (ui.fullscreen && hasWindowFocus())"))
        val show = settle.indexOf("show(WindowInsetsCompat.Type.systemBars())")
        val hide = settle.indexOf("hide(WindowInsetsCompat.Type.systemBars())")
        assertTrue(show >= 0 && hide > show, "the bars are asked for first, then hidden")
        assertEquals(500L, IMMERSIVE_SETTLE_MS)
    }

    private fun method(source: String, signature: String): String {
        assertTrue(source.contains(signature), "missing owner: $signature")
        return source.substringAfter(signature).substringBefore("\n    }")
    }

    private fun source(relative: String): String {
        var dir = File("").absoluteFile
        repeat(4) {
            val candidate = File(dir, "src/main/kotlin/dev/phosphor/mobil3/$relative")
            if (candidate.isFile) return candidate.readText()
            val fromRepo = File(dir, "app/src/main/kotlin/dev/phosphor/mobil3/$relative")
            if (fromRepo.isFile) return fromRepo.readText()
            dir = dir.parentFile ?: return@repeat
        }
        fail("could not locate $relative")
    }
}
