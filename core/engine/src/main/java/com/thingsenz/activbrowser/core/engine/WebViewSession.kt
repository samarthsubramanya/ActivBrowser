package com.thingsenz.activbrowser.core.engine

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import com.thingsenz.activbrowser.core.adblock.AdBlocker
import com.thingsenz.activbrowser.core.data.DownloadRequest
import com.thingsenz.activbrowser.core.data.EngineKind
import com.thingsenz.activbrowser.core.data.PageStyle

private const val SCREENSHOT_SCALE = 0.4f

@SuppressLint("SetJavaScriptEnabled")
class WebViewSession(
    context: Context,
    private val events: EngineEvents,
    private val adBlocker: AdBlocker,
    /** Separate storage for incognito tabs; null uses the normal one. */
    profile: String?
): EngineSession {

    override val kind: EngineKind
        get() = EngineKind.WEBVIEW

    @SuppressLint("RequiresFeature")
    private val webView = WebView(context).also { it ->
        profile?.let { p -> WebViewCompat.setProfile(it,p) }
    }

    override val view: View
        get() = webView

    private val mobileUserAgent: String = webView.settings.userAgentString
    private var style: PageStyle = PageStyle(100, forceDark = false, hideAds = false)
    private var findText: String = ""
    private var hideCustomView: WebChromeClient.CustomViewCallback? = null

    //Written and read from WebView's network threads
    @Volatile private var pageUrl: String? = null

    private val cookies: CookieManager

    init {
        cookies = if (profile != null) WebViewCompat.getProfile(webView).cookieManager else CookieManager.getInstance()
        cookies.setAcceptThirdPartyCookies(webView,false)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            allowFileAccess = false
            allowContentAccess = false
        }
        webView.webViewClient = Client()
        webView.webChromeClient = Chrome()
        webView.setFindListener { current, total, done ->
            if (done)
                events.onFindResult(if(total==0) 0 else current+1, total)
        }
        webView.setDownloadListener { url, userAgent, disposition, mimeType, _ ->
            val name = URLUtil.guessFileName(url,disposition,mimeType)
            events.onDownload(DownloadRequest(url,name,userAgent,cookies.getCookie(url)))
        }
        webView.setOnLongClickListener { onLongClick() }
    }


}