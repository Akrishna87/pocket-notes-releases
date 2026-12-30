package app.pocketnotes.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.view.View
import android.view.WindowManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import app.pocketnotes.data.encryptedAddress
import app.pocketnotes.data.siteNameOf
import java.net.URISyntaxException

/** A video that a page shows on the whole screen, and how to tell the page that it no longer does. */
private class FullScreenVideo(val view: View, val onHidden: WebChromeClient.CustomViewCallback)

/**
 * Shows web pages as they are. Nothing is added to a page or taken out of it: YouTube's terms and Google Play's
 * rules for WebView depend on that. Sound stops when the app leaves the screen, which YouTube also asks for.
 */
@Composable
fun BrowserScreen(address: String, onClose: () -> Unit, onOpenElsewhere: (String) -> Unit) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    /** The page on screen, which is where to go on after Android has stopped the app in the background. */
    var page by rememberSaveable { mutableStateOf(encryptedAddress(address)) }
    var title by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var failed by remember { mutableStateOf(false) }
    /** An address without a valid certificate. The page before it is still there, under the message. */
    var unsafe by remember { mutableStateOf<String?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var video by remember { mutableStateOf<FullScreenVideo?>(null) }

    val web = remember {
        createWebView(
            context,
            object : WebViewClient() {
                private var upgraded: String? = null
                private var requested = page

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url.toString()
                    when (request.url.scheme?.lowercase()) {
                        "https", "about" -> {
                            if (request.isForMainFrame) requested = url
                            return false
                        }
                        "http" -> {
                            // A site that sends its encrypted address back to the plain one would go round forever.
                            if (!request.isForMainFrame || url == upgraded) return false
                            upgraded = url
                            requested = encryptedAddress(url)
                            view.loadUrl(requested)
                        }
                        // Only for a tap, so that a page cannot open apps by itself.
                        else -> if (request.hasGesture()) openApp(context, request.url)?.let(view::loadUrl)
                    }
                    return true
                }

                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    failed = false
                    unsafe = null
                    title = null
                    page = url
                }

                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                    page = url
                    canGoBack = view.canGoBack()
                }

                /** Going back to a page doesn't always report its title again. */
                override fun onPageFinished(view: WebView, url: String) {
                    title = view.title
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (!request.isForMainFrame) return
                    failed = true
                    page = request.url.toString()
                }

                override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                    handler.cancel()
                    if (error.url == requested) unsafe = error.url
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    onClose()
                    return true
                }
            },
            object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    progress = newProgress / 100f
                }

                override fun onReceivedTitle(view: WebView, newTitle: String) {
                    title = newTitle
                }

                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    video = FullScreenVideo(view, callback)
                }

                override fun onHideCustomView() {
                    video = null
                }
            },
        ).apply {
            // Files, such as a PDF, go to an app that can open them.
            setDownloadListener { url, _, _, _, _ ->
                onOpenElsewhere(url)
                if (copyBackForwardList().size == 0) onClose()
            }
            loadUrl(page)
        }
    }
    DisposableEffect(web) { onDispose { web.destroy() } }
    LifecycleStartEffect(web) {
        web.onResume()
        onStopOrDispose { web.onPause() }
    }

    BackHandler(canGoBack || (unsafe != null && web.url != null)) { if (unsafe != null) unsafe = null else web.goBack() }
    StatusBarIcons()
    Box(Modifier.fillMaxSize().background(colors.sheet)) {
        Column(Modifier.statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(Icons.Close, "Close", onClose, fill = Color.Transparent, ink = colors.ink)
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    val site = siteNameOf(unsafe ?: page)
                    title?.takeIf { it.isNotBlank() && !failed && unsafe == null }?.let { Text(it, style = Type.section, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Text(site, style = Type.meta, color = colors.sub, maxLines = 1, overflow = TextOverflow.StartEllipsis)
                }
                RoundIconButton(Icons.OpenElsewhere, "Open in another app", { onOpenElsewhere(unsafe ?: page) }, fill = Color.Transparent, ink = colors.ink)
            }
            Box(Modifier.fillMaxWidth().height(3.dp)) {
                HorizontalDivider(Modifier.align(Alignment.BottomStart), color = colors.line)
                if (progress < 1f) Box(Modifier.fillMaxWidth(progress).height(3.dp).background(colors.accent))
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AndroidView({ web }, Modifier.fillMaxSize().clipToBounds())
                if (failed || unsafe != null) {
                    Column(Modifier.fillMaxSize().background(colors.background), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (unsafe != null) EmptyState("This page isn't safe to open", "The site couldn't prove that it is the real one.")
                        else EmptyState("This page didn't open", "Check your internet connection and try again, or open it in another app.")
                        BigButton("Try again", { web.loadUrl(unsafe ?: page) })
                    }
                }
            }
        }
        video?.let { shown ->
            // Shorts are tall. Every other video is easier to watch sideways.
            FullScreen(shown, sideways = "/shorts/" !in page, onLeave = { shown.onHidden.onCustomViewHidden() })
        }
    }
}

@SuppressLint("SetJavaScriptEnabled") // Most sites, YouTube included, show nothing without it. No page can reach the app itself.
private fun createWebView(context: Context, pages: WebViewClient, chrome: WebChromeClient) = WebView(context).apply {
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.builtInZoomControls = true
    settings.displayZoomControls = false
    webViewClient = pages
    webChromeClient = chrome
}

@Composable
private fun FullScreen(video: FullScreenVideo, sideways: Boolean, onLeave: () -> Unit) {
    val activity = LocalActivity.current
    BackHandler(onBack = onLeave)
    DisposableEffect(video) {
        val window = activity?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (sideways) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            bars?.show(WindowInsetsCompat.Type.systemBars())
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    AndroidView({ video.view }, Modifier.fillMaxSize().background(Color.Black))
}

/**
 * Opens what a tapped link such as mailto: or intent: asks for. Returns the web page to show instead, if the link
 * names one and the app it wants is missing.
 */
private fun openApp(context: Context, link: Uri): String? {
    val intent = appIntent(link) ?: return null
    val instead = intent.getStringExtra("browser_fallback_url")?.takeIf { it.toUri().scheme?.lowercase() in setOf("http", "https") }
    return try {
        context.startActivity(intent)
        null
    } catch (_: ActivityNotFoundException) {
        instead?.let(::encryptedAddress)
    } catch (_: SecurityException) {
        null
    }
}

private val notForApps = setOf("file", "content", "javascript", "data", "blob")

/** What a link in a page asks other apps for, or null when a page may not ask that or the link is broken. */
internal fun appIntent(link: Uri): Intent? {
    val intent = try {
        Intent.parseUri(link.toString(), Intent.URI_INTENT_SCHEME)
    } catch (_: URISyntaxException) {
        return null
    } catch (_: IllegalArgumentException) {
        return null // A number in it that isn't one.
    }
    // An intent: link can hide another address, and Android stops an app that passes on a file: one.
    if (intent.scheme?.lowercase() in notForApps) return null
    // A page may only open what other apps offer to every web page.
    intent.addCategory(Intent.CATEGORY_BROWSABLE)
    intent.component = null
    intent.selector = null
    intent.flags = 0
    return intent
}
