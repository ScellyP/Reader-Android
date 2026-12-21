package com.scell.novelreader.redesign.data

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader

/**
 * Reads the old WebView app's localStorage (reading progress, bookmarks, hidden chapters, recent colours) by
 * loading assets/legacy-export.html in a hidden WebView on the same origin the old reader page uses.
 * The page can only answer through [LegacyExport.onData]; it has no network and no other bridge.
 */
class LegacyExporter(private val context: Context, private val host: String = "appassets.androidplatform.net") {

    private var webView: WebView? = null

    /** Calls [onDump] once, on the main thread, with the JSON text of every `novelReader_*` key (or "{}"). */
    @SuppressLint("SetJavaScriptEnabled")
    fun export(onDump: (String) -> Unit) {
        val loader = WebViewAssetLoader.Builder()
            .setDomain(host)
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
        val view = WebView(context)
        webView = view
        var done = false
        fun finish(json: String) {
            if (done) return
            done = true
            view.post { onDump(json); view.destroy(); webView = null }
        }
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        view.settings.allowFileAccess = false
        view.settings.allowContentAccess = false
        view.addJavascriptInterface(Bridge(::finish), "LegacyExport")
        view.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, request: WebResourceRequest): WebResourceResponse? {
                val u = request.url
                if (u.scheme != "https" || u.host != host || request.method != "GET") return WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), null)
                return loader.shouldInterceptRequest(u) ?: WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), null)
            }
            override fun onReceivedError(v: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                if (request.isForMainFrame) finish("{}")
            }
        }
        view.loadUrl("https://$host/assets/legacy-export.html")
        // Never wait forever.
        view.postDelayed({ finish("{}") }, 8000)
    }

    /** The only thing the export page can call. (A named public class: WebView finds @JavascriptInterface methods by reflection.) */
    class Bridge(private val finish: (String) -> Unit) {
        @JavascriptInterface
        fun onData(json: String) { finish(json) }
    }
}
