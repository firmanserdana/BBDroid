package dev.example.bbdroid.domain

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherPolishTest {

    private fun app(label: String, pkg: String = "com.example.${label.lowercase()}") =
        AppEntry(label = label, packageName = pkg, activityName = "$pkg.Main", userSerial = 0L)

    @Test fun gridSpecAdaptsToTallCompactSquareAndLandscape() {
        // Galaxy Note 10 portrait (356 dpi override: ~485x1025 dp)
        assertEquals(GridSpec(4, 5, 2, 0.62f), GridSpec.forScreen(widthDp = 485, heightDp = 1025))
        // Titan 2 Elite style compact/square (e.g., 420x420 dp)
        assertEquals(GridSpec(4, 3, 2, 0.85f), GridSpec.forScreen(widthDp = 420, heightDp = 420))
        // Taller near-square (e.g., 480x500 dp)
        assertEquals(GridSpec(4, 4, 2, 0.85f), GridSpec.forScreen(widthDp = 480, heightDp = 500))
        // Wide landscape (e.g., 914x411 dp)
        assertEquals(GridSpec(6, 3, 4, 0.90f), GridSpec.forScreen(widthDp = 914, heightDp = 411))
    }

    @Test fun appGridOrderPinsFirstHidesAndIgnoresMissing() {
        val alpha = app("Alpha")
        val beta = app("Beta")
        val gamma = app("Gamma")
        val delta = app("Delta")
        val apps = listOf(alpha, beta, gamma, delta)

        val ordered = AppGridOrder.apply(
            apps = apps,
            pinnedKeys = listOf(delta.key, "missing/app#0", beta.key, delta.key),
            hiddenKeys = setOf(gamma.key),
        )
        assertEquals(listOf(delta, beta, alpha), ordered)
    }

    @Test fun hardwareKeyRouterMapsTypeToSearchHubEscapeAndPages() {
        assertEquals(
            HardwareKeyAction.TypeChar('s'),
            HardwareKeyRouter.route(KeyEvent.KEYCODE_S, 's'.code, isCtrlPressed = false, isAltPressed = false, isMetaPressed = false),
        )
        assertEquals(
            HardwareKeyAction.TypeChar('7'),
            HardwareKeyRouter.route(KeyEvent.KEYCODE_7, '7'.code, isCtrlPressed = false, isAltPressed = false, isMetaPressed = false),
        )
        assertEquals(
            HardwareKeyAction.OpenHub,
            HardwareKeyRouter.route(KeyEvent.KEYCODE_H, 0, isCtrlPressed = true, isAltPressed = false, isMetaPressed = false),
        )
        assertNull(
            HardwareKeyRouter.route(KeyEvent.KEYCODE_C, 'c'.code, isCtrlPressed = true, isAltPressed = false, isMetaPressed = false),
        )
        assertEquals(
            HardwareKeyAction.Escape,
            HardwareKeyRouter.route(KeyEvent.KEYCODE_ESCAPE, 0, isCtrlPressed = false, isAltPressed = false, isMetaPressed = false),
        )
        assertEquals(
            HardwareKeyAction.PrevPage,
            HardwareKeyRouter.route(KeyEvent.KEYCODE_DPAD_LEFT, 0, isCtrlPressed = false, isAltPressed = false, isMetaPressed = false),
        )
        assertEquals(
            HardwareKeyAction.NextPage,
            HardwareKeyRouter.route(KeyEvent.KEYCODE_DPAD_RIGHT, 0, isCtrlPressed = false, isAltPressed = false, isMetaPressed = false),
        )
        assertNull(
            HardwareKeyRouter.route(KeyEvent.KEYCODE_VOLUME_UP, 0, isCtrlPressed = false, isAltPressed = false, isMetaPressed = false),
        )
        assertEquals(
            HardwareKeyAction.SpeedDial('M'),
            HardwareKeyRouter.route(KeyEvent.KEYCODE_M, 'm'.code, isCtrlPressed = false, isAltPressed = true, isMetaPressed = false),
        )
        assertEquals(
            HardwareKeyAction.SpeedDial('C'),
            HardwareKeyRouter.route(KeyEvent.KEYCODE_C, 'c'.code, isCtrlPressed = false, isAltPressed = false, isMetaPressed = false, isLongPress = true),
        )
    }

    @Test fun gridDensityOverridesColumnsAndRows() {
        assertEquals(GridSpec(4, 6, 2, 0.62f), GridSpec.forScreen(485, 1025, GridDensity.D4X6))
        assertEquals(GridSpec(5, 5, 2, 0.62f), GridSpec.forScreen(485, 1025, GridDensity.D5X5))
        assertEquals(GridSpec(4, 5, 2, 0.62f), GridSpec.forScreen(485, 1025, GridDensity.D4X5))
        assertEquals(GridSpec(5, 6, 2, 0.62f), GridSpec.forScreen(485, 1025, GridDensity.D5X6))
        assertEquals(GridSpec(5, 7, 2, 0.62f), GridSpec.forScreen(485, 1025, GridDensity.D5X7))
        assertEquals(GridSpec(6, 6, 2, 0.62f), GridSpec.forScreen(485, 1025, GridDensity.D6X6))
        assertEquals(GridSpec(6, 7, 2, 0.62f), GridSpec.forScreen(485, 1025, GridDensity.D6X7))
        GridDensity.entries.forEach { d ->
            assertEquals(d, GridDensity.fromId(d.id))
        }
    }

    @Test fun tileSizingScalesDownForDenserGridsAndFitsFolders() {
        assertEquals(TileSizing.STANDARD, TileSizing.forGrid(4, 5))
        assertEquals(TileSizing.MEDIUM, TileSizing.forGrid(4, 6))
        assertEquals(TileSizing.MEDIUM, TileSizing.forGrid(5, 6))
        assertEquals(TileSizing.COMPACT, TileSizing.forGrid(5, 7))
        assertEquals(TileSizing.COMPACT, TileSizing.forGrid(6, 7))
        GridDensity.entries.forEach { d ->
            val spec = GridSpec.forScreen(485, 1025, d)
            val s = TileSizing.forGrid(spec.appColumns, spec.appRows)
            val folderContentWidth = 2 * s.folderIconDp + s.folderGapDp + 2 * s.folderPadDp
            assertTrue("Folder overflows for $d: $folderContentWidth > ${s.boxDp}", folderContentWidth <= s.boxDp)
            assertTrue("Icon sizing invalid for $d", s.iconDp < s.boxDp && s.boxDp <= s.outerDp)
        }
    }

    @Test fun buildSlotsGroupsFoldersPinsAndSortsMostUsed() {
        val alpha = app("Alpha")
        val beta = app("Beta")
        val gamma = app("Gamma")
        val delta = app("Delta")
        val hidden = app("Hidden")
        val social = AppFolder("f1", "Social", listOf(beta.key, gamma.key, "missing/x#0"))
        val empty = AppFolder("f2", "Empty", listOf(hidden.key))

        val slots = AppGridOrder.buildSlots(
            apps = listOf(alpha, beta, gamma, delta, hidden),
            pinnedKeys = listOf(delta.key),
            hiddenKeys = setOf(hidden.key),
            folders = listOf(social, empty),
            sortMode = AppSortMode.MOST_USED,
            launchCounts = mapOf(alpha.key to 10),
        )
        assertEquals(3, slots.size)
        assertEquals(GridSlot.AppSlot(delta), slots[0])
        val folderSlot = slots[1] as GridSlot.FolderSlot
        assertEquals("Social", folderSlot.folder.name)
        assertEquals(listOf(beta, gamma), folderSlot.apps)
        assertEquals(GridSlot.AppSlot(alpha), slots[2])
    }

    @Test fun gridSortIgnoresAccentsAndCase() {
        val apps = listOf(app("Zoom", "z"), app("Écran", "e1"), app("ebay", "e0"), app("Files", "f"))
        fun labels(mode: AppSortMode, counts: Map<String, Int> = emptyMap()) =
            AppGridOrder.buildSlots(apps, emptyList(), emptySet(), emptyList(), mode, counts)
                .map { (it as GridSlot.AppSlot).app.label }
        assertEquals(listOf("ebay", "Écran", "Files", "Zoom"), labels(AppSortMode.AZ))
        assertEquals(listOf("Files", "ebay", "Écran", "Zoom"), labels(AppSortMode.MOST_USED, mapOf(apps[3].key to 3)))
    }
}
