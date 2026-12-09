package com.icaria.securesms.data

import android.content.Context
import androidx.core.content.edit

object Prefs {
    private const val FILE = "settings"
    private const val AUTO_COPY = "auto_copy_codes"
    private const val LOAD_IMAGES = "sandbox_load_images"

    private fun sp(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Copiar el código al portapapeles en cuanto llega el SMS, sin tocar nada. */
    fun autoCopyCodes(context: Context): Boolean = sp(context).getBoolean(AUTO_COPY, false)
    fun setAutoCopyCodes(context: Context, value: Boolean) = sp(context).edit { putBoolean(AUTO_COPY, value) }

    /** El visor de enlaces carga imágenes (pueden servir de píxel de rastreo). */
    fun sandboxLoadImages(context: Context): Boolean = sp(context).getBoolean(LOAD_IMAGES, false)
    fun setSandboxLoadImages(context: Context, value: Boolean) = sp(context).edit { putBoolean(LOAD_IMAGES, value) }
}
