package dev.example.bbdroid.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.core.content.edit
import androidx.core.graphics.scale
import dev.example.bbdroid.domain.AppEntry
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

private const val TAG = "BBDroid"

private val SUPPORTED_ICON_EXTENSIONS = setOf("png", "webp", "jpg", "jpeg")

internal fun customIconFileName(appKey: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(appKey.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) } + ".png"
}

/** Largest power-of-two subsampling factor keeping both decoded dimensions >= [reqSize]. */
internal fun computeInSampleSize(srcW: Int, srcH: Int, reqSize: Int): Int {
    if (reqSize <= 0 || srcW <= reqSize || srcH <= reqSize) return 1
    var sample = 1
    val halfW = srcW / 2
    val halfH = srcH / 2
    while (halfW / sample >= reqSize && halfH / sample >= reqSize) {
        sample *= 2
    }
    return sample
}

/** Lowercase basename without extension for supported icon files, or null for directories/junk/unsupported types. */
internal fun normalizeIconName(entryPath: String): String? {
    val normalized = entryPath.replace('\\', '/')
    if (normalized.endsWith("/")) return null
    if (normalized.split('/').any { it.equals("__MACOSX", ignoreCase = true) }) return null
    val base = normalized.substringAfterLast('/').trim()
    if (base.isEmpty() || base.startsWith(".")) return null
    val dot = base.lastIndexOf('.')
    if (dot <= 0 || dot == base.lastIndex) return null
    val ext = base.substring(dot + 1).lowercase()
    if (ext !in SUPPORTED_ICON_EXTENSIONS) return null
    return base.substring(0, dot).trim().lowercase().ifEmpty { null }
}

private fun iconSlug(text: String): String =
    text.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }

/** Matches an icon archive path to installed apps by package name, exact label, or alphanumeric slug. */
internal fun matchAppsForIconEntry(entryPath: String, apps: List<AppEntry>): List<AppEntry> {
    val norm = normalizeIconName(entryPath) ?: return emptyList()
    val byPackage = apps.filter { it.packageName.lowercase() == norm }
    if (byPackage.isNotEmpty()) return byPackage
    val byLabel = apps.filter { it.label.trim().lowercase() == norm }
    if (byLabel.isNotEmpty()) return byLabel
    val targetSlug = iconSlug(norm)
    if (targetSlug.isEmpty()) return emptyList()
    return apps.filter { iconSlug(it.label) == targetSlug }
}

/**
 * Stores user-imported per-app custom icons as private 256×256 PNGs under `filesDir/custom_icons`.
 * Backed by app-private SharedPreferences (`app.key -> filename`).
 */
class CustomIconStore(context: Context) {
    private val ctx = context.applicationContext
    private val dir = File(ctx.filesDir, "custom_icons")
    private val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun keys(): Set<String> = prefs.all.keys.toSet()

    fun loadBitmap(appKey: String, sizePx: Int): Bitmap? {
        if (sizePx <= 0) return null
        val fileName = prefs.getString(appKey, null) ?: return null
        val file = File(dir, fileName)
        if (!file.isFile) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, sizePx)
            }
            val decoded = BitmapFactory.decodeFile(file.path, opts) ?: return@runCatching null
            if (decoded.width == sizePx && decoded.height == sizePx) {
                decoded
            } else {
                decoded.scale(sizePx, sizePx).also {
                    if (it !== decoded) decoded.recycle()
                }
            }
        }.onFailure { Log.w(TAG, "Custom icon load failed for $appKey", it) }.getOrNull()
    }

    fun importFromUri(appKey: String, uri: Uri): Boolean = runCatching {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { readBounded(it, MAX_ICON_BYTES) }
            ?: return false
        val pngBytes = encodeSquarePng(bytes) ?: return false
        writeIcon(appKey, pngBytes)
        true
    }.onFailure { Log.w(TAG, "Custom icon import failed for $appKey", it) }.getOrDefault(false)

    /** Imports matching `.png`/`.webp`/`.jpg`/`.jpeg` icons from a `.zip` archive; returns distinct apps updated. */
    fun importFromZip(uri: Uri, apps: List<AppEntry>): Int {
        if (apps.isEmpty()) return 0
        val updated = mutableSetOf<String>()
        runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { raw ->
                ZipInputStream(raw.buffered()).use { zip ->
                    var entries = 0
                    var totalBytes = 0L
                    while (entries < MAX_ZIP_ENTRIES && totalBytes < MAX_ZIP_TOTAL_BYTES) {
                        val entry = zip.nextEntry ?: break
                        entries++
                        if (entry.isDirectory) {
                            zip.closeEntry()
                            continue
                        }
                        val matched = matchAppsForIconEntry(entry.name, apps)
                        if (matched.isEmpty()) {
                            zip.closeEntry()
                            continue
                        }
                        val remaining = (MAX_ZIP_TOTAL_BYTES - totalBytes).coerceAtMost(MAX_ICON_BYTES.toLong()).toInt()
                        val bytes = readBoundedOrNull(zip, remaining)
                        zip.closeEntry()
                        if (bytes == null) continue
                        totalBytes += bytes.size
                        val pngBytes = encodeSquarePng(bytes) ?: continue
                        matched.forEach { app ->
                            writeIcon(app.key, pngBytes)
                            updated.add(app.key)
                        }
                    }
                }
            }
        }.onFailure { Log.w(TAG, "Icon pack zip import failed", it) }
        return updated.size
    }

    fun remove(appKey: String) {
        val fileName = prefs.getString(appKey, null)
        if (fileName != null) runCatching { File(dir, fileName).delete() }
        prefs.edit { remove(appKey) }
    }

    fun clearAll() {
        runCatching { dir.listFiles()?.forEach { it.delete() } }
        prefs.edit { clear() }
    }

    private fun writeIcon(appKey: String, pngBytes: ByteArray) {
        if (!dir.exists()) dir.mkdirs()
        val fileName = customIconFileName(appKey)
        val target = File(dir, fileName)
        val tmp = File(dir, "$fileName.tmp")
        tmp.writeBytes(pngBytes)
        if (!tmp.renameTo(target)) {
            target.writeBytes(pngBytes)
            tmp.delete()
        }
        prefs.edit { putString(appKey, fileName) }
    }

    private fun encodeSquarePng(bytes: ByteArray): ByteArray? {
        val square = decodeSquareIcon(bytes, TARGET_PX) ?: return null
        return try {
            ByteArrayOutputStream().also { out ->
                square.compress(Bitmap.CompressFormat.PNG, 100, out)
            }.toByteArray()
        } finally {
            square.recycle()
        }
    }

    private fun decodeSquareIcon(bytes: ByteArray, targetPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, targetPx)
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val side = minOf(decoded.width, decoded.height)
        val cropped = if (decoded.width != decoded.height) {
            val x = (decoded.width - side) / 2
            val y = (decoded.height - side) / 2
            Bitmap.createBitmap(decoded, x, y, side, side).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }
        return if (cropped.width != targetPx || cropped.height != targetPx) {
            cropped.scale(targetPx, targetPx).also {
                if (it !== cropped) cropped.recycle()
            }
        } else {
            cropped
        }
    }

    private fun readBounded(input: InputStream, maxBytes: Int): ByteArray =
        readBoundedOrNull(input, maxBytes) ?: error("Icon exceeds max size ($maxBytes bytes)")

    private fun readBoundedOrNull(input: InputStream, maxBytes: Int): ByteArray? {
        if (maxBytes <= 0) return null
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read < 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        return out.toByteArray().takeIf { it.isNotEmpty() }
    }

    private companion object {
        const val PREFS = "custom_icons"
        const val TARGET_PX = 256
        const val MAX_ICON_BYTES = 10 * 1024 * 1024
        const val MAX_ZIP_ENTRIES = 500
        const val MAX_ZIP_TOTAL_BYTES = 50L * 1024 * 1024
    }
}
