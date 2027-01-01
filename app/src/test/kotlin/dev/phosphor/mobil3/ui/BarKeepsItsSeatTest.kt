package dev.phosphor.mobil3.ui

import android.app.Application
import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsAnimation
import android.view.animation.LinearInterpolator
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets as ComposeInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * The app-switch bug in small, caught on Ben's S25 on 2027-01-01: the last reader of the insets
 * leaves while Android slides its bars, and the next one finds a stale height.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class BarKeepsItsSeatTest {
    @get:Rule(order = 0)
    val host = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager).addOrUpdateActivity(
                ActivityInfo().apply {
                    name = ComponentActivity::class.java.name
                    packageName = app.packageName
                },
            )
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private fun bars(bottom: Int): WindowInsets = WindowInsets.Builder()
        .setInsets(WindowInsets.Type.navigationBars(), android.graphics.Insets.of(0, 0, 0, bottom))
        .setVisible(WindowInsets.Type.navigationBars(), bottom > 0)
        .build()

    private fun heightAfterACutSlide(kept: Boolean): Int {
        lateinit var view: View
        var barUp by mutableStateOf(true)
        var seen by mutableIntStateOf(-1)
        compose.setContent {
            view = LocalView.current
            if (kept) KeepHearingInsets()
            if (barUp) seen = ComposeInsets.safeDrawing.getBottom(LocalDensity.current)
        }
        val slide = WindowInsetsAnimation(WindowInsets.Type.navigationBars(), LinearInterpolator(), 300)
        val bounds = WindowInsetsAnimation.Bounds(android.graphics.Insets.NONE, android.graphics.Insets.of(0, 0, 0, 135))
        compose.runOnIdle {
            view.dispatchWindowInsetsAnimationPrepare(slide)
            view.dispatchApplyWindowInsets(bars(0))
            view.dispatchWindowInsetsAnimationStart(slide, bounds)
            view.dispatchWindowInsetsAnimationProgress(bars(111), listOf(slide))
        }
        compose.runOnIdle { barUp = false } // the bar hides, or the small window comes up
        compose.waitForIdle()
        compose.runOnIdle {
            view.dispatchWindowInsetsAnimationProgress(bars(0), listOf(slide))
            view.dispatchWindowInsetsAnimationEnd(slide)
        }
        compose.runOnIdle { barUp = true }
        compose.waitForIdle()
        compose.runOnIdle { view.dispatchApplyWindowInsets(bars(0)) }
        compose.waitForIdle()
        return compose.runOnIdle { seen }
    }

    @Test
    fun theScreenKeepsHearingSoTheBarFindsTheFloor() = assertEquals(0, heightAfterACutSlide(kept = true))

    /** If this starts to fail, Compose mended it and [KeepHearingInsets] can go. */
    @Test
    fun withoutItComposeStandsOnAStaleHeight() = assertEquals(111, heightAfterACutSlide(kept = false))
}
