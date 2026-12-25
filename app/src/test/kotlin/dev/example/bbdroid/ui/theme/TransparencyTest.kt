package dev.example.bbdroid.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransparencyTest {
    @Test
    fun wallpaperOffForcesOpaque() {
        val t = BBTransparency(wallpaper = false, launcher = 0.9f, frames = 0.8f, hub = 0.7f)
        assertFalse(t.launcherTranslucent)
        assertFalse(t.framesTranslucent)
        assertFalse(t.hubTranslucent)
        assertEquals(1f, t.launcherBgAlpha, 0.0001f)
        assertEquals(1f, t.iconTileAlpha, 0.0001f)
        assertEquals(1f, t.bottomScrimBottomAlpha, 0.0001f)
        assertEquals(1f, t.frameBgAlpha, 0.0001f)
        assertEquals(0.85f, t.frameStripAlpha, 0.0001f)
        assertEquals(1f, t.frameContentAlpha, 0.0001f)
        assertEquals(1f, t.hubBgAlpha, 0.0001f)
        assertEquals(1f, t.hubHeaderAlpha, 0.0001f)
        assertEquals(1f, t.hubRailAlpha, 0.0001f)
    }

    @Test
    fun zeroAndFullBoundariesRespectReadableFloors() {
        val solid = BBTransparency(wallpaper = true, launcher = 0f, frames = 0f, hub = 0f)
        assertFalse(solid.launcherTranslucent)
        assertFalse(solid.framesTranslucent)
        assertFalse(solid.hubTranslucent)
        assertEquals(1f, solid.launcherBgAlpha, 0.0001f)
        assertEquals(1f, solid.frameBgAlpha, 0.0001f)
        assertEquals(1f, solid.hubBgAlpha, 0.0001f)
        assertEquals(0.85f, solid.frameStripAlpha, 0.0001f)

        val clear = BBTransparency(wallpaper = true, launcher = 1f, frames = 1f, hub = 1f)
        assertTrue(clear.launcherTranslucent)
        assertTrue(clear.framesTranslucent)
        assertTrue(clear.hubTranslucent)
        assertEquals(0f, clear.launcherBgAlpha, 0.0001f)
        assertEquals(0.30f, clear.iconTileAlpha, 0.0001f)
        assertEquals(0f, clear.bottomScrimBottomAlpha, 0.0001f)
        assertEquals(0f, clear.frameBgAlpha, 0.0001f)
        assertEquals(0.221f, clear.frameStripAlpha, 0.0001f)
        assertEquals(0.45f, clear.frameContentAlpha, 0.0001f)
        assertEquals(0f, clear.hubBgAlpha, 0.0001f)
        assertEquals(0.15f, clear.hubHeaderAlpha, 0.0001f)
        assertEquals(0.10f, clear.hubRailAlpha, 0.0001f)
    }

    @Test
    fun clampsOutOfRangeInputs() {
        val low = BBTransparency(wallpaper = true, launcher = -0.5f, frames = -1f, hub = -2f)
        assertEquals(1f, low.launcherBgAlpha, 0.0001f)
        assertEquals(1f, low.frameBgAlpha, 0.0001f)
        assertEquals(1f, low.hubBgAlpha, 0.0001f)

        val high = BBTransparency(wallpaper = true, launcher = 1.5f, frames = 2f, hub = 5f)
        assertEquals(0f, high.launcherBgAlpha, 0.0001f)
        assertEquals(0f, high.frameBgAlpha, 0.0001f)
        assertEquals(0f, high.hubBgAlpha, 0.0001f)
    }

    @Test
    fun presetsAndMatches() {
        val solid = BBTransparency.PRESETS.first { it.name == "Solid" }
        val glass = BBTransparency.PRESETS.first { it.name == "Glass" }
        val clear = BBTransparency.PRESETS.first { it.name == "Clear" }

        assertTrue(BBTransparency(true, solid.launcher, solid.frames, solid.hub).matches(solid))
        assertTrue(BBTransparency(true, glass.launcher, glass.frames, glass.hub).matches(glass))
        assertTrue(BBTransparency(true, clear.launcher, clear.frames, clear.hub).matches(clear))

        val custom = BBTransparency(true, 0.5f, 0.5f, 0.5f)
        assertFalse(custom.matches(solid))
        assertFalse(custom.matches(glass))
        assertFalse(custom.matches(clear))

        // Rounding tolerance within 0.02f matches preset.
        assertTrue(BBTransparency(true, glass.launcher + 0.01f, glass.frames, glass.hub).matches(glass))
    }
}
