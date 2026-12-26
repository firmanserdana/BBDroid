package dev.example.bbdroid.quickstep

import android.view.MotionEvent
import dev.example.bbdroid.domain.HomePages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomGestureDetectorTest {

    private val screenHeight = 2280
    private val density = 2.625f // 420 dpi baseline

    private fun event(
        detector: BottomGestureDetector,
        action: Int,
        x: Float,
        y: Float,
        blocked: Boolean = false,
        homeResumed: Boolean = false,
    ): GestureAction = detector.onMotionEvent(
        actionMasked = action,
        x = x,
        y = y,
        screenHeight = screenHeight,
        density = density,
        blocked = blocked,
        homeResumed = homeResumed,
    )

    @Test
    fun swipeUpFromBottomEdgeInAppGoesHome() {
        val d = BottomGestureDetector()
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_DOWN, 540f, screenHeight - 20f))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_MOVE, 540f, screenHeight - 80f))
        assertEquals(GestureAction.GO_HOME, event(d, MotionEvent.ACTION_MOVE, 540f, screenHeight - 220f))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_MOVE, 540f, screenHeight - 400f))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_UP, 540f, screenHeight - 400f))
    }

    @Test
    fun shortTapOrDragAtBottomEdgeDoesNotTrigger() {
        val d = BottomGestureDetector()
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_DOWN, 540f, screenHeight - 15f))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_MOVE, 540f, screenHeight - 70f))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_UP, 540f, screenHeight - 70f))
    }

    @Test
    fun swipeStartingAboveEdgeZoneIsIgnored() {
        val d = BottomGestureDetector()
        val aboveEdge = screenHeight - 55f * density
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_DOWN, 540f, aboveEdge))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_MOVE, 540f, aboveEdge - 300f))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_UP, 540f, aboveEdge - 300f))
    }

    @Test
    fun blockedSysUiFlagsSuppressGestures() {
        assertTrue(isBlockedBySysUi(1L))       // screen pinning
        assertTrue(isBlockedBySysUi(4L))       // notification panel expanded
        assertTrue(isBlockedBySysUi(8L))       // bouncer showing
        assertTrue(isBlockedBySysUi(64L))      // keyguard showing
        assertTrue(isBlockedBySysUi(256L))     // home disabled
        assertTrue(isBlockedBySysUi(2048L))    // quick settings expanded
        assertTrue(isBlockedBySysUi(32768L))   // dialog showing
        assertTrue(isBlockedBySysUi(2097152L)) // dozing
        assertFalse(isBlockedBySysUi(0L))
        assertFalse(isBlockedBySysUi(268435456L)) // WAKEFULNESS_AWAKE

        val d = BottomGestureDetector()
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_DOWN, 540f, screenHeight - 20f, blocked = true))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_MOVE, 540f, screenHeight - 250f, blocked = true))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_UP, 540f, screenHeight - 250f, blocked = true))
    }

    @Test
    fun horizontalSwipeOnBottomEdgeQuickSwitchesApps() {
        val d = BottomGestureDetector()
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_DOWN, 300f, screenHeight - 20f))
        assertEquals(GestureAction.SWITCH_PREV, event(d, MotionEvent.ACTION_MOVE, 520f, screenHeight - 25f))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_UP, 520f, screenHeight - 25f))

        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_DOWN, 700f, screenHeight - 20f))
        assertEquals(GestureAction.SWITCH_NEXT, event(d, MotionEvent.ACTION_MOVE, 480f, screenHeight - 25f))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_UP, 480f, screenHeight - 25f))
    }

    @Test
    fun homeResumedRespectsBottomBarAndPeekDiagonal() {
        val d = BottomGestureDetector()
        // Starting on BottomBar (40dp from bottom) must be ignored when home is resumed.
        val bottomBarY = screenHeight - 40f * density
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_DOWN, 540f, bottomBarY, homeResumed = true))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_MOVE, 540f, bottomBarY - 250f, homeResumed = true))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_UP, 540f, bottomBarY - 250f, homeResumed = true))

        // Straight swipe up from gesture pill (10dp from bottom) returns home (e.g., closes Search / returns to Frames).
        val pillY = screenHeight - 10f * density
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_DOWN, 540f, pillY, homeResumed = true))
        assertEquals(GestureAction.GO_HOME, event(d, MotionEvent.ACTION_MOVE, 540f, pillY - 200f, homeResumed = true))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_UP, 540f, pillY - 200f, homeResumed = true))

        // Diagonal up-right gesture (BB10 Peek) must not be hijacked on home.
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_DOWN, 540f, pillY, homeResumed = true))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_MOVE, 740f, pillY - 200f, homeResumed = true))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_UP, 740f, pillY - 200f, homeResumed = true))
    }

    @Test
    fun dragUpProgressRampsAndResets() {
        val d = BottomGestureDetector()
        assertEquals(0f, d.dragUpProgress, 0.001f)
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_DOWN, 540f, screenHeight - 20f))
        assertEquals(0f, d.dragUpProgress, 0.001f)
        // Halfway up (18dp < 36dp threshold).
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_MOVE, 540f, screenHeight - 20f - 18f * density))
        assertTrue(d.dragUpProgress in 0.45f..0.55f)
        // Past threshold triggers GO_HOME and progress >= 1.
        assertEquals(GestureAction.GO_HOME, event(d, MotionEvent.ACTION_MOVE, 540f, screenHeight - 20f - 42f * density))
        assertTrue(d.dragUpProgress >= 1f)
        // UP resets progress.
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_UP, 540f, screenHeight - 20f - 42f * density))
        assertEquals(0f, d.dragUpProgress, 0.001f)
        // CANCEL also resets progress.
        event(d, MotionEvent.ACTION_DOWN, 540f, screenHeight - 20f)
        event(d, MotionEvent.ACTION_MOVE, 540f, screenHeight - 20f - 18f * density)
        assertTrue(d.dragUpProgress > 0f)
        event(d, MotionEvent.ACTION_CANCEL, 540f, screenHeight - 20f - 18f * density)
        assertEquals(0f, d.dragUpProgress, 0.001f)
    }

    @Test
    fun swipeUpTargetRespectsOptionalAppsToggle() {
        // Default BB10 behavior (toggle off): always lands on Frames when frames exist, else Apps.
        assertEquals(HomePages.FRAMES, HomePages.swipeUpTarget(HomePages.FRAMES, hasFrames = true, swipeUpToApps = false))
        assertEquals(HomePages.FRAMES, HomePages.swipeUpTarget(HomePages.HUB, hasFrames = true, swipeUpToApps = false))
        assertEquals(HomePages.FRAMES, HomePages.swipeUpTarget(HomePages.FIRST_APPS, hasFrames = true, swipeUpToApps = false))
        assertEquals(HomePages.FIRST_APPS, HomePages.swipeUpTarget(HomePages.HUB, hasFrames = false, swipeUpToApps = false))

        // Toggle on: swiping up while already on Active Frames jumps to the App Grid.
        assertEquals(HomePages.FIRST_APPS, HomePages.swipeUpTarget(HomePages.FRAMES, hasFrames = true, swipeUpToApps = true))
        assertEquals(HomePages.FRAMES, HomePages.swipeUpTarget(HomePages.HUB, hasFrames = true, swipeUpToApps = true))
        assertEquals(HomePages.FRAMES, HomePages.swipeUpTarget(HomePages.FIRST_APPS, hasFrames = true, swipeUpToApps = true))
        assertEquals(HomePages.FIRST_APPS, HomePages.swipeUpTarget(HomePages.FIRST_APPS, hasFrames = false, swipeUpToApps = true))
    }

    @Test
    fun bottomUpThenRightTriggersSystemWidePeek() {
        val d = BottomGestureDetector()
        val startX = 300f
        val startY = screenHeight - 20f
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_DOWN, startX, startY))
        // Move up 30dp (past 28dp peek arming threshold, below 36dp GO_HOME).
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_MOVE, startX, startY - 30f * density))
        // Sweep right 20dp -> peekProgress ramps.
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_MOVE, startX + 20f * density, startY - 30f * density))
        assertTrue(d.peekProgress in 0.4f..0.7f)
        // Sweep right past 36dp -> triggers PEEK_HUB.
        assertEquals(GestureAction.PEEK_HUB, event(d, MotionEvent.ACTION_MOVE, startX + 42f * density, startY - 30f * density))
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_UP, startX + 42f * density, startY - 30f * density))
        assertEquals(0f, d.peekProgress, 0.001f)
    }

    @Test
    fun swipeBarStaysAwayAfterGoingHome() {
        val d = BottomGestureDetector()
        event(d, MotionEvent.ACTION_DOWN, 540f, screenHeight - 20f)
        assertTrue(d.tracking)
        assertEquals(GestureAction.GO_HOME, event(d, MotionEvent.ACTION_MOVE, 540f, screenHeight - 220f))
        // The finger keeps moving while Home opens.
        assertEquals(GestureAction.NONE, event(d, MotionEvent.ACTION_MOVE, 540f, screenHeight - 400f))
        assertEquals(0f, d.dragUpProgress, 0.001f)
        event(d, MotionEvent.ACTION_UP, 540f, screenHeight - 400f)
        assertFalse(d.tracking)
    }
}
