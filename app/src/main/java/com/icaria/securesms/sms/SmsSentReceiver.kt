package com.icaria.securesms.sms

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.icaria.securesms.data.SmsRepository
import com.icaria.securesms.notify.Notifier

/** Pasa un SMS de la bandeja de salida a enviado o fallido según el resultado de la radio. */
class SmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val uri = intent.data ?: return
        val part = intent.getIntExtra(SmsSender.EXTRA_PART, 0)
        val parts = intent.getIntExtra(SmsSender.EXTRA_PARTS, 1)
        val current = SmsRepository.message(context, uri) ?: return
        if (resultCode != Activity.RESULT_OK) {
            SmsRepository.setType(context, uri, Telephony.Sms.MESSAGE_TYPE_FAILED, resultCode)
            Notifier.showSendFailed(context, current.address, current.threadId)
            return
        }
        // Con varias partes solo se da por enviado al confirmar la última, y nunca si otra falló.
        if (part == parts - 1 && !current.failed) {
            SmsRepository.setType(context, uri, Telephony.Sms.MESSAGE_TYPE_SENT)
        }
    }
}
