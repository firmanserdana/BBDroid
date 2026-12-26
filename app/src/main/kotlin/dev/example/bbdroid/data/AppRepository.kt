package dev.example.bbdroid.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import androidx.core.net.toUri
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import dev.example.bbdroid.domain.AppEntry
import dev.example.bbdroid.domain.AppSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private const val TAG = "BBDroid"

/** Installed launchable apps across the user's profiles, via [LauncherApps]. */
class AppRepository(context: Context) {

    private val appContext = context.applicationContext
    private val launcherApps = appContext.getSystemService(LauncherApps::class.java)
    private val userManager = appContext.getSystemService(UserManager::class.java)
    private val iconCache = LruCache<String, ImageBitmap>(256)
    private val prewarmDispatcher = Dispatchers.IO.limitedParallelism(2)

    private fun iconKey(app: AppEntry, sizePx: Int, monochrome: Boolean) =
        "${app.key}@$sizePx${if (monochrome) "m" else ""}"

    /** Evicts only cached icons belonging to [packageName] instead of blowing away the entire cache. */
    fun evictPackage(packageName: String) {
        val prefix = "$packageName/"
        iconCache.snapshot().keys.forEach { key ->
            if (key.startsWith(prefix)) iconCache.remove(key)
        }
    }

    /** Pre-decodes up to [maxCount] icons in the background so initial App Grid swipes don't hitch. */
    suspend fun prewarmIcons(
        apps: List<AppEntry>,
        sizePx: Int,
        monochrome: Boolean = false,
        maxCount: Int = 40,
    ) = withContext(prewarmDispatcher) {
        if (sizePx <= 0) return@withContext
        apps.asSequence()
            .take(maxCount)
            .forEach { app ->
                if (iconCache.get(iconKey(app, sizePx, monochrome)) == null) {
                    icon(app, sizePx, monochrome)
                }
            }
    }

    /** Synchronous in-memory lookup so cached grid tiles render immediately without flashing or launching a coroutine. */
    fun cachedIcon(app: AppEntry, sizePx: Int, monochrome: Boolean = false): ImageBitmap? =
        iconCache.get(iconKey(app, sizePx, monochrome))

    /** Emits the sorted app list now and again whenever packages change. */
    fun apps(): Flow<List<AppEntry>> = callbackFlow {
        fun push() { trySend(Unit) }
        val callback = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) = push()
            override fun onPackageAdded(packageName: String, user: UserHandle) = push()
            override fun onPackageChanged(packageName: String, user: UserHandle) {
                evictPackage(packageName)
                dev.example.bbdroid.ui.clearPackageIconCache(packageName)
                push()
            }
            override fun onPackagesAvailable(p: Array<out String>, user: UserHandle, r: Boolean) = push()
            override fun onPackagesUnavailable(p: Array<out String>, user: UserHandle, r: Boolean) = push()
        }
        // Listen first, then load: a package change in between is not missed. Bursts of changes reload once.
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        push()
        awaitClose { launcherApps.unregisterCallback(callback) }
    }.conflate().map { load() }.flowOn(Dispatchers.IO)

    private fun load(): List<AppEntry> {
        val self = appContext.packageName
        val entries = launcherApps.profiles.flatMap { user ->
            val serial = userManager.getSerialNumberForUser(user)
            launcherApps.getActivityList(null, user).map { info ->
                AppEntry(
                    label = info.label.toString(),
                    packageName = info.componentName.packageName,
                    activityName = info.componentName.className,
                    userSerial = serial,
                )
            }
        }.filterNot { it.packageName == self }
        Log.d(TAG, "Loaded ${entries.size} launchable activities")
        return AppSearch.sortByLabel(entries)
    }

    /**
     * Loads (and caches) the icon at [sizePx]. Call off the main thread.
     * With [monochrome], uses the adaptive icon's monochrome layer (Android 13+ "themed icons") in white,
     * for a uniform BB10-like grid; falls back to the full-colour icon when the app has none.
     */
    fun icon(app: AppEntry, sizePx: Int, monochrome: Boolean = false): ImageBitmap? {
        val cacheKey = iconKey(app, sizePx, monochrome)
        iconCache.get(cacheKey)?.let { return it }
        val user = userFor(app) ?: return null
        val density = appContext.resources.displayMetrics.densityDpi
        return runCatching {
            val info = launcherApps.resolveActivity(app.intentFor(), user) ?: return null
            ((if (monochrome) monochromeBitmap(info.getIcon(density), sizePx) else null)
                ?: info.getBadgedIcon(density).toBitmap(sizePx, sizePx))
                .asImageBitmap()
        }.onFailure { Log.w(TAG, "Icon load failed for ${app.key}", it) }
            .getOrNull()
            ?.also { iconCache.put(cacheKey, it) }
    }

    private fun monochromeBitmap(icon: Drawable, sizePx: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val mono = (icon as? AdaptiveIconDrawable)?.monochrome?.mutate() ?: return null
        // Adaptive layers are 108 dp with the visible 72 dp in the middle: draw the layer 1.5x and centre it.
        val bitmap = createBitmap(sizePx, sizePx)
        val inset = sizePx / 4
        mono.setBounds(-inset, -inset, sizePx + inset, sizePx + inset)
        mono.setTint(Color.WHITE)
        mono.draw(Canvas(bitmap))
        return bitmap
    }

    /** Starts the app's main activity. Returns false if it could not be started. */
    fun launch(app: AppEntry, sourceBounds: Rect? = null, options: Bundle? = null): Boolean {
        val user = userFor(app) ?: return false
        return runCatching {
            launcherApps.startMainActivity(ComponentName(app.packageName, app.activityName), user, sourceBounds, options)
            Log.i(TAG, "Launched ${app.packageName}")
            true
        }.onFailure { Log.w(TAG, "Launch failed for ${app.key}", it) }.getOrDefault(false)
    }

    fun canUninstall(app: AppEntry): Boolean = runCatching {
        // Through LauncherApps: the package manager only knows the personal profile, not work apps.
        val flags = launcherApps.getApplicationInfo(app.packageName, 0, userFor(app) ?: return false).flags
        (flags and ApplicationInfo.FLAG_SYSTEM) == 0
    }.getOrDefault(false)

    /** Opens the system's App info for this copy of the app (personal or work). */
    fun showAppInfo(app: AppEntry) {
        val user = userFor(app) ?: return
        runCatching { launcherApps.startAppDetailsActivity(ComponentName(app.packageName, app.activityName), user, null, null) }
            .onFailure { Log.w(TAG, "App info failed for ${app.key}", it) }
    }

    fun uninstallIntent(app: AppEntry): Intent =
        Intent(Intent.ACTION_DELETE, "package:${app.packageName}".toUri())
            .apply { userFor(app)?.let { putExtra(Intent.EXTRA_USER, it) } } // work-profile copy, not the personal one

    private fun userFor(app: AppEntry): UserHandle? = userManager.getUserForSerialNumber(app.userSerial)

    private fun AppEntry.intentFor() = android.content.Intent(android.content.Intent.ACTION_MAIN)
        .addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        .setComponent(ComponentName(packageName, activityName))
}
