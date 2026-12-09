package com.icaria.securesms.data

import com.icaria.securesms.R
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import java.util.concurrent.ConcurrentHashMap

/** Nombre de contacto para un número. Sin permiso de contactos devuelve null y se muestra el número. */
object Contacts {
    private val cache = ConcurrentHashMap<String, String>()
    private const val NONE = "\u0000"

    fun nameFor(context: Context, address: String): String? {
        if (address.isBlank()) return null
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        cache[address]?.let { return it.takeIf { n -> n != NONE } }
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address),
        )
        val name = runCatching {
            context.contentResolver.query(
                uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null,
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
        cache[address] = name ?: NONE
        return name
    }

    fun displayName(context: Context, address: String): String =
        nameFor(context, address) ?: address.ifBlank { context.getString(R.string.unknown_contact) }

    fun clearCache() = cache.clear()

    data class PhoneEntry(val name: String, val number: String, val label: String)

    /** Contactos con teléfono cuyo nombre o número contiene [query]. Vacío sin permiso. */
    fun search(context: Context, query: String, limit: Int = 30): List<PhoneEntry> {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        val q = query.trim()
        val uri = if (q.isEmpty()) {
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        } else {
            Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(q))
        }
        val out = ArrayList<PhoneEntry>()
        val seen = HashSet<String>()
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.TYPE,
                    ContactsContract.CommonDataKinds.Phone.LABEL,
                ),
                null, null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE LOCALIZED ASC",
            )?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    val number = c.getString(1) ?: continue
                    if (!seen.add(number.filter { it.isDigit() || it == '+' })) continue
                    val label = ContactsContract.CommonDataKinds.Phone
                        .getTypeLabel(context.resources, c.getInt(2), c.getString(3)).toString()
                    out += PhoneEntry(c.getString(0).orEmpty(), number, label)
                }
            }
        }
        return out
    }

    /** Número del teléfono elegido en el selector del sistema (URI de CommonDataKinds.Phone). */
    fun numberFromPickerUri(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(
            uri, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null,
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()
}
