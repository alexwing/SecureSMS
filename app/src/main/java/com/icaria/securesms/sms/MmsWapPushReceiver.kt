package com.icaria.securesms.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.icaria.securesms.notify.Notifier

/**
 * Requisito del rol de SMS. SecureSMS no descarga MMS: es un formato que abre contenido remoto
 * (imágenes, vídeo, vCards) y ha sido vía de ataques sin interacción. Solo se avisa de que llegó uno.
 */
class MmsWapPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Notifier.showMmsIgnored(context)
    }
}
