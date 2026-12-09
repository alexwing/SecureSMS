package com.icaria.securesms

import android.app.Application
import android.webkit.WebView
import com.icaria.securesms.notify.Notifier

class SecureSmsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val process = getProcessName()
        if (process.endsWith(":sandbox")) {
            // Lo que dejara la sesión anterior del visor se borra antes de iniciar WebView,
            // por si el proceso murió sin pasar por onDestroy.
            wipeSandboxData()
            // El visor de enlaces guarda caché y estado de WebView aparte del proceso principal.
            WebView.setDataDirectorySuffix("sandbox")
            return
        }
        Notifier.createChannels(this)
    }

    private fun wipeSandboxData() {
        listOfNotNull(dataDir, cacheDir).forEach { root ->
            root.listFiles()?.filter { it.name.contains("webview", ignoreCase = true) && it.name.contains("sandbox") }
                ?.forEach { it.deleteRecursively() }
        }
    }
}
