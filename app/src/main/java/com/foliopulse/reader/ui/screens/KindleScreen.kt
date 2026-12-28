package com.foliopulse.reader.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.foliopulse.reader.data.model.AmazonRegion
import com.foliopulse.reader.ui.MainViewModel

private const val KINDLE_PACKAGE = "com.amazon.kindle"
private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun KindleScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val settings by viewModel.readerSettings.collectAsState()

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var showRegionMenu by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var loadedRegionUrl by remember { mutableStateOf(settings.amazonRegion.cloudReaderUrl) }

    val kindleInstalled = remember(context) { isKindleAppInstalled(context) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Kindle Cloud", style = MaterialTheme.typography.titleLarge)
                        Text(
                            settings.amazonRegion.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    // Region Picker
                    Box {
                        IconButton(onClick = { showRegionMenu = true }) {
                            Icon(Icons.Default.Public, contentDescription = "Amazon Region")
                        }
                        DropdownMenu(
                            expanded = showRegionMenu,
                            onDismissRequest = { showRegionMenu = false }
                        ) {
                            AmazonRegion.entries.forEach { region ->
                                DropdownMenuItem(
                                    text = { Text(region.label) },
                                    onClick = {
                                        showRegionMenu = false
                                        viewModel.setAmazonRegion(region)
                                        loadedRegionUrl = region.cloudReaderUrl
                                        webViewRef?.loadUrl(region.cloudReaderUrl)
                                    }
                                )
                            }
                        }
                    }

                    // Desktop UA toggle
                    IconButton(
                        onClick = {
                            val next = !settings.kindleDesktopMode
                            viewModel.setKindleDesktopMode(next)
                            webViewRef?.let { wv ->
                                wv.settings.userAgentString = if (next) DESKTOP_USER_AGENT else WebSettings.getDefaultUserAgent(context)
                                wv.settings.useWideViewPort = next
                                wv.settings.loadWithOverviewMode = next
                                wv.reload()
                            }
                            viewModel.postMessage(if (next) "Desktop view enabled" else "Mobile view enabled")
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Computer,
                            contentDescription = "Toggle Desktop Mode",
                            tint = if (settings.kindleDesktopMode) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // Reading Tint cycle (None -> Sepia -> Dim)
                    IconButton(
                        onClick = {
                            val nextTint = when (settings.kindleTintMode) {
                                "NONE" -> "SEPIA"
                                "SEPIA" -> "DIM"
                                else -> "NONE"
                            }
                            viewModel.setKindleTintMode(nextTint)
                            viewModel.postMessage(
                                when (nextTint) {
                                    "SEPIA" -> "Warm Sepia reading filter ON"
                                    "DIM" -> "Night Dim reading filter ON"
                                    else -> "Reading filter OFF"
                                }
                            )
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Brightness4,
                            contentDescription = "Reading Filter",
                            tint = if (settings.kindleTintMode != "NONE") MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    IconButton(onClick = { showInfoDialog = true }) {
                        Icon(Icons.Default.Info, contentDescription = "Kindle Info")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Compact navigation + Kindle App handoff bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { webViewRef?.goBack() },
                            enabled = canGoBack
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        IconButton(
                            onClick = { webViewRef?.goForward() },
                            enabled = canGoForward
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward")
                        }
                        IconButton(onClick = { webViewRef?.reload() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reload")
                        }
                        IconButton(onClick = { webViewRef?.loadUrl(settings.amazonRegion.cloudReaderUrl) }) {
                            Icon(Icons.Default.Home, contentDescription = "Kindle Library Home")
                        }
                    }

                    FilledTonalButton(
                        onClick = { openKindleAndroidApp(context, kindleInstalled) }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        Text(if (kindleInstalled) "Kindle App" else "Get Kindle App")
                    }
                }
            }

            if (loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                )
            }

            // Embedded Kindle Cloud Reader WebView + optional eye-comfort tint
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(this, true)

                            this.settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                setSupportZoom(true)
                                if (settings.kindleDesktopMode) {
                                    userAgentString = DESKTOP_USER_AGENT
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val host = request?.url?.host?.lowercase().orEmpty()
                                    // Keep Amazon / Kindle auth and reader redirects inside WebView
                                    if (host.contains("amazon.") || host.contains("amazonaws.") || host.contains("a2z.com")) {
                                        return false
                                    }
                                    return false
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    canGoBack = view?.canGoBack() == true
                                    canGoForward = view?.canGoForward() == true
                                    CookieManager.getInstance().flush()
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                }
                            }

                            webViewRef = this
                            loadUrl(loadedRegionUrl)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Non-interactive eye-comfort overlay tint (passes all touch gestures through)
                when (settings.kindleTintMode) {
                    "SEPIA" -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x28D4A359))
                    )
                    "DIM" -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x55000000))
                    )
                }
            }
        }
    }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text("About Amazon Kindle Access") },
            text = {
                Text(
                    "Amazon Kindle books are DRM-protected and do not expose a third-party download API.\n\n" +
                        "FolioPulse lets you read your Kindle library legitimately via Amazon's official Kindle Cloud Reader right inside this tab (with persistent login cookies, regional Amazon domains, and Sepia/Dim night filters), or jump directly to the official Kindle Android app.\n\n" +
                        "Tip: If Kindle Cloud Reader shows a mobile banner, tap the Desktop icon in the top bar to switch to Tablet/Desktop mode."
                )
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) {
                    Text("Got it")
                }
            }
        )
    }
}

private fun isKindleAppInstalled(context: Context): Boolean {
    return runCatching {
        context.packageManager.getLaunchIntentForPackage(KINDLE_PACKAGE) != null
    }.getOrDefault(false)
}

private fun openKindleAndroidApp(context: Context, isInstalled: Boolean) {
    val intent = if (isInstalled) {
        context.packageManager.getLaunchIntentForPackage(KINDLE_PACKAGE)
    } else {
        Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$KINDLE_PACKAGE"))
    }
    intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (intent != null) {
        runCatching { context.startActivity(intent) }
    }
}
