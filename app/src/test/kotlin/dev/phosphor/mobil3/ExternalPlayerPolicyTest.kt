package dev.phosphor.mobil3

import org.junit.Test
import kotlin.test.*

class ExternalPlayerPolicyTest {
    private val own = "dev.phosphor.mobil3"

    @Test fun theKeyIsOfferedOnlyWhileCaptureMirrorsAnotherApp() {
        assertTrue(ExternalPlayerPolicy.offered("capture", "com.example.player", own))
        // The deck and the mic have no other app behind them.
        assertFalse(ExternalPlayerPolicy.offered("local", "com.example.player", own))
        assertFalse(ExternalPlayerPolicy.offered(null, "com.example.player", own))
        // Capture without notification access mirrors no session, so there is no app to open.
        assertFalse(ExternalPlayerPolicy.offered("capture", null, own))
        assertFalse(ExternalPlayerPolicy.offered("capture", " ", own))
        // Phosphor never offers a door into itself.
        assertFalse(ExternalPlayerPolicy.offered("capture", own, own))
    }

    @Test fun theNowPlayingScreenWinsAndTheLauncherIsNotTouched() {
        val tried = mutableListOf<String>()
        val door = ExternalPlayerPolicy.open(
            { tried += "now-playing"; true },
            { tried += "launcher"; true },
        )
        assertEquals(0, door)
        assertEquals(listOf("now-playing"), tried)
    }

    @Test fun aClosedOrThrowingDoorFallsThroughToTheNext() {
        assertEquals(1, ExternalPlayerPolicy.open({ false }, { true }))
        assertEquals(1, ExternalPlayerPolicy.open({ throw IllegalStateException("cancelled") }, { true }))
    }

    @Test fun noDoorOpeningIsReportedAndNeverThrows() {
        assertEquals(-1, ExternalPlayerPolicy.open())
        assertEquals(-1, ExternalPlayerPolicy.open({ false }, { throw SecurityException("no") }))
    }
}
