package dev.example.bbdroid.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.example.bbdroid.data.AppRepository
import dev.example.bbdroid.domain.AppEntry
import dev.example.bbdroid.domain.AppSearch
import dev.example.bbdroid.domain.FrameStack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    val repository = AppRepository(app)
    private val prefs = app.getSharedPreferences("home", Context.MODE_PRIVATE)

    val apps: StateFlow<List<AppEntry>?> =
        repository.apps().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val frameStack = MutableStateFlow(
        FrameStack(prefs.getString(KEY_FRAMES, "")!!.split('\n').filter { it.isNotBlank() })
    )

    /** Frames resolved against installed apps (uninstalled apps drop out). */
    val frames: StateFlow<List<AppEntry>> = combine(apps, frameStack) { list, stack ->
        val byKey = list.orEmpty().associateBy { it.key }
        stack.keys.mapNotNull { byKey[it] }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val results: StateFlow<List<AppEntry>> = combine(apps, _query) { list, q ->
        AppSearch.filter(list.orEmpty(), q)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun setQuery(q: String) { _query.value = q }

    fun launch(app: AppEntry): Boolean {
        val ok = repository.launch(app)
        if (ok) updateFrames { it.opened(app.key) }
        return ok
    }

    fun closeFrame(app: AppEntry) = updateFrames { it.closed(app.key) }

    private fun updateFrames(change: (FrameStack) -> FrameStack) {
        frameStack.update(change)
        prefs.edit().putString(KEY_FRAMES, frameStack.value.keys.joinToString("\n")).apply()
    }

    private companion object { const val KEY_FRAMES = "frames" }
}
