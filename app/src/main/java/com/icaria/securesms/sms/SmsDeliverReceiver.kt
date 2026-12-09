package com.icaria.securesms.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SubscriptionManager
import android.util.Log
import com.icaria.securesms.data.Prefs
import com.icaria.securesms.data.SmsRepository
import com.icaria.securesms.notify.Notifier
import com.icaria.securesms.otp.Clipboard
import com.icaria.securesms.otp.OtpExtractor
import kotlin.concurrent.thread

/**
 * Entrada de todos los SMS. Solo la app por defecto recibe SMS_DELIVER, y es responsable de
 * guardarlos: primero se guarda, después se notifica. Las apps que leen el código por su cuenta
 * (SMS Retriever de Play Services, SMS_RECEIVED, tokens de app) siguen recibiéndolo del sistema.
 */
class SmsDeliverReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (parts.isEmpty()) return
        val subId = intent.getIntExtra(
            SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
            intent.getIntExtra("subscription", -1),
        )
        val pending = goAsync()
        val app = context.applicationContext
        thread(name = "sms-deliver") {
            try {
                // Un intent puede traer las partes de un SMS largo, o varios SMS de remitentes distintos.
                parts.filterNotNull()
                    .groupBy { it.displayOriginatingAddress.orEmpty() }
                    .forEach { (address, msgs) ->
                        val body = msgs.joinToString("") { it.displayMessageBody.orEmpty() }
                        val first = msgs.first()
                        handle(app, address, body, first.timestampMillis, subId, first.serviceCenterAddress, first.protocolIdentifier)
                    }
            } catch (e: Exception) {
                Log.e(TAG, "Fallo al procesar SMS", e)
            } finally {
                pending.finish()
            }
        }
    }

    private fun handle(
        context: Context,
        address: String,
        body: String,
        sentAt: Long,
        subId: Int,
        serviceCenter: String?,
        protocol: Int,
    ) {
        val uri = runCatching {
            SmsRepository.insertIncoming(context, address, body, sentAt, subId, serviceCenter, protocol)
        }.onFailure { Log.e(TAG, "El proveedor rechazó el SMS", it) }.getOrNull()

        val threadId = uri?.let { SmsRepository.message(context, it)?.threadId }
            ?: runCatching { SmsRepository.threadIdFor(context, address) }.getOrDefault(-1L)

        val code = OtpExtractor.extract(body)
        if (code != null && Prefs.autoCopyCodes(context)) {
            Clipboard.copyCode(context, code)
        }
        // Si no se pudo guardar se notifica igual: el texto no debe perderse sin que lo veas.
        Notifier.showIncoming(context, threadId, address, body, code)
    }

    private companion object {
        const val TAG = "SmsDeliver"
    }
}
