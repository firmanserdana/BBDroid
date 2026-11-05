package dev.example.bbdroid.domain

/** All gesture thresholds in one place (dp values, converted in the UI layer). */
object GestureConfig {
    /** Height of the in-launcher bottom edge zone that listens for swipe-up. */
    const val BOTTOM_EDGE_ZONE_DP = 28f
    /** Upward travel needed for swipe-up-to-Frames. */
    const val SWIPE_UP_THRESHOLD_DP = 72f
    /** Width of the left edge zone that starts a Peek. */
    const val PEEK_EDGE_DP = 20f
    /** Fraction of the screen width past which a released Peek opens the Hub. */
    const val PEEK_OPEN_FRACTION = 0.4f
    /** Height of the left edge excluded from Android's back gesture (system cap is 200 dp). */
    const val PEEK_EXCLUSION_HEIGHT_DP = 200f
    /** Height of the in-launcher top zone (just below the status bar) that starts the quick settings pull. */
    const val TOP_EDGE_ZONE_DP = 40f
    /** Downward travel that fully opens quick settings. */
    const val QS_PULL_DISTANCE_DP = 320f
    /** Fraction past which a released pull opens quick settings. */
    const val QS_OPEN_FRACTION = 0.35f
    /** Panel slide duration (spec: 250 ms ease-out). */
    const val PANEL_ANIM_MS = 250
}
