package io.github.nike442.despotifuck.engine

import android.annotation.SuppressLint
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream

/** host + path, max 90 chars, no query string (keeps tokens out of the log). */
internal fun shortUrl(url: String): String {
    val noQuery = url.substringBefore('?').substringAfter("://")
    return if (noQuery.length > 90) noQuery.take(90) + "…" else noQuery
}

/**
 * Makes the desktop disguise consistent: the user-agent string AND the client hints
 * (navigator.userAgentData / Sec-CH-UA-*) say "Chrome on Windows". Before, only the string did, while the
 * hints still said "Android, mobile" — the suspected reason Spotify rejected the login and the desktop player.
 */
object DesktopDisguise {
    private var original: androidx.webkit.UserAgentMetadata? = null

    fun apply(settings: android.webkit.WebSettings, on: Boolean, onLog: (String) -> Unit) {
        settings.userAgentString = if (on) SpotifyConfig.DESKTOP_UA else null
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
            onLog("diag: USER_AGENT_METADATA not supported — client hints still say Android")
            return
        }
        if (original == null) original = androidx.webkit.WebSettingsCompat.getUserAgentMetadata(settings)
        val metadata = if (on) desktopMetadata() else original!!
        androidx.webkit.WebSettingsCompat.setUserAgentMetadata(settings, metadata)
        onLog("diag: client hints now platform=${metadata.platform} mobile=${metadata.isMobile}")
    }

    private fun desktopMetadata(): androidx.webkit.UserAgentMetadata {
        fun brand(name: String, major: String, full: String) =
            androidx.webkit.UserAgentMetadata.BrandVersion.Builder()
                .setBrand(name).setMajorVersion(major).setFullVersion(full).build()
        return androidx.webkit.UserAgentMetadata.Builder()
            .setBrandVersionList(
                listOf(
                    brand("Google Chrome", SpotifyConfig.DESKTOP_CHROME_MAJOR, SpotifyConfig.DESKTOP_CHROME_FULL),
                    brand("Chromium", SpotifyConfig.DESKTOP_CHROME_MAJOR, SpotifyConfig.DESKTOP_CHROME_FULL),
                    brand("Not_A Brand", "24", "24.0.0.0"),
                )
            )
            .setFullVersion(SpotifyConfig.DESKTOP_CHROME_FULL)
            .setPlatform("Windows")
            .setPlatformVersion("15.0.0")
            .setArchitecture("x86")
            .setBitness(64)
            .setModel("")
            .setMobile(false)
            .setWow64(false)
            .build()
    }
}

object SpotifyWebViewFactory {
    private const val BRIDGE_NAME = "DSF"
    private const val ADAPTER_ASSET = "adapter.js"

    @SuppressLint("SetJavaScriptEnabled")
    fun create(
        context: MutableContextWrapper,
        filter: AdFilter,
        onMessage: (PageMessage) -> Unit,
        onBlocked: (String) -> Unit,
        onReply: (JavaScriptReplyProxy) -> Unit,
        onLog: (String) -> Unit,
        onRendererGone: () -> Unit,
    ): WebView {
        val webView = WebView(context)
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            // Mobile web player (the WebView's own user-agent): the desktop disguise breaks login and playback.
            useWideViewPort = true
            loadWithOverviewMode = true
        }
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }
        webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)

        WebViewCompat.getCurrentWebViewPackage(context)?.let {
            onLog("diag: WebView ${it.packageName} ${it.versionName}")
        } ?: onLog("diag: no WebView package found")

        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                onLog("diag: permission request ${request.resources.joinToString()}")
                if (PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID in request.resources) {
                    request.grant(arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID))
                } else {
                    request.deny()
                }
            }

            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                    onLog("diag: console error: ${message.message().take(200)} (${message.sourceId().takeLast(60)}:${message.lineNumber()})")
                }
                return true
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                onLog("diag: page started ${shortUrl(url)}")
            }

            override fun onPageFinished(view: WebView, url: String) {
                onLog("diag: page finished ${shortUrl(url)} (title='${view.title}', progress=${view.progress})")
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                val kind = if (request.isForMainFrame) "MAIN FRAME ERROR" else "resource error"
                onLog("diag: $kind ${error.errorCode} ${error.description} for ${shortUrl(request.url.toString())}")
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (request.isForMainFrame || response.statusCode >= 400) {
                    val kind = if (request.isForMainFrame) "MAIN FRAME HTTP" else "resource HTTP"
                    onLog("diag: $kind ${response.statusCode} for ${shortUrl(request.url.toString())}")
                }
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                onLog("diag: RENDERER GONE (crashed=${detail.didCrash()}) — rebuilding the web player")
                onRendererGone()
                return true
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val url = request.url.toString()
                if (!filter.shouldBlock(url)) return null
                onBlocked(url)
                return WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            }
        }

        val script = context.assets.open(ADAPTER_ASSET).bufferedReader().use { it.readText() }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(webView, BRIDGE_NAME, SpotifyConfig.ADAPTER_ORIGINS) { _, message, _, _, reply ->
                onReply(reply)
                message.data?.let { PageMessageParser.parse(it) }?.let(onMessage)
            }
        } else {
            onLog("WEB_MESSAGE_LISTENER not supported by this WebView")
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(webView, script, SpotifyConfig.ADAPTER_ORIGINS)
        } else {
            onLog("DOCUMENT_START_SCRIPT not supported by this WebView")
        }
        return webView
    }
}
