package dev.example.bbdroid.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateCheckResult {
    data class UpToDate(val current: String) : UpdateCheckResult
    data class Available(val tag: String, val url: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

/** On-demand GitHub Releases update checker (runs only when user taps "Check for updates"). */
object UpdateChecker {
    private const val LATEST_URL = "https://api.github.com/repos/firmanserdana/BBDroid/releases/latest"
    private const val FALLBACK_PAGE = "https://github.com/firmanserdana/BBDroid/releases"

    internal fun parseVersion(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')
        return cleaned.split('.').mapNotNull { it.toIntOrNull() }.take(4)
    }

    internal fun isNewerVersion(current: String, latestTag: String): Boolean {
        val cur = parseVersion(current)
        val lat = parseVersion(latestTag)
        if (cur.isEmpty() || lat.isEmpty()) return false
        val maxLen = maxOf(cur.size, lat.size)
        for (i in 0 until maxLen) {
            val c = cur.getOrElse(i) { 0 }
            val l = lat.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }

    suspend fun checkLatest(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(LATEST_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "BBDroid/$currentVersion")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@runCatching UpdateCheckResult.Error("GitHub returned HTTP $code")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val tag = json.optString("tag_name").ifBlank {
                    return@runCatching UpdateCheckResult.Error("Missing tag_name")
                }
                val htmlUrl = json.optString("html_url").ifBlank { FALLBACK_PAGE }
                if (isNewerVersion(currentVersion, tag)) {
                    UpdateCheckResult.Available(tag, htmlUrl)
                } else {
                    UpdateCheckResult.UpToDate(currentVersion)
                }
            } finally {
                conn.disconnect()
            }
        }.getOrElse { UpdateCheckResult.Error(it.message ?: "Network error") }
    }
}
