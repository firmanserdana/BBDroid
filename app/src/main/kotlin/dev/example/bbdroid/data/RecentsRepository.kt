package dev.example.bbdroid.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.hardware.HardwareBuffer
import android.os.Bundle
import android.os.Process
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.example.bbdroid.domain.FrameStack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Plain-data recent task record so selection/dedup logic is unit-testable without Android stubs. */
data class RawRecentTask(
    val taskId: Int,
    val packageName: String,
    val activityName: String,
    val lastActiveTime: Long,
)

/**
 * Keeps up to [max] unique, non-launcher recent tasks in the order Android returned them (most recent first).
 */
internal fun selectRecentTasks(
    raw: List<RawRecentTask>,
    selfPackage: String,
    max: Int = FrameStack.MAX_FRAMES,
): List<RawRecentTask> {
    val seen = mutableSetOf<String>()
    return raw.filter { t ->
        t.taskId > 0 && t.packageName.isNotBlank() && t.packageName != selfPackage && seen.add(t.packageName)
    }.take(max)
}

/** One live Active Frame backed by Android's privileged Recents + TaskSnapshot APIs. */
data class RecentFrame(
    val taskId: Int,
    val packageName: String,
    val activityName: String,
    val label: String,
    val thumbnail: ImageBitmap?,
)

/**
 * Tier 2 (priv-app) recents provider. Reads real recent tasks and `TaskSnapshot` window previews when
 * `MANAGE_ACTIVITY_TASKS` (and `READ_FRAME_BUFFER`) are granted via `/system/priv-app/` + allowlist XML.
 * On normal user installs, [isPrivileged] is false and callers fall back cleanly to Tier 1 icon/Hub frames.
 */
class RecentsRepository(context: Context) {

    private val ctx = context.applicationContext
    private val thumbnailCache = LruCache<Int, ImageBitmap>(16)

    fun isPrivileged(): Boolean =
        ctx.checkSelfPermission(PERM_MANAGE_ACTIVITY_TASKS) == PackageManager.PERMISSION_GRANTED

    suspend fun load(max: Int = FrameStack.MAX_FRAMES): List<RecentFrame> = withContext(Dispatchers.IO) {
        if (!isPrivileged()) return@withContext emptyList()
        runCatching {
            val service = atmService() ?: return@withContext emptyList()
            val userId = Process.myUid() / 100_000 // UserHandle.PER_USER_RANGE
            val slice = service.javaClass.getMethod(
                "getRecentTasks",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
            ).invoke(service, max * 3, 0, userId)
            val tasksList: List<*> = when (slice) {
                is List<*> -> slice
                null -> emptyList<Any>()
                else -> (slice.javaClass.getMethod("getList").invoke(slice) as? List<*>).orEmpty()
            }
            val raw = tasksList.mapNotNull { entry ->
                val info = entry as? ActivityManager.RecentTaskInfo ?: return@mapNotNull null
                val component = info.topActivity ?: info.baseActivity ?: info.baseIntent.component ?: return@mapNotNull null
                RawRecentTask(
                    taskId = info.taskId,
                    packageName = component.packageName,
                    activityName = component.className,
                    lastActiveTime = runCatching { info.javaClass.getField("lastActiveTime").getLong(info) }.getOrDefault(0L),
                )
            }
            val pm = ctx.packageManager
            selectRecentTasks(raw, ctx.packageName, max).map { t ->
                val label = runCatching {
                    pm.getApplicationLabel(pm.getApplicationInfo(t.packageName, 0)).toString()
                }.getOrDefault(t.packageName)
                RecentFrame(
                    taskId = t.taskId,
                    packageName = t.packageName,
                    activityName = t.activityName,
                    label = label,
                    thumbnail = loadSnapshot(service, t.taskId) ?: thumbnailCache.get(t.taskId),
                )
            }
        }.onFailure {
            Log.w(TAG, "Recents load failed (priv-app/hidden-api allowlist missing?): ${it.message}")
        }.getOrDefault(emptyList())
    }

    fun openTask(frame: RecentFrame, options: Bundle? = null): Boolean {
        if (isPrivileged()) {
            val started = runCatching {
                val service = atmService() ?: return@runCatching false
                service.javaClass.getMethod(
                    "startActivityFromRecents",
                    Int::class.javaPrimitiveType,
                    Bundle::class.java,
                ).invoke(service, frame.taskId, options)
                true
            }.onFailure {
                Log.w(TAG, "startActivityFromRecents failed for ${frame.taskId}: ${it.message}")
            }.getOrDefault(false)
            if (started) return true
        }
        val launch = ctx.packageManager.getLaunchIntentForPackage(frame.packageName) ?: return false
        return runCatching {
            ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options)
            true
        }.onFailure {
            Log.w(TAG, "Fallback launch failed for ${frame.packageName}: ${it.message}")
        }.getOrDefault(false)
    }

    fun removeTask(taskId: Int): Boolean {
        thumbnailCache.remove(taskId)
        if (!isPrivileged()) return false
        return runCatching {
            val service = atmService() ?: return@runCatching false
            service.javaClass.getMethod("removeTask", Int::class.javaPrimitiveType).invoke(service, taskId) as? Boolean ?: false
        }.onFailure {
            Log.w(TAG, "removeTask failed for $taskId: ${it.message}")
        }.getOrDefault(false)
    }

    private fun atmService(): Any? =
        Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)

    private fun loadSnapshot(service: Any, taskId: Int): ImageBitmap? = runCatching {
        val snapshot = invokeGetTaskSnapshot(service, taskId, isLowResolution = true)
            ?: invokeGetTaskSnapshot(service, taskId, isLowResolution = false)
            ?: return@runCatching null
        val buffer = snapshot.javaClass.getMethod("getHardwareBuffer").invoke(snapshot) as? HardwareBuffer
            ?: return@runCatching null
        try {
            val colorSpace = runCatching {
                snapshot.javaClass.getMethod("getColorSpace").invoke(snapshot) as? ColorSpace
            }.getOrNull()
            Bitmap.wrapHardwareBuffer(buffer, colorSpace)
                ?.copy(Bitmap.Config.ARGB_8888, false)
                ?.asImageBitmap()
                ?.also { thumbnailCache.put(taskId, it) }
        } finally {
            runCatching { buffer.close() }
        }
    }.onFailure {
        Log.w(TAG, "TaskSnapshot unavailable for task $taskId: ${it.message}")
    }.getOrNull()

    private fun invokeGetTaskSnapshot(service: Any, taskId: Int, isLowResolution: Boolean): Any? {
        val twoArg = runCatching {
            service.javaClass.getMethod(
                "getTaskSnapshot",
                Int::class.javaPrimitiveType,
                Boolean::class.javaPrimitiveType,
            )
        }.getOrNull()
        if (twoArg != null) return twoArg.invoke(service, taskId, isLowResolution)

        val threeArg = service.javaClass.getMethod(
            "getTaskSnapshot",
            Int::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType,
        )
        return threeArg.invoke(service, taskId, isLowResolution, false)
    }

    companion object {
        private const val TAG = "BBDroid"
        const val PERM_MANAGE_ACTIVITY_TASKS = "android.permission.MANAGE_ACTIVITY_TASKS"
    }
}
