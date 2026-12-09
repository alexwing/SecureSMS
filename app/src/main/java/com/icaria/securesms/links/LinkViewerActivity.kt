package com.icaria.securesms.links

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedDispatcher
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.icaria.securesms.R
import com.icaria.securesms.data.Prefs
import com.icaria.securesms.otp.Clipboard
import java.io.ByteArrayInputStream

/**
 * Visor de enlaces aislado. Corre en el proceso ":sandbox" con su propio directorio de WebView y:
 * sin JavaScript, sin cookies ni almacenamiento, sin acceso a ficheros ni a content://, sin
 * descargas, sin ventanas emergentes, sin contenido mixto, y solo navega por http(s).
 * Al cerrarse borra caché, historial y cualquier dato que haya quedado.
 */
class LinkViewerActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var addressBar: TextView
    private lateinit var progress: ProgressBar

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL)
        val scheme = url?.let { Uri.parse(it).scheme?.lowercase() }
        if (url == null || (scheme != "http" && scheme != "https")) {
            finish()
            return
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val density = resources.displayMetrics.density
        val pad = (12 * density).toInt()

        addressBar = TextView(this).apply {
            textSize = 13f
            maxLines = 2
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val copy = Button(this).apply {
            text = getString(R.string.copy)
            setOnClickListener {
                Clipboard.copy(this@LinkViewerActivity, getString(R.string.clip_label_link), web.url ?: url)
                Toast.makeText(this@LinkViewerActivity, R.string.link_copied, Toast.LENGTH_SHORT).show()
            }
        }
        val close = Button(this).apply {
            text = getString(R.string.close)
            setOnClickListener { finish() }
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#283593"))
            setPadding(pad, pad / 2, pad / 2, pad / 2)
            addView(addressBar)
            addView(copy)
            addView(close)
        }
        val notice = TextView(this).apply {
            text = getString(R.string.viewer_notice)
            textSize = 12f
            setTextColor(Color.parseColor("#3E2723"))
            setBackgroundColor(Color.parseColor("#FFE082"))
            setPadding(pad, pad / 2, pad, pad / 2)
        }
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (3 * density).toInt())
        }
        web = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        lockDown(web)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#283593"))
            addView(bar)
            addView(notice)
            addView(progress)
            addView(web)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(top = sys.top, bottom = sys.bottom)
            insets
        }
        setContentView(root)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Con enableOnBackInvokedCallback, onBackPressed ya no se llama en Android 13+.
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {
                if (web.canGoBack()) web.goBack() else finish()
            }
        }
        showAddress(url)
        web.loadUrl(url)
    }

    private fun lockDown(view: WebView) {
        CookieManager.getInstance().apply {
            setAcceptCookie(false)
            setAcceptThirdPartyCookies(view, false)
            removeAllCookies(null)
        }
        view.settings.apply {
            javaScriptEnabled = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            domStorageEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            setGeolocationEnabled(false)
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_NO_CACHE
            safeBrowsingEnabled = true
            saveFormData()
            blockNetworkImage = !Prefs.sandboxLoadImages(this@LinkViewerActivity)
            loadsImagesAutomatically = true
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            // Agente genérico: no revela que la visita viene de esta app.
            userAgentString = userAgentString.replace(Regex("; wv\\)"), ")")
        }
        view.isLongClickable = true
        view.setDownloadListener { _, _, _, _, _ ->
            Toast.makeText(this, R.string.viewer_download_blocked, Toast.LENGTH_SHORT).show()
        }
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                val s = request.url.scheme?.lowercase()
                if (s == "http" || s == "https") return false
                // intent:, market:, tel:, sms:, file:, content:, javascript:, data:… nunca se abren.
                Toast.makeText(this@LinkViewerActivity, getString(R.string.viewer_scheme_blocked, s), Toast.LENGTH_SHORT).show()
                return true
            }

            override fun shouldInterceptRequest(v: WebView, request: WebResourceRequest): WebResourceResponse? {
                val s = request.url.scheme?.lowercase()
                if (s == "http" || s == "https") return null
                return WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            }

            override fun onPageStarted(v: WebView, url: String, favicon: Bitmap?) {
                showAddress(url)
                progress.visibility = View.VISIBLE
            }

            override fun onPageFinished(v: WebView, url: String) {
                showAddress(url)
                progress.visibility = View.GONE
            }

            @SuppressLint("WebViewClientOnReceivedSslError")
            override fun onReceivedSslError(v: WebView, handler: SslErrorHandler, error: SslError) {
                // Nunca se acepta un certificado inválido.
                handler.cancel()
                Toast.makeText(this@LinkViewerActivity, R.string.viewer_ssl_blocked, Toast.LENGTH_LONG).show()
            }
        }
        view.webChromeClient = object : android.webkit.WebChromeClient() {
            override fun onProgressChanged(v: WebView, newProgress: Int) {
                progress.progress = newProgress
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun WebSettings.saveFormData() {
        saveFormData = false
    }

    private fun showAddress(url: String) {
        val report = LinkSafety.analyze(url)
        addressBar.text = if (report != null) {
            val lock = if (report.https) "🔒 " else "⚠ http · "
            lock + report.unicodeHost + if (report.unicodeHost != report.asciiHost) "  (${report.asciiHost})" else ""
        } else {
            url
        }
    }

    // Solo para Android 10-12; en 13+ manda el OnBackInvokedCallback registrado en onCreate.
    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::web.isInitialized) {
            web.stopLoading()
            web.clearHistory()
            web.clearCache(true)
            web.clearFormData()
            web.destroy()
        }
        WebStorage.getInstance().deleteAllData()
        CookieManager.getInstance().removeAllCookies(null)
        super.onDestroy()
        if (isFinishing) {
            // Proceso dedicado: al cerrar el visor se termina y no deja nada en memoria.
            android.os.Process.killProcess(android.os.Process.myPid())
        }
    }

    companion object {
        const val EXTRA_URL = "url"
    }
}
