package dev.example.bbdroid.data

import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** What a backup restored, for the message shown to the user. */
data class RestoreResult(val frames: Int, val widgets: Int, val widgetsSkipped: Int)

/**
 * Home layout backup as a small JSON file the user saves wherever they like (Storage Access Framework).
 * Contains: app frame keys, widget providers in order, look options. No Hub content, nothing personal beyond app names.
 */
class LayoutBackup(private val context: Context, private val widgets: WidgetRepository) {

    suspend fun export(uri: Uri, frames: List<String>, look: Map<String, Any>) = withContext(Dispatchers.IO) {
        val json = JSONObject()
            .put("format", "bbdroid-layout")
            .put("version", VERSION)
            .put("frames", JSONArray(frames))
            .put("widgets", JSONArray(widgets.ids.value.mapNotNull { widgets.info(it)?.provider?.flattenToString() }))
            .put("look", JSONObject(look))
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toString(2).toByteArray()) }
    }

    /** Parsed backup; widgets are re-created by [restoreWidgets]. Throws on a file that isn't a BBDroid backup. */
    data class Parsed(val frames: List<String>, val widgetProviders: List<ComponentName>, val look: JSONObject)

    suspend fun read(uri: Uri): Parsed = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
        val json = JSONObject(text)
        require(json.optString("format") == "bbdroid-layout") { "Not a BBDroid layout backup" }
        Parsed(
            frames = json.optJSONArray("frames").strings(),
            widgetProviders = json.optJSONArray("widgets").strings().mapNotNull(ComponentName::unflattenFromString),
            look = json.optJSONObject("look") ?: JSONObject(),
        )
    }

    /**
     * Re-adds widgets whose provider is installed and which BBDroid may bind without asking
     * (the user allowed it before, or the provider needs no permission). Widgets needing a
     * configuration screen or a bind prompt are skipped and counted; the user can add them again.
     */
    fun restoreWidgets(providers: List<ComponentName>): Pair<Int, Int> {
        val available = widgets.providers().associateBy { it.provider }
        // Widgets already on Home count towards the backup, so restoring twice doesn't duplicate them.
        val present = widgets.ids.value.mapNotNull { widgets.info(it)?.provider }.toMutableList()
        var added = 0
        var skipped = 0
        for (component in providers) {
            if (present.remove(component)) continue
            val info = available[component]
            if (info == null) { skipped++; continue }
            val id = widgets.allocate()
            val needsConfig = info.configure != null &&
                info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL == 0
            if (!needsConfig && widgets.bindIfAllowed(id, info)) {
                widgets.add(id); added++
            } else {
                widgets.discard(id); skipped++
            }
        }
        Log.i("BBDroid", "Restore: $added widgets added, $skipped skipped")
        return added to skipped
    }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }

    private companion object { const val VERSION = 1 }
}
