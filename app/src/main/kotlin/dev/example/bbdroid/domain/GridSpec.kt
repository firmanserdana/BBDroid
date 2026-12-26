package dev.example.bbdroid.domain

/** Optional user override for App Grid density (Settings > Look > Grid size). */
enum class GridDensity(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    D4X5("4x5", "4×5"),
    D4X6("4x6", "4×6"),
    D5X5("5x5", "5×5"),
    ;

    companion object {
        fun fromId(id: String?): GridDensity = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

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
        fun forScreen(
            widthDp: Int,
            heightDp: Int,
            density: GridDensity = GridDensity.AUTO,
        ): GridSpec {
            val base = when {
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
            return when (density) {
                GridDensity.AUTO -> base
                GridDensity.D4X5 -> base.copy(appColumns = 4, appRows = 5)
                GridDensity.D4X6 -> base.copy(appColumns = 4, appRows = 6)
                GridDensity.D5X5 -> base.copy(appColumns = 5, appRows = 5)
            }
        }
    }
}
