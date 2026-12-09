package com.icaria.securesms.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.icaria.securesms.sms.Recipients
import com.icaria.securesms.ui.theme.SecureSmsTheme

/** Lo que pide el intent de entrada: abrir un hilo o redactar a un número. */
sealed interface Launch {
    data class Thread(val threadId: Long, val address: String) : Launch
    data class Compose(val address: String?, val body: String?) : Launch
}

class MainActivity : ComponentActivity() {

    private val launch = mutableStateOf<Launch?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) launch.value = parse(intent)
        setContent {
            SecureSmsTheme {
                AppRoot(launch = launch.value, onLaunchConsumed = { launch.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launch.value = parse(intent)
    }

    private fun parse(intent: Intent?): Launch? {
        intent ?: return null
        val threadId = intent.getLongExtra(EXTRA_THREAD_ID, -1L)
        if (threadId >= 0) return Launch.Thread(threadId, intent.getStringExtra(EXTRA_ADDRESS).orEmpty())
        return when (intent.action) {
            Intent.ACTION_SENDTO, Intent.ACTION_VIEW -> Launch.Compose(
                Recipients.fromUri(intent.data),
                intent.getStringExtra("sms_body") ?: Recipients.bodyFromUri(intent.data),
            )
            Intent.ACTION_SEND -> Launch.Compose(
                Recipients.fromUri(intent.data),
                intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.getStringExtra("sms_body"),
            )
            else -> null
        }
    }

    companion object {
        const val EXTRA_THREAD_ID = "thread_id"
        const val EXTRA_ADDRESS = "address"
    }
}
