package dev.example.bbdroid.ui

import dev.example.bbdroid.ui.components.BBIcons
import dev.example.bbdroid.ui.components.BBIcon
import android.appwidget.AppWidgetProviderInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import dev.example.bbdroid.data.WidgetRepository
import dev.example.bbdroid.ui.theme.BB
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Our own widget list (BB10 look) instead of the system picker. */
@Composable
fun WidgetPicker(widgets: WidgetRepository, onPick: (AppWidgetProviderInfo) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val providers by produceState<List<Pair<AppWidgetProviderInfo, String>>?>(null) {
        value = withContext(Dispatchers.IO) {
            widgets.providers().map { it to it.loadLabel(context.packageManager) }
        }
    }
    Column(Modifier.fillMaxSize().background(BB.AppBackground).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().background(BB.Header).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Add a widget frame", color = BB.Text, fontSize = 20.sp, fontWeight = FontWeight.Light, modifier = Modifier.weight(1f))
            Box(
                Modifier.size(52.dp).clickable(onClick = onClose).semantics { contentDescription = "Close" },
                contentAlignment = Alignment.Center,
            ) { BBIcon(BBIcons.close, null, tint = BB.Muted, size = 18.dp) }
        }
        HorizontalDivider(color = BB.Accent, thickness = 2.dp)
        val list = providers
        if (list != null && list.isEmpty()) {
            Text("No widgets installed.", color = BB.Muted, modifier = Modifier.padding(16.dp))
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(list.orEmpty(), key = { it.first.provider.flattenToString() + it.first.profile.hashCode() }) { (info, label) ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(info) }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProviderIcon(info)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(label, color = BB.Text, fontSize = 15.sp)
                        Text(
                            "${info.targetCellWidth.coerceAtLeast(1)} × ${info.targetCellHeight.coerceAtLeast(1)}",
                            color = BB.Muted, fontSize = 12.sp,
                        )
                    }
                }
                HorizontalDivider(color = BB.Divider)
            }
        }
    }
}

@Composable
private fun ProviderIcon(info: AppWidgetProviderInfo) {
    val context = LocalContext.current
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { 36.dp.roundToPx() }
    val densityDpi = androidx.compose.ui.platform.LocalConfiguration.current.densityDpi
    val bitmap by produceState<ImageBitmap?>(null, info.provider, px, densityDpi) {
        value = withContext(Dispatchers.IO) {
            runCatching { info.loadIcon(context, densityDpi)?.toBitmap(px, px)?.asImageBitmap() }
                .getOrNull()
        }
    }
    Box(Modifier.size(36.dp)) { bitmap?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) } }
}
