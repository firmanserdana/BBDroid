package dev.example.bbdroid.data.mail

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** IMAP: IMAP/SMTP with a password. OUTLOOK: IMAP/SMTP with a Microsoft OAuth token (XOAUTH2). GMAIL: Gmail REST API. */
enum class MailType { IMAP, OUTLOOK, GMAIL }
enum class Security { SSL, STARTTLS, NONE }

/** A mailbox connected to the Hub. The password (IMAP) lives in [SecretStore], never here. */
data class MailAccount(
    val id: String = UUID.randomUUID().toString().take(8),
    val type: MailType,
    val email: String,
    val name: String = "",
    val imapHost: String = "",
    val imapPort: Int = 993,
    val imapSecurity: Security = Security.SSL,
    val smtpHost: String = "",
    val smtpPort: Int = 465,
    val smtpSecurity: Security = Security.SSL,
    val username: String = email,
    /** A mail app whose notifications the Hub hides because this account shows the same mail (e.g. Gmail). */
    val hidePackage: String? = null,
    val lastSync: Long = 0,
    val error: String? = null,
    /** How many of the newest inbox mails the Hub keeps; "Load older mail" raises it. */
    val window: Int = DEFAULT_WINDOW,
    /** The inbox holds more mail than [window] (set by each sync); "Load older mail" is offered only then. */
    val hasOlder: Boolean = true,
    /** Mailbox generation (IMAP UIDVALIDITY) seen at the last sync; a change means stored refs are stale. */
    val generation: String? = null,
    /** Post a notification for new mail. Off when a linked mail app ([hidePackage]) already notifies. */
    val notify: Boolean = true,
    /** Added under every mail sent from this account; blank for none. */
    val signature: String = "",
) {
    /** Hub "package" for this account's items, so the account rail groups them like an app. */
    val hubPackage get() = PREFIX + id
    val label get() = name.ifBlank { email }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("type", type.name).put("email", email).put("name", name)
        .put("imapHost", imapHost).put("imapPort", imapPort).put("imapSecurity", imapSecurity.name)
        .put("smtpHost", smtpHost).put("smtpPort", smtpPort).put("smtpSecurity", smtpSecurity.name)
        .put("username", username).put("hidePackage", hidePackage ?: "").put("lastSync", lastSync).put("error", error ?: "")
        .put("window", window).put("hasOlder", hasOlder)
        .put("generation", generation ?: "").put("notify", notify).put("signature", signature)

    companion object {
        const val PREFIX = "mail:"
        const val DEFAULT_WINDOW = 40
        const val WINDOW_STEP = 40
        const val MAX_WINDOW = 400
        fun isMailPackage(pkg: String) = pkg.startsWith(PREFIX)

        fun fromJson(o: JSONObject) = MailAccount(
            id = o.getString("id"), type = MailType.valueOf(o.getString("type")), email = o.getString("email"),
            name = o.optString("name"),
            imapHost = o.optString("imapHost"), imapPort = o.optInt("imapPort", 993),
            imapSecurity = Security.valueOf(o.optString("imapSecurity", "SSL")),
            smtpHost = o.optString("smtpHost"), smtpPort = o.optInt("smtpPort", 465),
            smtpSecurity = Security.valueOf(o.optString("smtpSecurity", "SSL")),
            username = o.optString("username"), hidePackage = o.optString("hidePackage").ifBlank { null },
            lastSync = o.optLong("lastSync"), error = o.optString("error").ifBlank { null },
            window = o.optInt("window", DEFAULT_WINDOW), hasOlder = o.optBoolean("hasOlder", true),
            generation = o.optString("generation").ifBlank { null }, notify = o.optBoolean("notify", true),
            signature = o.optString("signature"),
        )

        /**
         * Server settings for well-known providers (from each provider's published IMAP/SMTP settings).
         * Anything else gets imap./smtp.<domain> as a starting guess that the user can edit.
         * Gmail, Yahoo and iCloud need an app password for IMAP. Outlook.com/Hotmail only allow OAuth, which is not supported here.
         */
        fun guess(email: String): MailAccount {
            val domain = email.substringAfter('@', "").lowercase()
            val (imap, smtp, smtpPort, smtpSec) = when (domain) {
                "gmail.com", "googlemail.com" -> Quad("imap.gmail.com", "smtp.gmail.com", 465, Security.SSL)
                "yahoo.com", "ymail.com" -> Quad("imap.mail.yahoo.com", "smtp.mail.yahoo.com", 465, Security.SSL)
                "icloud.com", "me.com", "mac.com" -> Quad("imap.mail.me.com", "smtp.mail.me.com", 587, Security.STARTTLS)
                "fastmail.com", "fastmail.fm" -> Quad("imap.fastmail.com", "smtp.fastmail.com", 465, Security.SSL)
                else -> Quad("imap.$domain", "smtp.$domain", 465, Security.SSL)
            }
            return MailAccount(type = MailType.IMAP, email = email, imapHost = imap, smtpHost = smtp, smtpPort = smtpPort, smtpSecurity = smtpSec)
        }
        /**
         * Outlook.com / Hotmail / Microsoft 365: IMAP and SMTP signed in with OAuth (XOAUTH2).
         * Personal accounts: outlook.office365.com:993 SSL and smtp-mail.outlook.com:587 STARTTLS (Microsoft support,
         * "POP, IMAP, and SMTP settings for Outlook.com", read 2026-11-06). Work/school (Microsoft 365) send through
         * smtp.office365.com:587 STARTTLS.
         */
        fun outlook(email: String, name: String = ""): MailAccount {
            val personal = email.substringAfter('@', "").lowercase() in PERSONAL_MICROSOFT
            return MailAccount(
                type = MailType.OUTLOOK, email = email, name = name,
                imapHost = "outlook.office365.com", imapPort = 993, imapSecurity = Security.SSL,
                smtpHost = if (personal) "smtp-mail.outlook.com" else "smtp.office365.com", smtpPort = 587, smtpSecurity = Security.STARTTLS,
            )
        }
        private val PERSONAL_MICROSOFT = setOf("outlook.com", "hotmail.com", "live.com", "msn.com")
        fun needsOAuth(email: String) = email.substringAfter('@', "").lowercase() in setOf("outlook.com", "hotmail.com", "live.com", "msn.com")
    }
}

private data class Quad(val a: String, val b: String, val c: Int, val d: Security)

/** Connected accounts, in SharedPreferences (no secrets). One shared instance for UI, sync worker and Hub. */
class MailAccounts private constructor(private val context: Context) {
    private val prefs = context.getSharedPreferences("mail_accounts", Context.MODE_PRIVATE)
    private val _accounts = MutableStateFlow(load())
    val accounts: StateFlow<List<MailAccount>> = _accounts.asStateFlow()

    fun get(id: String) = _accounts.value.firstOrNull { it.id == id }
    fun forHubPackage(pkg: String) = if (MailAccount.isMailPackage(pkg)) get(pkg.removePrefix(MailAccount.PREFIX)) else null

    @Synchronized fun save(account: MailAccount) {
        val list = _accounts.value.filterNot { it.id == account.id } + account
        persist(list)
    }

    @Synchronized fun update(id: String, change: (MailAccount) -> MailAccount) {
        persist(_accounts.value.map { if (it.id == id) change(it) else it })
    }

    @Synchronized fun remove(id: String) {
        SecretStore.delete(context, id)
        persist(_accounts.value.filterNot { it.id == id })
    }

    private fun persist(list: List<MailAccount>) {
        prefs.edit { putString("accounts", JSONArray(list.map { it.toJson() }).toString()) }
        _accounts.value = list
    }

    private fun load(): List<MailAccount> = runCatching {
        val array = JSONArray(prefs.getString("accounts", "[]"))
        (0 until array.length()).map { MailAccount.fromJson(array.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    companion object {
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile private var instance: MailAccounts? = null
        fun get(context: Context): MailAccounts = instance ?: synchronized(this) {
            instance ?: MailAccounts(context.applicationContext).also { instance = it }
        }
    }
}
