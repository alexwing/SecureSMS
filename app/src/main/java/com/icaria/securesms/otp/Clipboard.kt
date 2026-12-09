package com.icaria.securesms.otp

import com.icaria.securesms.R
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle

object Clipboard {
    /** Copia marcando el contenido como sensible: Android 13+ no lo muestra en la vista previa. */
    fun copyCode(context: Context, code: String) = copy(context, context.getString(R.string.clip_label_code), code, sensitive = true)

    fun copy(context: Context, label: String, text: String, sensitive: Boolean = false) {
        val clip = ClipData.newPlainText(label, text)
        if (sensitive) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }
}
