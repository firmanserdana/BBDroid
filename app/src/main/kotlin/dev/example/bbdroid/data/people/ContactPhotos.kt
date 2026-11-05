package dev.example.bbdroid.data.people

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.example.bbdroid.data.hub.HubItem
import dev.example.bbdroid.data.mail.MailAccount
import dev.example.bbdroid.data.mail.MailMeta
import dev.example.bbdroid.domain.HubKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Contact photos for Hub rows (BB10 showed the person, not the app). Matched by the mail sender's address, or for
 * messages by phone number / display name. Needs READ_CONTACTS (already asked for contact search); without it, or
 * without a match, rows keep the app icon. Results, including "no photo", are cached by sender.
 */
object ContactPhotos {
    private object None
    private val cache = LruCache<String, Any>(200)

    fun canRead(context: Context) =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    suspend fun photo(context: Context, item: HubItem): ImageBitmap? {
        if (!canRead(context)) return null
        val mail = MailAccount.isMailPackage(item.packageName)
        // Only people: mail senders and messaging apps (not "Settings" or "Build server").
        if (!mail && item.kind != HubKind.MESSAGES.name) return null
        val who = if (mail) MailMeta.decode(item.meta)?.fromAddress?.lowercase().orEmpty() else item.title
        if (who.isBlank()) return null
        cache.get(who)?.let { return it as? ImageBitmap }
        val found = withContext(Dispatchers.IO) {
            runCatching { contactId(context, who, mail)?.let { load(context, it) } }.getOrNull()
        }
        cache.put(who, found ?: None)
        return found
    }

    private fun contactId(context: Context, who: String, mail: Boolean): Long? {
        val resolver = context.contentResolver
        val uri: Uri; val column: String
        when {
            mail -> { uri = Uri.withAppendedPath(ContactsContract.CommonDataKinds.Email.CONTENT_LOOKUP_URI, Uri.encode(who)); column = ContactsContract.CommonDataKinds.Email.CONTACT_ID }
            who.count { it.isDigit() } >= 5 && who.all { it.isDigit() || it in "+-() ." } ->
                { uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(who)); column = ContactsContract.PhoneLookup.CONTACT_ID }
            else -> {
                return resolver.query(
                    ContactsContract.Contacts.CONTENT_URI, arrayOf(ContactsContract.Contacts._ID),
                    "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} = ?", arrayOf(who), null,
                )?.use { if (it.moveToFirst()) it.getLong(0) else null }
            }
        }
        return resolver.query(uri, arrayOf(column), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else null }
    }

    private fun load(context: Context, contactId: Long): ImageBitmap? {
        val contact = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
        return ContactsContract.Contacts.openContactPhotoInputStream(context.contentResolver, contact, false)
            ?.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
    }
}
