package dev.example.bbdroid.data

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.graphics.scale
import android.graphics.ColorSpace
import android.hardware.HardwareBuffer
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import android.provider.Settings
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.Immutable
import dev.example.bbdroid.domain.FrameStack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper

/** Active backend tier for Active Frames, resolved automatically at runtime. */
enum class RecentsMode {
    /** Installed under `/system/priv-app/` (root module or custom ROM): full live previews + Quickstep. */
    PRIV_APP,
    /** No root, Shizuku running & granted (Wireless Debugging / ADB): full live previews via shell binder. */
    SHIZUKU,
    /** No root, no Shizuku, Usage access granted: tracks all recently opened apps across the phone. */
    USAGE_STATS,
    /** Plain user install: tracks apps launched from BBDroid (icon/Hub frames + widgets). */
    LAUNCHER_ONLY,
}

internal fun resolveRecentsMode(
    isPrivileged: Boolean,
    shizukuGranted: Boolean,
    usageAccessGranted: Boolean,
): RecentsMode = when {
    isPrivileged -> RecentsMode.PRIV_APP
    shizukuGranted -> RecentsMode.SHIZUKU
    usageAccessGranted -> RecentsMode.USAGE_STATS
    else -> RecentsMode.LAUNCHER_ONLY
}

/** Plain-data recent task record so selection/dedup logic is unit-testable without Android stubs. */
data class RawRecentTask(
    val taskId: Int,
    val packageName: String,
    val activityName: String,
    val lastActiveTime: Long,
)

/** Plain-data usage record so UsageStats filtering/ranking is unit-testable without Android stubs. */
data class UsageRecord(
    val packageName: String,
    val lastTimeUsed: Long,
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

/**
 * Picks up to [max] most recently used launchable app packages (excluding BBDroid and dismissed entries
 * that haven't been reopened since they were closed).
 */
internal fun selectUsagePackages(
    records: List<UsageRecord>,
    selfPackage: String,
    launchablePackages: Set<String>,
    dismissedAt: Map<String, Long>,
    max: Int = FrameStack.MAX_FRAMES,
): List<String> {
    val seen = mutableSetOf<String>()
    return records
        .asSequence()
        .filter { r ->
            r.lastTimeUsed > 0L &&
                r.packageName.isNotBlank() &&
                r.packageName != selfPackage &&
                r.packageName in launchablePackages &&
                r.lastTimeUsed > (dismissedAt[r.packageName] ?: 0L)
        }
        .sortedByDescending { it.lastTimeUsed }
        .map { it.packageName }
        .filter { seen.add(it) }
        .take(max)
        .toList()
}

/** Scales ([width], [height]) down so the longer edge is at most [maxLongEdgePx], never upscaling. */
internal fun computeScaledSize(
    width: Int,
    height: Int,
    maxLongEdgePx: Int = RecentsRepository.MAX_SNAPSHOT_LONG_EDGE_PX,
): Pair<Int, Int> {
    if (width <= 0 || height <= 0 || maxLongEdgePx <= 0) return width to height
    val longEdge = maxOf(width, height)
    if (longEdge <= maxLongEdgePx) return width to height
    val scale = maxLongEdgePx.toFloat() / longEdge.toFloat()
    val dstW = (width * scale).toInt().coerceAtLeast(1)
    val dstH = (height * scale).toInt().coerceAtLeast(1)
    return dstW to dstH
}

/** One live Active Frame backed by Android's Recents + TaskSnapshot APIs (`priv-app` or Shizuku). */
@Immutable
data class RecentFrame(
    val taskId: Int,
    val packageName: String,
    val activityName: String,
    val label: String,
    val thumbnail: ImageBitmap?,
)

private data class CachedSnapshot(val lastActiveTime: Long, val bitmap: ImageBitmap)

/**
 * Universal recents provider supporting all install tiers automatically in a single APK:
 *  - [RecentsMode.PRIV_APP]: root/ROM `priv-app` direct `ActivityTaskManager.getService()`.
 *  - [RecentsMode.SHIZUKU]: no-root `ShizukuBinderWrapper` + `HiddenApiBypass` around `activity_task`.
 *  - [RecentsMode.USAGE_STATS]: no-root `UsageStatsManager` for all-apps recent tracking.
 *  - [RecentsMode.LAUNCHER_ONLY]: clean fallback to BBDroid-tracked apps + widgets.
 */
class RecentsRepository(context: Context) {

    private val ctx = context.applicationContext
    private val thumbnailCache = LruCache<Int, CachedSnapshot>(FrameStack.MAX_FRAMES)
    private val dismissedUsageAt = ConcurrentHashMap<String, Long>()
    private val methodCache = ConcurrentHashMap<String, Method>()
    private val missingMethods = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var hiddenApiUnlocked = false

    fun isPrivileged(): Boolean =
        ctx.checkSelfPermission(PERM_MANAGE_ACTIVITY_TASKS) == PackageManager.PERMISSION_GRANTED

    fun isShizukuRunning(): Boolean =
        runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun isShizukuGranted(): Boolean =
        isShizukuRunning() && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

    fun requestShizukuPermission(requestCode: Int = SHIZUKU_REQ_CODE) {
        if (isShizukuRunning()) {
            runCatching { Shizuku.requestPermission(requestCode) }
                .onFailure { Log.w(TAG, "Shizuku requestPermission failed: ${it.message}") }
        }
    }

    @Suppress("DEPRECATION")
    fun hasUsageAccess(): Boolean = runCatching {
        val appOps = ctx.getSystemService(AppOpsManager::class.java) ?: return@runCatching false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            ctx.packageName,
        )
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun usageAccessSettingsIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)

    fun mode(): RecentsMode = resolveRecentsMode(
        isPrivileged = isPrivileged(),
        shizukuGranted = isShizukuGranted(),
        usageAccessGranted = hasUsageAccess(),
    )

    fun hasLivePreviews(): Boolean = isPrivileged() || isShizukuGranted()

    /** Recent tasks without previews, most recent first. Much cheaper than [load] when no pictures are needed. */
    suspend fun recentTasks(max: Int = FrameStack.MAX_FRAMES): List<RawRecentTask> = withContext(Dispatchers.IO) {
        if (!hasLivePreviews()) return@withContext emptyList()
        runCatching { atmService()?.let { queryTasks(it, max) }.orEmpty() }
            .onFailure { Log.w(TAG, "Recent tasks query failed: ${it.message}") }
            .getOrDefault(emptyList())
    }

    private fun queryTasks(service: Any, max: Int): List<RawRecentTask> {
        val userId = Process.myUid() / 100_000 // UserHandle.PER_USER_RANGE
        val getRecentTasks = cachedMethod(
            service.javaClass,
            "getRecentTasks",
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
        ) ?: return emptyList()
        val slice = getRecentTasks.invoke(service, max * 3, 0, userId)
        val tasksList: List<*> = when (slice) {
            is List<*> -> slice
            null -> emptyList<Any>()
            else -> (cachedMethod(slice.javaClass, "getList")?.invoke(slice) as? List<*>).orEmpty()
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
        return selectRecentTasks(raw, ctx.packageName, max)
    }

    suspend fun load(max: Int = FrameStack.MAX_FRAMES): List<RecentFrame> = withContext(Dispatchers.IO) {
        if (!hasLivePreviews()) return@withContext emptyList()
        runCatching {
            val service = atmService() ?: return@withContext emptyList()
            val selected = queryTasks(service, max)
            val activeIds = selected.map { it.taskId }.toSet()
            // Evict cached snapshots for tasks that dropped out of the visible recent list.
            thumbnailCache.snapshot().keys.forEach { id -> if (id !in activeIds) thumbnailCache.remove(id) }

            val pm = ctx.packageManager
            coroutineScope {
                selected.mapIndexed { index, t ->
                    async {
                        val label = runCatching {
                            pm.getApplicationLabel(pm.getApplicationInfo(t.packageName, 0)).toString()
                        }.getOrDefault(t.packageName)
                        val cached = thumbnailCache.get(t.taskId)
                        // Always refresh index 0 (most recently used app); reuse unchanged lower-ranked snapshots.
                        val bitmap = if (index > 0 && cached != null && t.lastActiveTime > 0L && cached.lastActiveTime == t.lastActiveTime) {
                            cached.bitmap
                        } else {
                            loadSnapshot(service, t.taskId, t.lastActiveTime) ?: cached?.bitmap
                        }
                        RecentFrame(
                            taskId = t.taskId,
                            packageName = t.packageName,
                            activityName = t.activityName,
                            label = label,
                            thumbnail = bitmap,
                        )
                    }
                }.awaitAll()
            }
        }.onFailure {
            Log.w(TAG, "Recents load failed (priv-app/Shizuku allowlist missing?): ${it.message}")
        }.getOrDefault(emptyList())
    }

    suspend fun loadUsagePackages(
        launchablePackages: Set<String>,
        max: Int = FrameStack.MAX_FRAMES,
    ): List<String> = withContext(Dispatchers.IO) {
        if (!hasUsageAccess() || launchablePackages.isEmpty()) return@withContext emptyList()
        runCatching {
            val usm = ctx.getSystemService(UsageStatsManager::class.java) ?: return@withContext emptyList()
            val end = System.currentTimeMillis()
            val start = end - USAGE_WINDOW_MS
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end).orEmpty()
            val records = stats.map { UsageRecord(it.packageName, it.lastTimeUsed) }
            selectUsagePackages(records, ctx.packageName, launchablePackages, dismissedUsageAt, max)
        }.onFailure {
            Log.w(TAG, "UsageStats load failed: ${it.message}")
        }.getOrDefault(emptyList())
    }

    fun dismissUsagePackage(packageName: String) {
        dismissedUsageAt[packageName] = System.currentTimeMillis()
    }

    fun openTask(frame: RecentFrame, options: Bundle? = null): Boolean = openTask(frame.taskId, frame.packageName, options)

    fun openTask(taskId: Int, packageName: String, options: Bundle? = null): Boolean {
        if (hasLivePreviews()) {
            val started = runCatching {
                val service = atmService() ?: return@runCatching false
                val method = cachedMethod(
                    service.javaClass,
                    "startActivityFromRecents",
                    Int::class.javaPrimitiveType,
                    Bundle::class.java,
                ) ?: return@runCatching false
                method.invoke(service, taskId, options)
                true
            }.onFailure {
                Log.w(TAG, "startActivityFromRecents failed for $taskId: ${it.message}")
            }.getOrDefault(false)
            if (started) return true
        }
        val launch = ctx.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return runCatching {
            ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options)
            true
        }.onFailure {
            Log.w(TAG, "Fallback launch failed for $packageName: ${it.message}")
        }.getOrDefault(false)
    }

    fun removeTask(taskId: Int): Boolean {
        thumbnailCache.remove(taskId)
        if (!hasLivePreviews()) return false
        return runCatching {
            val service = atmService() ?: return@runCatching false
            val method = cachedMethod(service.javaClass, "removeTask", Int::class.javaPrimitiveType)
                ?: return@runCatching false
            method.invoke(service, taskId) as? Boolean ?: false
        }.onFailure {
            Log.w(TAG, "removeTask failed for $taskId: ${it.message}")
        }.getOrDefault(false)
    }

    private fun unlockHiddenApisIfNeeded() {
        if (hiddenApiUnlocked) return
        runCatching {
            HiddenApiBypass.addHiddenApiExemptions(
                "Landroid/app/",
                "Landroid/window/",
                "Landroid/content/pm/", // ParceledListSlice, which getRecentTasks answers with
                "Landroid/os/ServiceManager;",
            )
            hiddenApiUnlocked = true
        }.onFailure {
            Log.w(TAG, "HiddenApiBypass failed: ${it.message}")
        }
    }

    private fun atmService(): Any? {
        if (isPrivileged()) {
            return Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)
        }
        if (isShizukuGranted()) {
            unlockHiddenApisIfNeeded()
            val rawBinder = SystemServiceHelper.getSystemService("activity_task") ?: return null
            val wrapped = ShizukuBinderWrapper(rawBinder)
            return Class.forName("android.app.IActivityTaskManager\$Stub")
                .getMethod("asInterface", IBinder::class.java)
                .invoke(null, wrapped)
        }
        return null
    }

    private fun cachedMethod(clazz: Class<*>, name: String, vararg paramTypes: Class<*>?): Method? {
        val key = "${clazz.name}#$name(${paramTypes.joinToString(",") { it?.name ?: "null" }})"
        methodCache[key]?.let { return it }
        if (key in missingMethods) return null
        val found = runCatching { clazz.getMethod(name, *paramTypes) }.getOrNull()
        if (found != null) methodCache[key] = found
        else if (missingMethods.add(key)) Log.w(TAG, "Not available on this Android version: $key")
        return found
    }

    private fun loadSnapshot(service: Any, taskId: Int, lastActiveTime: Long): ImageBitmap? = runCatching {
        val snapshot = invokeGetTaskSnapshot(service, taskId, isLowResolution = true)
            ?: invokeGetTaskSnapshot(service, taskId, isLowResolution = false)
            ?: return@runCatching null
        val buffer = cachedMethod(snapshot.javaClass, "getHardwareBuffer")?.invoke(snapshot) as? HardwareBuffer
            ?: return@runCatching null
        try {
            val colorSpace = runCatching {
                cachedMethod(snapshot.javaClass, "getColorSpace")?.invoke(snapshot) as? ColorSpace
            }.getOrNull()
            val copied = Bitmap.wrapHardwareBuffer(buffer, colorSpace)
                ?.copy(Bitmap.Config.ARGB_8888, false)
                ?: return@runCatching null
            val (dstW, dstH) = computeScaledSize(copied.width, copied.height)
            val finalBitmap = if (dstW != copied.width || dstH != copied.height) {
                copied.scale(dstW, dstH).also {
                    if (it !== copied) copied.recycle()
                }
            } else {
                copied
            }
            finalBitmap.asImageBitmap()
                .also { thumbnailCache.put(taskId, CachedSnapshot(lastActiveTime, it)) }
        } finally {
            runCatching { buffer.close() }
        }
    }.onFailure {
        Log.w(TAG, "TaskSnapshot unavailable for task $taskId: ${it.message}")
    }.getOrNull()

    private fun invokeGetTaskSnapshot(service: Any, taskId: Int, isLowResolution: Boolean): Any? {
        val twoArg = cachedMethod(
            service.javaClass,
            "getTaskSnapshot",
            Int::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType,
        )
        if (twoArg != null) return twoArg.invoke(service, taskId, isLowResolution)

        val threeArg = cachedMethod(
            service.javaClass,
            "getTaskSnapshot",
            Int::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType,
        ) ?: return null
        return threeArg.invoke(service, taskId, isLowResolution, false)
    }

    companion object {
        private const val TAG = "BBDroid"
        private const val USAGE_WINDOW_MS = 24L * 60L * 60L * 1000L
        internal const val MAX_SNAPSHOT_LONG_EDGE_PX = 900
        const val PERM_MANAGE_ACTIVITY_TASKS = "android.permission.MANAGE_ACTIVITY_TASKS"
        const val SHIZUKU_REQ_CODE = 0xBBD1
    }
}
