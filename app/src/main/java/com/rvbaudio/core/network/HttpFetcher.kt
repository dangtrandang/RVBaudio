package com.rvbaudio.core.network

import android.webkit.CookieManager
import com.rvbaudio.domain.model.FetchSource
import com.rvbaudio.domain.model.PageSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class HttpFetcher(
    private val client: OkHttpClient = defaultClient(),
) {
    suspend fun fetch(url: String, headers: Map<String, String> = emptyMap()): PageSnapshot =
        withContext(Dispatchers.IO) {
            val requestBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", DEFAULT_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "vi-VN,vi;q=0.9,en-US;q=0.8,en;q=0.7")

            // Bridge WebView cookies so authenticated/Cloudflare-passed sessions work via HTTP too
            runCatching { CookieManager.getInstance().getCookie(url) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { requestBuilder.header("Cookie", it) }

            headers.forEach { (k, v) -> requestBuilder.header(k, v) }

            val call = client.newCall(requestBuilder.build())
            val response = call.awaitResponse()
            response.use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful && body.isBlank()) {
                    throw IOException("HTTP ${res.code} fetching $url")
                }
                PageSnapshot(
                    finalUrl = res.request.url.toString(),
                    rawHtml = body,
                    capturedAt = System.currentTimeMillis(),
                    fetchSource = FetchSource.HTTP,
                    httpStatusCode = res.code,
                )
            }
        }

    suspend fun fetchBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", DEFAULT_USER_AGENT)
                .build()
            client.newCall(request).awaitResponse().use { res ->
                if (res.isSuccessful) res.body?.bytes() else null
            }
        }.getOrNull()
    }

    private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) cont.resume(response) else response.close()
                }
            },
        )
    }

    companion object {
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
