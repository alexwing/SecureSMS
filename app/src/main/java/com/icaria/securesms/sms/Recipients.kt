package com.icaria.securesms.sms

import android.net.Uri

object Recipients {
    /** Destinatario de una URI sms:, smsto:, mms: o mmsto: (el primero si hay varios). */
    fun fromUri(uri: Uri?): String? {
        if (uri == null) return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme !in setOf("sms", "smsto", "mms", "mmsto")) return null
        val raw = Uri.decode(uri.schemeSpecificPart.orEmpty())
            .substringBefore('?')
            .split(',', ';')
            .firstOrNull()
            ?.trim()
        return raw?.takeIf { it.isNotEmpty() }
    }

    /** Texto prellenado: ?body= en la URI o el extra sms_body. */
    fun bodyFromUri(uri: Uri?): String? {
        val ssp = uri?.schemeSpecificPart ?: return null
        val query = ssp.substringAfter('?', "")
        if (query.isEmpty()) return null
        return query.split('&')
            .map { it.split('=', limit = 2) }
            .firstOrNull { it.size == 2 && it[0].equals("body", ignoreCase = true) }
            ?.let { Uri.decode(it[1]) }
    }
}
