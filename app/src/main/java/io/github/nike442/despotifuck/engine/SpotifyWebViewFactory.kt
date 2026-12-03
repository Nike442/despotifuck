package io.github.nike442.despotifuck.engine

import android.annotation.SuppressLint
import android.content.MutableContextWrapper
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream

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
    ): WebView {
        val webView = WebView(context)
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            userAgentString = SpotifyConfig.DESKTOP_UA
            useWideViewPort = true
            loadWithOverviewMode = true
        }
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }
        webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)

        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                if (PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID in request.resources) {
                    request.grant(arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID))
                } else {
                    request.deny()
                }
            }
        }

        webView.webViewClient = object : WebViewClient() {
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
