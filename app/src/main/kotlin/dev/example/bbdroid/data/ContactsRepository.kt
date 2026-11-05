package dev.example.bbdroid.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.Contacts
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ContactEntry(val id: Long, val lookupKey: String, val name: String, val photoUri: String?) {
    val lookupUri: Uri get() = Contacts.getLookupUri(id, lookupKey)
}

/** Contacts for Search. Needs READ_CONTACTS; without it Search shows an "Allow contacts" row instead. */
class ContactsRepository(private val context: Context) {

    fun hasAccess(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    suspend fun search(query: String, limit: Int = 8): List<ContactEntry> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty() || !hasAccess()) return@withContext emptyList()
        val uri = Uri.withAppendedPath(Contacts.CONTENT_FILTER_URI, Uri.encode(q))
        val projection = arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.PHOTO_THUMBNAIL_URI)
        try {
            context.contentResolver.query(uri, projection, null, null, Contacts.DISPLAY_NAME_PRIMARY)?.use { c ->
                buildList {
                    while (c.moveToNext() && size < limit) {
                        val name = c.getString(2) ?: continue
                        add(ContactEntry(c.getLong(0), c.getString(1), name, c.getString(3)))
                    }
                }
            } ?: emptyList()
        } catch (e: Exception) { // SecurityException if revoked mid-query, provider quirks
            Log.w("BBDroid", "Contact search failed", e)
            emptyList()
        }
    }

    fun viewIntent(contact: ContactEntry) = Intent(Intent.ACTION_VIEW, contact.lookupUri)
}
