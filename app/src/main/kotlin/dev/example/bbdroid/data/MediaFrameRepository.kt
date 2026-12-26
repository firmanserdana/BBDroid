package dev.example.bbdroid.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.graphics.scale
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.example.bbdroid.data.hub.HubListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class MediaFrameState(
    val packageName: String,
    val appLabel: String,
    val title: String,
    val artist: String,
    val artwork: ImageBitmap?,
    val isPlaying: Boolean,
)

/**
 * Live Now Playing Active Frame powered by [MediaSessionManager] using the existing
 * Notification Access listener ([HubListenerService]). Gracefully returns null when
 * Notification Access is off or no media session is active.
 */
class MediaFrameRepository(context: Context) {
    private val ctx = context.applicationContext
    private val component = ComponentName(ctx, HubListenerService::class.java)
    private val manager = ctx.getSystemService(MediaSessionManager::class.java)
    private val _state = MutableStateFlow<MediaFrameState?>(null)
    val state: StateFlow<MediaFrameState?> = _state.asStateFlow()

    private var activeController: MediaController? = null
    private var listenerRegistered = false

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = emitFrom(activeController)
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            // Players post this on every seek/buffer tick: keep the artwork, only the button changes.
            val current = _state.value ?: return emitFrom(activeController)
            _state.value = current.copy(isPlaying = state?.state == PlaybackState.STATE_PLAYING)
        }
        override fun onSessionDestroyed() {
            activeController = null
            _state.value = null
            refresh()
        }
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        bindController(list)
    }

    fun refresh() {
        val m = manager ?: return
        runCatching {
            if (!listenerRegistered) {
                m.addOnActiveSessionsChangedListener(sessionsListener, component)
                listenerRegistered = true
            }
            bindController(m.getActiveSessions(component))
        }.onFailure {
            // SecurityException is expected whenever Notification Access is not granted.
            unbindController()
            _state.value = null
        }
    }

    fun togglePlayPause() {
        val c = activeController ?: return
        val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
        runCatching {
            if (playing) c.transportControls.pause() else c.transportControls.play()
        }
    }

    fun skipNext() {
        runCatching { activeController?.transportControls?.skipToNext() }
    }

    fun skipPrevious() {
        runCatching { activeController?.transportControls?.skipToPrevious() }
    }

    fun openPlayer(): Boolean {
        val pkg = _state.value?.packageName ?: return false
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return runCatching {
            ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    fun close() {
        runCatching {
            if (listenerRegistered) {
                manager?.removeOnActiveSessionsChangedListener(sessionsListener)
                listenerRegistered = false
            }
        }
        unbindController()
    }

    private fun bindController(sessions: List<MediaController>?) {
        val preferred = sessions
            ?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: sessions?.firstOrNull { it.metadata != null }
        if (preferred?.sessionToken != activeController?.sessionToken) {
            unbindController()
            activeController = preferred
            runCatching { preferred?.registerCallback(controllerCallback) }
                .onFailure { Log.w(TAG, "MediaController callback failed: ${it.message}") }
        }
        emitFrom(activeController)
    }

    private fun unbindController() {
        runCatching { activeController?.unregisterCallback(controllerCallback) }
        activeController = null
    }

    private fun emitFrom(controller: MediaController?) {
        if (controller == null) {
            _state.value = null
            return
        }
        val meta = controller.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        if (title.isBlank()) {
            _state.value = null
            return
        }
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""
        val rawArt = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val scaledArt = rawArt?.let { downscale(it, MAX_ART_PX) }?.asImageBitmap()
        val pkg = controller.packageName
        val label = runCatching {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
        val isPlaying = controller.playbackState?.state == PlaybackState.STATE_PLAYING
        _state.value = MediaFrameState(pkg, label, title, artist, scaledArt, isPlaying)
    }

    private fun downscale(src: Bitmap, maxEdge: Int): Bitmap {
        val (w, h) = computeScaledSize(src.width, src.height, maxEdge)
        return if (w != src.width || h != src.height) {
            src.scale(w, h)
        } else {
            src
        }
    }

    companion object {
        private const val TAG = "BBDroid"
        private const val MAX_ART_PX = 400
    }
}
