package dev.example.bbdroid.ui.widgets

import android.content.Context
import android.content.res.Configuration
import android.util.SparseIntArray
import androidx.core.graphics.ColorUtils

/**
 * Makes hosted widgets match BBDroid instead of the stock Material You look:
 * 1. Widgets are inflated with a night-mode configuration, so DayNight widgets pick their dark layouts and colours.
 * 2. The system dynamic-colour palette (system_accent1/2/3, system_neutral1/2) is replaced, for these widgets only,
 *    by tonal ramps built from BBDroid's colours (cyan accent, blue-grey neutrals). Android 12+ API:
 *    AppWidgetHostView.setColorResources. Widgets with hard-coded colours keep them.
 */
object WidgetTheme {

    fun context(base: Context): Context {
        val config = Configuration(base.resources.configuration)
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        return base.createConfigurationContext(config)
    }

    /** Shade steps of each Material You palette and the lightness we give them (0 = white ... 1000 = black). */
    private val SHADES = intArrayOf(0, 10, 50, 100, 200, 300, 400, 500, 600, 700, 800, 900, 1000)
    private val LIGHTNESS = floatArrayOf(1f, 0.98f, 0.94f, 0.88f, 0.76f, 0.64f, 0.52f, 0.42f, 0.33f, 0.24f, 0.16f, 0.10f, 0f)

    val colors: SparseIntArray by lazy {
        SparseIntArray().apply {
            ramp("accent1", hue = 195f, saturation = 1.0f)    // BB cyan #00A8DF
            ramp("accent2", hue = 200f, saturation = 0.25f)   // muted blue-grey
            ramp("accent3", hue = 185f, saturation = 0.45f)   // teal variant
            ramp("neutral1", hue = 215f, saturation = 0.06f)  // near-neutral greys (#0C0D0F..)
            ramp("neutral2", hue = 210f, saturation = 0.10f)
        }
    }

    /** Fills android.R.color.system_<palette>_<shade> for all 13 shades (ids looked up by name, not assumed consecutive). */
    private fun SparseIntArray.ramp(palette: String, hue: Float, saturation: Float) {
        SHADES.forEachIndexed { i, shade ->
            val id = android.R.color::class.java.getField("system_${palette}_$shade").getInt(null)
            put(id, ColorUtils.HSLToColor(floatArrayOf(hue, saturation, LIGHTNESS[i])))
        }
    }
}
