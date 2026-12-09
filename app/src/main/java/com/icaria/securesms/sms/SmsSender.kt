package com.icaria.securesms.sms

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import com.icaria.securesms.R
import com.icaria.securesms.data.SmsRepository

object SmsSender {

    const val ACTION_SENT = "com.icaria.securesms.SMS_SENT"
    const val EXTRA_PART = "part"
    const val EXTRA_PARTS = "parts"

    /** Guarda el mensaje en la bandeja de salida y lo envía. Devuelve false si no se pudo ni guardar. */
    fun send(context: Context, address: String, body: String, subId: Int = -1): Boolean {
        val target = address.trim()
        if (target.isEmpty() || body.isEmpty()) return false
        val sub = if (subId >= 0) subId else defaultSubId(context)
        val uri = SmsRepository.insertOutgoing(context, target, body, sub) ?: return false
        return try {
            val manager = managerFor(context, sub)
            val parts = manager.divideMessage(body)
            val sentIntents = ArrayList<PendingIntent>(parts.size)
            parts.indices.forEach { i ->
                sentIntents += sentIntent(context, uri, i, parts.size)
            }
            if (parts.size == 1) {
                manager.sendTextMessage(target, null, parts[0], sentIntents[0], null)
            } else {
                manager.sendMultipartTextMessage(target, null, parts, sentIntents, null)
            }
            true
        } catch (e: Exception) {
            SmsRepository.setType(context, uri, Telephony.Sms.MESSAGE_TYPE_FAILED)
            false
        }
    }

    fun defaultSubId(context: Context): Int {
        val def = SmsManager.getDefaultSmsSubscriptionId()
        if (def != SubscriptionManager.INVALID_SUBSCRIPTION_ID) return def
        return activeSubIds(context).firstOrNull() ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }

    data class Sim(val subId: Int, val label: String)

    fun activeSims(context: Context): List<Sim> = runCatching {
        if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        val sm = context.getSystemService(SubscriptionManager::class.java)
        sm.activeSubscriptionInfoList.orEmpty().map {
            Sim(it.subscriptionId, context.getString(R.string.sim_label, it.simSlotIndex + 1, it.displayName))
        }
    }.getOrDefault(emptyList())

    private fun activeSubIds(context: Context): List<Int> = activeSims(context).map { it.subId }

    private fun managerFor(context: Context, subId: Int): SmsManager {
        val base = context.getSystemService(SmsManager::class.java)
        if (subId < 0) return base
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            base.createForSubscriptionId(subId)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getSmsManagerForSubscriptionId(subId)
        }
    }

    private fun sentIntent(context: Context, uri: Uri, part: Int, parts: Int): PendingIntent {
        val intent = Intent(context, SmsSentReceiver::class.java)
            .setAction(ACTION_SENT)
            .setData(uri)
            .putExtra(EXTRA_PART, part)
            .putExtra(EXTRA_PARTS, parts)
        // requestCode distinto por parte para que no se fusionen los PendingIntent.
        val code = (uri.lastPathSegment?.toIntOrNull() ?: 0) * 31 + part
        return PendingIntent.getBroadcast(
            context, code, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
