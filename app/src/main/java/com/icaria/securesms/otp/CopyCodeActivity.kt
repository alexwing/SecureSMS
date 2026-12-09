package com.icaria.securesms.otp

import android.app.Activity
import android.app.NotificationManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import com.icaria.securesms.R
import com.icaria.securesms.data.SmsRepository

/**
 * Se abre al pulsar "Copiar código" en la notificación. Es una actividad (no un receiver) porque
 * Android solo garantiza el acceso al portapapeles a la app que está en primer plano.
 */
class CopyCodeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val code = intent.getStringExtra(EXTRA_CODE)
        val threadId = intent.getLongExtra(EXTRA_THREAD_ID, -1L)
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
        if (!code.isNullOrEmpty()) {
            Clipboard.copyCode(this, code)
            // Android 13+ ya muestra su propio aviso al copiar.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(this, getString(R.string.code_copied, code), Toast.LENGTH_SHORT).show()
            }
        }
        getSystemService(NotificationManager::class.java).cancel(notificationId)
        if (threadId >= 0) {
            Thread { runCatching { SmsRepository.markThreadRead(applicationContext, threadId) } }.start()
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_CODE = "code"
        const val EXTRA_THREAD_ID = "thread_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
    }
}
