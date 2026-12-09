package com.icaria.securesms.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.icaria.securesms.R
import com.icaria.securesms.data.Contacts
import com.icaria.securesms.otp.CopyCodeActivity
import com.icaria.securesms.ui.MainActivity

object Notifier {
    private const val CH_MESSAGES = "messages"
    private const val CH_CODES = "codes"
    private const val CH_STATUS = "status"
    private const val MMS_ID = 1

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_MESSAGES, context.getString(R.string.channel_messages), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = context.getString(R.string.channel_messages_desc)
                    lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                },
                NotificationChannel(CH_CODES, context.getString(R.string.channel_codes), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = context.getString(R.string.channel_codes_desc)
                    lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                },
                NotificationChannel(CH_STATUS, context.getString(R.string.channel_status), NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }

    fun notificationIdFor(threadId: Long): Int = (threadId xor (threadId ushr 32)).toInt() + 1000

    fun showIncoming(context: Context, threadId: Long, address: String, body: String, code: String?) {
        if (!canNotify(context)) return
        val id = notificationIdFor(threadId)
        val sender = Contacts.displayName(context, address)
        val open = openThreadIntent(context, threadId, address, id)
        val markRead = PendingIntent.getBroadcast(
            context, id,
            Intent(context, NotificationActionReceiver::class.java)
                .setAction(NotificationActionReceiver.ACTION_MARK_READ)
                .putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
                .putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // En la pantalla de bloqueo solo se ve "Mensaje nuevo", nunca el texto ni el código.
        val public = NotificationCompat.Builder(context, if (code != null) CH_CODES else CH_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle(context.getString(R.string.notif_hidden))
            .build()

        val builder = NotificationCompat.Builder(context, if (code != null) CH_CODES else CH_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle(if (code != null) context.getString(R.string.notif_code_title, code) + " · " + sender else sender)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)

        if (code != null) {
            val copy = PendingIntent.getActivity(
                context, id,
                Intent(context, CopyCodeActivity::class.java)
                    .putExtra(CopyCodeActivity.EXTRA_CODE, code)
                    .putExtra(CopyCodeActivity.EXTRA_THREAD_ID, threadId)
                    .putExtra(CopyCodeActivity.EXTRA_NOTIFICATION_ID, id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, context.getString(R.string.notif_copy_code), copy)
            // Los códigos caducan: la notificación se retira sola a los 15 minutos.
            builder.setTimeoutAfter(15 * 60 * 1000L)
        }
        builder.addAction(0, context.getString(R.string.notif_mark_read), markRead)

        notify(context, id, builder.build())
    }

    fun showMmsIgnored(context: Context) {
        if (!canNotify(context)) return
        val n = NotificationCompat.Builder(context, CH_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle(context.getString(R.string.notif_mms_title))
            .setContentText(context.getString(R.string.notif_mms_text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.notif_mms_text)))
            .setAutoCancel(true)
            .build()
        notify(context, MMS_ID, n)
    }

    fun showSendFailed(context: Context, address: String, threadId: Long) {
        if (!canNotify(context)) return
        val id = notificationIdFor(threadId) + 500_000
        val n = NotificationCompat.Builder(context, CH_STATUS)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setContentTitle(context.getString(R.string.notif_send_failed, Contacts.displayName(context, address)))
            .setContentIntent(openThreadIntent(context, threadId, address, id))
            .setAutoCancel(true)
            .build()
        notify(context, id, n)
    }

    fun cancelThread(context: Context, threadId: Long) {
        NotificationManagerCompat.from(context).cancel(notificationIdFor(threadId))
    }

    private fun openThreadIntent(context: Context, threadId: Long, address: String, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context, requestCode,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_THREAD_ID, threadId)
                .putExtra(MainActivity.EXTRA_ADDRESS, address)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    // En Android 10-12 no existe POST_NOTIFICATIONS: vale con que estén activadas.
    private fun canNotify(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    @Suppress("MissingPermission")
    private fun notify(context: Context, id: Int, n: Notification) {
        NotificationManagerCompat.from(context).notify(id, n)
    }
}
