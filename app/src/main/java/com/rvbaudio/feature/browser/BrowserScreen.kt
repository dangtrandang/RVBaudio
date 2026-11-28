package com.rvbaudio.feature.browser

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.rvbaudio.core.network.HttpFetcher
import com.rvbaudio.core.network.WebViewFetcher
import com.rvbaudio.domain.model.FetchSource
import com.rvbaudio.domain.model.PageSnapshot
import com.rvbaudio.domain.service.ImportCoordinator
import com.rvbaudio.domain.service.ImportNovelResult
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    initialUrl: String,
    importCoordinator: ImportCoordinator,
    onBack: () -> Unit,
    onNovelImported: (novelId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val startUrl = remember(initialUrl) {
        initialUrl.trim().takeIf { it.isNotEmpty() }?.let {
            if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
        } ?: "https://www.google.com"
    }
    var addressText by remember { mutableStateOf(startUrl) }
    var currentUrl by remember { mutableStateOf(startUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var isImporting by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    OutlinedTextField(
                        value = addressText,
                        onValueChange = { addressText = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Đóng")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        val target = addressText.trim().let {
                            if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
                        }
                        webViewRef?.loadUrl(target)
                    }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Đi tới / Tải lại")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    val wv = webViewRef ?: return@ExtendedFloatingActionButton
                    if (isImporting) return@ExtendedFloatingActionButton
                    isImporting = true
                    wv.evaluateJavascript("document.documentElement.outerHTML") { rawResult ->
                        val html = WebViewFetcher.decodeJsString(rawResult)
                        val snapshot = PageSnapshot(
                            finalUrl = wv.url ?: currentUrl,
                            rawHtml = html,
                            capturedAt = System.currentTimeMillis(),
                            fetchSource = FetchSource.WEBVIEW,
                            pageTitle = wv.title,
                        )
                        scope.launch {
                            when (val res = importCoordinator.importFromSnapshot(snapshot)) {
                                is ImportNovelResult.Success -> {
                                    isImporting = false
                                    onNovelImported(res.novelId)
                                }
                                is ImportNovelResult.Failure -> {
                                    isImporting = false
                                    snackbarHostState.showSnackbar("Không thể nhập: ${res.reason}")
                                }
                            }
                        }
                    }
                },
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text(if (isImporting) "Đang nhập..." else "Thêm truyện") },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (progress in 1..99 || isImporting) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() }) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Trang trước")
                }
                IconButton(onClick = { if (webViewRef?.canGoForward() == true) webViewRef?.goForward() }) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Trang sau")
                }
                IconButton(onClick = { webViewRef?.reload() }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Tải lại")
                }
            }

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                factory = { context ->
                    WebView(context).apply {
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString = HttpFetcher.DEFAULT_USER_AGENT
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String) {
                                currentUrl = url
                                addressText = url
                                CookieManager.getInstance().flush()
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                        }
                        loadUrl(startUrl)
                        webViewRef = this
                    }
                },
            )
        }
    }
}
