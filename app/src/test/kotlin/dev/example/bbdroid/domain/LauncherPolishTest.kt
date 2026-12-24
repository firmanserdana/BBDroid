package dev.example.bbdroid.domain

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    }
}
