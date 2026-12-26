package dev.example.bbdroid.domain

/** Optional user override for App Grid density (Settings > Look > Grid size). */
enum class GridDensity(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    D4X5("4x5", "4×5"),
    D4X6("4x6", "4×6"),
    D5X5("5x5", "5×5"),
    D5X6("5x6", "5×6"),
    D5X7("5x7", "5×7"),
    D6X6("6x6", "6×6"),
    D6X7("6x7", "6×7"),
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
                GridDensity.D5X6 -> base.copy(appColumns = 5, appRows = 6)
                GridDensity.D5X7 -> base.copy(appColumns = 5, appRows = 7)
                GridDensity.D6X6 -> base.copy(appColumns = 6, appRows = 6)
                GridDensity.D6X7 -> base.copy(appColumns = 6, appRows = 7)
            }
        }
    }
}

/** Adaptive App Grid tile, icon, and folder dimensions so denser grids fit cleanly without clipping. */
data class TileSizing(
    val outerDp: Int,
    val boxDp: Int,
    val iconDp: Int,
    val folderIconDp: Int,
    val folderPadDp: Int,
    val folderGapDp: Int,
    val verticalPadDp: Int,
    val labelGapDp: Int,
    val labelSp: Float,
    val gridHorizontalPadDp: Int,
    val gridVerticalPadDp: Int,
) {
    companion object {
        val STANDARD = TileSizing(
            outerDp = 62, boxDp = 58, iconDp = 42,
            folderIconDp = 20, folderPadDp = 7, folderGapDp = 4,
            verticalPadDp = 6, labelGapDp = 4, labelSp = 11f,
            gridHorizontalPadDp = 8, gridVerticalPadDp = 14,
        )
        val MEDIUM = TileSizing(
            outerDp = 56, boxDp = 52, iconDp = 38,
            folderIconDp = 18, folderPadDp = 6, folderGapDp = 3,
            verticalPadDp = 4, labelGapDp = 3, labelSp = 10.5f,
            gridHorizontalPadDp = 6, gridVerticalPadDp = 10,
        )
        val COMPACT = TileSizing(
            outerDp = 50, boxDp = 46, iconDp = 34,
            folderIconDp = 16, folderPadDp = 5, folderGapDp = 3,
            verticalPadDp = 2, labelGapDp = 2, labelSp = 10f,
            gridHorizontalPadDp = 4, gridVerticalPadDp = 6,
        )

        fun forGrid(columns: Int, rows: Int): TileSizing = when {
            columns >= 6 || rows >= 7 -> COMPACT
            columns >= 5 || rows >= 6 -> MEDIUM
            else -> STANDARD
        }
    }
}
