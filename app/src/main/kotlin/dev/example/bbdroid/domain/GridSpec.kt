package dev.example.bbdroid.domain

/**
 * Adaptive grid and Active Frame sizing across screen shapes:
 *  - Standard tall phones (e.g., Galaxy Note 10 portrait): 4x5 apps, 2x tall frames (0.62).
 *  - Compact / square displays (e.g., Unihertz Titan 2 Elite 4.03" 1:1): 4x3/4x4 apps, 2x 0.85 frames.
 *  - Wide landscape / tablet screens: 6x3 apps, 4x 0.90 frames.
 */
data class GridSpec(
    val appColumns: Int,
    val appRows: Int,
    val frameColumns: Int,
    val frameAspectRatio: Float,
) {
    companion object {
        fun forScreen(widthDp: Int, heightDp: Int): GridSpec = when {
            widthDp >= 700 && widthDp > heightDp -> GridSpec(
                appColumns = 6,
                appRows = 3,
                frameColumns = 4,
                frameAspectRatio = 0.90f,
            )
            heightDp < 540 || (widthDp > 0 && heightDp.toFloat() / widthDp < 1.30f) -> GridSpec(
                appColumns = 4,
                appRows = if (heightDp >= 480) 4 else 3,
                frameColumns = 2,
                frameAspectRatio = 0.85f,
            )
            else -> GridSpec(
                appColumns = 4,
                appRows = 5,
                frameColumns = 2,
                frameAspectRatio = 0.62f,
            )
        }
    }
}
