package com.icaria.securesms.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.icaria.securesms.data.SmsRepository
import kotlin.concurrent.thread

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_MARK_READ) return
        val threadId = intent.getLongExtra(EXTRA_THREAD_ID, -1L)
        NotificationManagerCompat.from(context).cancel(intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0))
        if (threadId < 0) return
        val pending = goAsync()
        val app = context.applicationContext
        thread {
            try {
                SmsRepository.markThreadRead(app, threadId)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_MARK_READ = "com.icaria.securesms.MARK_READ"
        const val EXTRA_THREAD_ID = "thread_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
    }
}
