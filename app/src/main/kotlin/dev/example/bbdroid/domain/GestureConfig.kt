package dev.example.bbdroid.domain

/** All gesture thresholds in one place (dp values, converted in the UI layer). */
object GestureConfig {
    /** Height of the in-launcher bottom edge zone that listens for swipe-up. */
    const val BOTTOM_EDGE_ZONE_DP = 28f
    /** Upward travel needed for swipe-up-to-Frames. */
    const val SWIPE_UP_THRESHOLD_DP = 72f
    /** Height of the top edge zone for pull-down quick settings (M4). */
    const val TOP_EDGE_ZONE_DP = 24f
    /** Panel slide duration (spec: 250 ms ease-out). */
    const val PANEL_ANIM_MS = 250
}
