package dev.example.bbdroid.data.mail

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/** A file added to a mail being written: a private copy, because access to the picked original ends with the session. */
data class DraftFile(val path: String, val name: String, val mimeType: String, val size: Long)

/** A name that is safe as a file name here (picked files can be called anything, even "../x"). */
internal fun safeFileName(name: String): String =
    name.replace(Regex("[^A-Za-z0-9._ -]"), "_").trimStart('.', ' ').takeLast(80).ifBlank { "attachment" }

object DraftFiles {
    /** Mail grows by about a third when encoded, and the usual provider limit is 25 MB. */
    const val MAX_TOTAL = 18L * 1024 * 1024
    private fun root(context: Context) = File(context.filesDir, "drafts")

    /** Copies [uri] in. [room] is how many bytes still fit in this mail. */
    suspend fun add(context: Context, uri: Uri, room: Long): DraftFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val name = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "attachment"
        val file = File(File(root(context), UUID.randomUUID().toString()).apply { mkdirs() }, safeFileName(name))
        try {
            var total = 0L
            (resolver.openInputStream(uri) ?: throw IOException("no data")).use { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > room) throw MailException("$name is too big. A mail can carry about ${MAX_TOTAL / 1024 / 1024} MB in total.")
                        out.write(buffer, 0, n)
                    }
                }
            }
            DraftFile(file.path, name, resolver.getType(uri) ?: "application/octet-stream", total)
        } catch (e: Exception) {
            file.parentFile?.deleteRecursively()
            throw if (e is IOException || e is SecurityException) MailException("Couldn't read $name.", e) else e
        }
    }

    suspend fun delete(files: List<DraftFile>) = withContext(Dispatchers.IO) { files.forEach { File(it.path).parentFile?.deleteRecursively() } }

    /** Leftovers of drafts that are gone (the app was closed at the wrong moment). */
    suspend fun prune(context: Context, keep: List<DraftFile>) = withContext(Dispatchers.IO) {
        val used = keep.mapNotNull { File(it.path).parentFile?.name }.toSet()
        root(context).listFiles()?.filter { it.name !in used }?.forEach { it.deleteRecursively() }
    }
}
