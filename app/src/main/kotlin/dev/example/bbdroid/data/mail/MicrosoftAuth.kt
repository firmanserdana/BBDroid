package dev.example.bbdroid.data.mail

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.core.content.edit
import androidx.core.net.toUri
import dev.example.bbdroid.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Microsoft sign-in for Outlook.com / Microsoft 365 mail: OAuth 2.0 authorization code flow with PKCE, as a public
 * client (no secret in the app). Scopes and the XOAUTH2 use are from Microsoft's "Authenticate an IMAP, POP or SMTP
 * connection using OAuth" page (read 2026-11-06). The refresh token is kept encrypted in [SecretStore]; access tokens
 * only in memory.
 *
 * Needs an app registration (client id) of your own: docs/runbooks/microsoft-mail-setup.md. Until then [configured]
 * is false and Settings says so.
 */
object MicrosoftAuth {
    private const val AUTHORITY = "https://login.microsoftonline.com/common/oauth2/v2.0"
    private const val SCOPES = "offline_access openid email https://outlook.office.com/IMAP.AccessAsUser.All https://outlook.office.com/SMTP.Send"
    private const val PREFS = "ms_oauth_pending"

    val configured get() = BuildConfig.MS_CLIENT_ID.isNotBlank()
    fun redirectUri(context: Context) = "${context.packageName}://oauth/microsoft"

    /** Browser URL that starts the sign-in. Remembers the PKCE verifier and state until [finish]. */
    fun startUri(context: Context, emailHint: String): Uri {
        val verifier = random(48)
        val state = random(16)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString("verifier", verifier).putString("state", state)
        }
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        return "$AUTHORITY/authorize".toUri().buildUpon()
            .appendQueryParameter("client_id", BuildConfig.MS_CLIENT_ID)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", redirectUri(context))
            .appendQueryParameter("response_mode", "query")
            .appendQueryParameter("scope", SCOPES)
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .apply { if (emailHint.isNotBlank()) appendQueryParameter("login_hint", emailHint) }
            .appendQueryParameter("prompt", "select_account")
            .build()
    }

    /** Result of a finished sign-in: the account's address and its refresh token (to be stored by the caller). */
    class Grant(val email: String, val name: String, val refreshToken: String, val accessToken: String, val expiresAt: Long)

    /** Handles the browser's redirect back to the app (network call: not on the main thread). */
    fun finish(context: Context, redirect: Uri): Grant {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val verifier = prefs.getString("verifier", null) ?: throw MailException("Sign-in expired. Try again.")
        val state = prefs.getString("state", null)
        prefs.edit { clear() }
        redirect.getQueryParameter("error")?.let { error ->
            throw MailException("Microsoft sign-in: ${redirect.getQueryParameter("error_description")?.take(160) ?: error}")
        }
        if (redirect.getQueryParameter("state") != state) throw MailException("Sign-in didn't match. Try again.")
        val code = redirect.getQueryParameter("code") ?: throw MailException("Microsoft sent no sign-in code.")
        val json = tokenRequest(
            "grant_type" to "authorization_code", "code" to code,
            "redirect_uri" to redirectUri(context), "code_verifier" to verifier,
        )
        // The ID token came straight from Microsoft's token endpoint over TLS, so its claims are read without
        // re-verifying the signature (OpenID Connect Core 3.1.3.7 allows this for the direct token response).
        val claims = json.optString("id_token").split('.').getOrNull(1)?.let {
            runCatching { JSONObject(String(Base64.decode(it, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))) }.getOrNull()
        } ?: JSONObject()
        val email = claims.optString("email").ifBlank { claims.optString("preferred_username") }
        if (email.isBlank()) throw MailException("Microsoft didn't share the account's email address.")
        return Grant(
            email = email, name = claims.optString("name"),
            refreshToken = json.optString("refresh_token").ifBlank { throw MailException("Microsoft gave no lasting sign-in (offline_access).") },
            accessToken = json.getString("access_token"),
            expiresAt = System.currentTimeMillis() + json.optLong("expires_in", 3600) * 1000,
        )
    }

    private class Cached(val token: String, val expiresAt: Long)
    private val cache = mutableMapOf<String, Cached>()
    private val refreshLocks = java.util.concurrent.ConcurrentHashMap<String, Any>()

    fun remember(accountId: String, grant: Grant) = synchronized(cache) { cache[accountId] = Cached(grant.accessToken, grant.expiresAt) }

    /** A valid access token for [account]: cached, or refreshed with the stored refresh token. Blocking network call. */
    fun accessToken(context: Context, account: MailAccount): String {
        synchronized(cache) { cache[account.id]?.takeIf { it.expiresAt - 60_000 > System.currentTimeMillis() }?.let { return it.token } }
        val lock = refreshLocks.computeIfAbsent(account.id) { Any() }
        synchronized(lock) {
            synchronized(cache) { cache[account.id]?.takeIf { it.expiresAt - 60_000 > System.currentTimeMillis() }?.let { return it.token } }
            val refresh = SecretStore.get(context, account.id) ?: throw MailException("Microsoft sign-in missing. Remove the account and sign in again.")
            val json = tokenRequest("grant_type" to "refresh_token", "refresh_token" to refresh)
            // Microsoft may rotate the refresh token; keep the newest.
            json.optString("refresh_token").takeIf { it.isNotBlank() && it != refresh }?.let { SecretStore.put(context, account.id, it) }
            val token = json.getString("access_token")
            synchronized(cache) { cache[account.id] = Cached(token, System.currentTimeMillis() + json.optLong("expires_in", 3600) * 1000) }
            return token
        }
    }

    fun forget(accountId: String) {
        synchronized(cache) { cache.remove(accountId) }
        refreshLocks.remove(accountId)
    }

    private fun tokenRequest(vararg fields: Pair<String, String>): JSONObject {
        val form = (listOf("client_id" to BuildConfig.MS_CLIENT_ID, "scope" to SCOPES) + fields)
            .joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
        val conn = URL("$AUTHORITY/token").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"; conn.doOutput = true
            conn.connectTimeout = 15_000; conn.readTimeout = 30_000
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            conn.outputStream.use { it.write(form.toByteArray()) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
            if (code !in 200..299) {
                val error = json.optString("error")
                throw MailException(
                    if (error == "invalid_grant") "Microsoft sign-in expired. Remove the account and sign in again."
                    else "Microsoft sign-in: ${json.optString("error_description").lineSequence().firstOrNull()?.take(160) ?: "HTTP $code"}",
                )
            }
            return json
        } catch (e: java.io.IOException) {
            throw MailException("Can't reach Microsoft (${e.message?.take(80)})", e, retryable = true)
        } finally { conn.disconnect() }
    }

    private fun random(bytes: Int): String = ByteArray(bytes).also { SecureRandom().nextBytes(it) }
        .let { Base64.encodeToString(it, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING) }
}
