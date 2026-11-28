package com.rvbaudio.core.network

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.rvbaudio.domain.model.FetchSource
import com.rvbaudio.domain.model.PageSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Headless Android WebView fetcher for JS-rendered pages.
 * Shares CookieManager with the integrated Browser screen.
 */
class WebViewFetcher(
    private val appContext: Context,
) {
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun fetch(url: String, timeoutMs: Long = 25_000L): PageSnapshot =
        withTimeout(timeoutMs) {
            withContext(Dispatchers.Main.immediate) {
                suspendCancellableCoroutine { cont ->
                    val webView = WebView(appContext)
                    var finished = false

                    fun cleanup() {
                        webView.stopLoading()
                        webView.destroy()
                    }

                    cont.invokeOnCancellation {
                        if (!finished) {
                            finished = true
                            cleanup()
                        }
                    }

                    webView.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        loadsImagesAutomatically = false
                        blockNetworkImage = true
                        userAgentString = HttpFetcher.DEFAULT_USER_AGENT
                    }

                    webView.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, loadedUrl: String) {
                            if (finished) return
                            view.evaluateJavascript("document.documentElement.outerHTML") { rawResult ->
                                if (finished) return@evaluateJavascript
                                finished = true
                                val html = decodeJsString(rawResult)
                                val title = view.title
                                cleanup()
                                if (cont.isActive) {
                                    cont.resume(
                                        PageSnapshot(
                                            finalUrl = loadedUrl,
                                            rawHtml = html,
                                            capturedAt = System.currentTimeMillis(),
                                            fetchSource = FetchSource.WEBVIEW,
                                            pageTitle = title,
                                        ),
                                    )
                                }
                            }
                        }

                        override fun onReceivedError(
                            view: WebView,
                            request: WebResourceRequest,
                            error: WebResourceError,
                        ) {
                            if (request.isForMainFrame && !finished) {
                                finished = true
                                cleanup()
                                if (cont.isActive) {
                                    cont.resumeWithException(
                                        IllegalStateException("WebView error ${error.errorCode}: ${error.description}"),
                                    )
                                }
                            }
                        }
                    }

                    webView.loadUrl(url)
                }
            }
        }

    companion object {
        fun decodeJsString(jsResult: String?): String {
            if (jsResult.isNullOrBlank() || jsResult == "null") return ""
            return runCatching {
                Json.decodeFromString<String>(jsResult)
            }.getOrElse { jsResult.trim('"') }
        }
    }
}
