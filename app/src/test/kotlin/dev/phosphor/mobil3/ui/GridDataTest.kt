package dev.phosphor.mobil3.ui

import org.json.JSONObject
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.test.*

class GridDataTest {
    @Test fun gridDataReadsAsOnAutoOffAndAutoFollowsTheBarNotTheBand() {
        assertFalse(GridData.AUTO_DEFAULT)
        assertFalse(ScopeUiState().gridDataAuto)
        assertEquals(0, GridData.mode(enabled = true, auto = false))
        assertEquals(1, GridData.mode(enabled = true, auto = true))
        assertEquals(2, GridData.mode(enabled = false, auto = false))
        assertEquals(2, GridData.mode(enabled = false, auto = true))
        for (bar in listOf(false, true)) {
            assertTrue(GridData.shown(enabled = true, auto = false, consoleShown = bar))
            assertEquals(bar, GridData.shown(enabled = true, auto = true, consoleShown = bar))
            assertFalse(GridData.shown(enabled = false, auto = false, consoleShown = bar))
            assertFalse(GridData.shown(enabled = false, auto = true, consoleShown = bar))
        }
    }

    private fun stats(left: Double, right: Double, leftDb: Any, rightDb: Any) = JSONObject()
        .put("grid_data", JSONObject().put("left", left).put("right", right)
            .put("left_dbfs", leftDb).put("right_dbfs", rightDb))

    @Test fun defaultsOffAndHudOffStillRequestsStatsWhenGridDataIsOn() {
        assertFalse(GridData.DEFAULT)
        val state = ScopeUiState()
        assertFalse(state.gridData)
        assertNull(state.gridReading)
        state.hudMode = 2
        assertFalse(GridData.needsStats(state.hudMode, state.gridData))
        state.gridData = true
        assertTrue(GridData.needsStats(state.hudMode, state.gridData))
        state.gridReading = GridData.read(stats(0.5, 0.0, -6.0206, JSONObject.NULL))
        assertEquals("L · 0.500 · -6.0 dBFS", GridData.line(state.gridReading, left = true))
        assertEquals("R · 0.000 · −∞ dBFS", GridData.line(state.gridReading, left = false))
        for (hud in 0..1) assertTrue(GridData.needsStats(hud, false))
    }

    @Test fun rawChannelsAreIndependentAbsoluteAndNotAffectedByDisplayGain() {
        val state = ScopeUiState()
        state.gridReading = GridData.read(stats(0.0, 0.25, JSONObject.NULL, -12.0412))
        for (gain in listOf(0.1f, 1f, 6f, 7f)) {
            state.gain = gain
            assertEquals("L · 0.000 · −∞ dBFS", GridData.line(state.gridReading, left = true))
            assertEquals("R · 0.250 · -12.0 dBFS", GridData.line(state.gridReading, left = false))
        }
        state.gridReading = GridData.read(stats(2.0, 1.0, 6.0206, 0.0))
        assertEquals("L · 2.000 · 6.0 dBFS", GridData.line(state.gridReading, left = true))
        assertEquals("R · 1.000 · 0.0 dBFS", GridData.line(state.gridReading, left = false))
    }

    @Test fun noDataExpiredOrInvalidWindowCannotBeFormattedAsMeasuredSilence() {
        for (raw in listOf(null, JSONObject(), JSONObject().put("grid_data", JSONObject.NULL),
            stats(-0.1, 0.0, -20.0, JSONObject.NULL),
            stats(0.1, 0.0, JSONObject.NULL, JSONObject.NULL),
            JSONObject().put("grid_data", JSONObject().put("left", "NaN").put("right", 0.0)),
        )) {
            val reading = GridData.read(raw)
            assertNull(reading)
            assertEquals("L · no data", GridData.line(reading, left = true))
            assertEquals("R · no data", GridData.line(reading, left = false))
        }
        val measured = GridData.read(stats(0.0, 0.0, JSONObject.NULL, JSONObject.NULL))
        assertNotNull(measured)
        assertEquals("L · 0.000 · −∞ dBFS", GridData.line(measured, left = true))
        val state = ScopeUiState()
        state.gridReading = measured
        state.gridReading = GridData.read(null)
        assertEquals("R · no data", GridData.line(state.gridReading, left = false))
    }

    @Test fun numericLabelsDoNotFollowLocaleDecimalSeparators() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val reading = GridData.read(stats(0.5, 0.25, -6.0206, -12.0412))
            assertEquals("L · 0.500 · -6.0 dBFS", GridData.line(reading, left = true))
        } finally { Locale.setDefault(before) }
    }

    @Test fun actualHeartbeatSettingsAndVisibleBandAdaptersUseTheSameOwners() {
        // Source-string boundaries only. Compose drawing, Android preferences and JNI require root execution.
        val base = File("src/main/kotlin/dev/phosphor/mobil3")
        val activity = File(base, "MainActivity.kt").readText()
        val tick = activity.substringAfter("private val uiTick = object : Runnable")
            .substringBefore("// Moving chrome accents")
        assertEquals(1, Regex("PhosphorNative.scopeStats\\(\\)").findAll(tick).count())
        assertTrue(tick.contains("GridData.needsStats(ui.hudMode, ui.gridData)"))
        assertTrue(tick.indexOf("ui.gridReading =") < tick.indexOf("if (ui.hudMode != 2)"))
        val restore = activity.substringAfter("private fun restoreTuning()")
        assertTrue(restore.contains("p.getBoolean(dev.phosphor.mobil3.ui.GridData.KEY, dev.phosphor.mobil3.ui.GridData.DEFAULT)"))
        val write = activity.substringAfter("override fun setGridData(on: Boolean)").substringBefore("override fun")
        assertTrue(write.contains("ui.gridData = on"))
        assertTrue(write.contains("putBoolean(dev.phosphor.mobil3.ui.GridData.KEY, on)"))
        assertTrue(activity.contains("putBoolean(dev.phosphor.mobil3.ui.GridData.KEY, ui.gridData)"))
        val imported = activity.substringAfter("val imported = SettingsArchive.decode(text)")
            .substringBefore("imported ${'$'}{imported.values.size}")
        assertTrue(imported.contains("imported.values.forEach"))
        assertTrue(imported.contains("restoreTuning()"))
        val sheets = File(base, "ui/Sheets.kt").readText()
        // On the glass a switch is its name, a word for its state, and a block: the name stands alone.
        assertTrue(sheets.contains(
            "GlassChoice(\"GRID DATA\", listOf(\"on\", \"auto\", \"off\"), GridData.mode(state.gridData, state.gridDataAuto), p)"))
        assertTrue(sheets.contains("actions.setGridDataMode(it)"))
        assertFalse(sheets.contains("GlassSwitch(\"GRID DATA\""))
        val modeWrite = activity.substringAfter("override fun setGridDataMode(mode: Int)").substringBefore("override fun")
        assertTrue(modeWrite.contains("ui.gridDataAuto = auto"))
        assertTrue(modeWrite.contains("putBoolean(dev.phosphor.mobil3.ui.GridData.AUTO_KEY, auto)"))
        assertTrue(modeWrite.contains("setGridData(mode != 2)"))
        assertTrue(activity.contains(
            "ui.gridDataAuto = p.getBoolean(dev.phosphor.mobil3.ui.GridData.AUTO_KEY, dev.phosphor.mobil3.ui.GridData.AUTO_DEFAULT)"))
        assertTrue(activity.contains("putBoolean(dev.phosphor.mobil3.ui.GridData.AUTO_KEY, ui.gridDataAuto)"))
        val screen = File(base, "ui/PhosphorScreen.kt").readText()
        assertTrue(screen.contains("override fun setGridData(on: Boolean) = actions.setGridData(on)"))
        // The band, the fps line and GRID DATA each answer their own setting, and any one brings the strip up.
        assertTrue(screen.contains("val bandShown = state.bandMode == 0 || (state.bandMode == 1 && consoleShown)"))
        assertTrue(screen.contains("val hudShown = state.hudMode == 0 || (state.hudMode == 1 && consoleShown)"))
        assertTrue(screen.contains("val gridShown = GridData.shown(state.gridData, state.gridDataAuto, consoleShown)"))
        assertTrue(screen.contains("if (bandShown || hudShown || gridShown) {"))
        assertTrue(screen.contains("StatusBand(state, p, reduced, bandVisible = bandShown, hudVisible = hudShown, gridVisible = gridShown)"))
        val band = File(base, "ui/Console.kt").readText().substringAfter("fun StatusBand(")
            .substringBefore("fun SeekRule(")
        assertFalse(band.contains("bandVisible && state.gridData"))
        val grid = band.substringAfter("if (gridVisible) {").substringBefore("if (hudVisible")
        assertTrue(grid.contains("GridData.line(state.gridReading, left = true)"))
        assertTrue(grid.contains("GridData.line(state.gridReading, left = false)"))
        assertFalse(grid.contains("hudVisible &&"))
    }
}
