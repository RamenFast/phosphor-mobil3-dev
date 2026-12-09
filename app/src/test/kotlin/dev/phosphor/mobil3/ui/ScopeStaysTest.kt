package dev.phosphor.mobil3.ui

import java.io.File
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The scope keeps the whole glass, whatever room is open over it.
 * Ben, 2026-12-08: "I don't want the scope to move, even when changing the colors or swapping
 * sources", "moving the scope just doesn't feel right for an instrument".
 */
class ScopeStaysTest {
    private val root: File =
        generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "rust/src/render.rs").isFile }
    private fun source(path: String) = File(root, path).readText()

    @Test fun noRoomMovesOrResizesTheScope() {
        val screen = phase8Source("ui/PhosphorScreen.kt")
        val room = phase8Source("ui/KeyRoomHost.kt")
        // Nothing in the chrome tells the renderer where to stand.
        for (kotlin in listOf(screen, room, phase8Source("MainActivity.kt"), phase8Source("PhosphorNative.kt"))) {
            assertFalse("ScopeRect" in kotlin)
            assertFalse("ScopeAside" in kotlin)
        }
        // And the renderer has no such order to take: it draws on the whole surface.
        val render = source("rust/src/render.rs")
        assertFalse("ScopeRect" in render)
        assertFalse("scope_rect" in render)
        assertFalse("ScopeRect" in source("rust/src/jni_glue.rs"))
        assertTrue("(0.0, 0.0, w, h)," in render)
        // The channel marks are laid over that same whole glass.
        assertTrue("ChannelMarksOverlay(state, p)" in screen)
    }
}
