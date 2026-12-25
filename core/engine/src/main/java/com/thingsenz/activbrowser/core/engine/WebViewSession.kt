package com.thingsenz.activbrowser.core.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.graphics.createBitmap
import androidx.webkit.WebViewCompat
import com.thingsenz.activbrowser.core.adblock.AdBlocker
import com.thingsenz.activbrowser.core.data.DownloadRequest
import com.thingsenz.activbrowser.core.data.EngineKind
import com.thingsenz.activbrowser.core.data.PageError
import com.thingsenz.activbrowser.core.data.PagePrompt
import com.thingsenz.activbrowser.core.data.PageStyle
import com.thingsenz.activbrowser.core.data.SiteFeature
import com.thingsenz.activbrowser.core.data.hostOf
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import kotlin.coroutines.resume
import androidx.core.net.toUri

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

    override fun load(url: String) {
        webView.loadUrl(url)
    }

    override fun goBack() {
        webView.goBack()
    }

    override fun goForward() = webView.goForward()

    override fun reload() = webView.reload()

    override fun stop() = webView.stopLoading()

    override fun find(text: String, forward: Boolean) {
        if (text == findText) webView.findNext(forward)
        else webView.findAllAsync(text)
        findText = text
    }

    override fun clearFind() {
        findText = ""
        webView.clearMatches()
    }

    override fun setDesktopMode(on: Boolean) {
        webView.settings.userAgentString =
            if (!on) mobileUserAgent
        else mobileUserAgent
                .replace(Regex("""\(Linux; Android[^)]*\)"""),"(X11; Linux x86_64)")
                .replace("Mobile "," ")
        webView.reload()
    }

    override fun applyStyle(style: PageStyle) {
        this.style = style
        webView.settings.textZoom = style.textScale
        injectStyle()
    }

    private fun injectStyle() {
        val json = JSONObject().put("forceDark",style.forceDark).put("hideAds",style.hideAds)
        webView.evaluateJavascript("(function(){ ${asset("page.js")}; activApply($json); })()",null)
    }

    override fun setActive(active: Boolean) = if (active) webView.onResume() else webView.onPause()

    override fun exitFullScreen() {
        hideCustomView?.onCustomViewHidden()
        hideCustomView = null
    }

    override suspend fun readArticle(): String? = suspendCancellableCoroutine { waiting ->
        val script = "(function(){ ${asset("Readability.js")}; ${asset("page.js")}; return activArticle(); })()"
        webView.evaluateJavascript(script) {res ->
            waiting.resume(JSONTokener(res).nextValue() as? String)
        }
    }

    override suspend fun screenshot(): Bitmap? {
        if (webView.width == 0 || webView.height == 0) return null
        val bitmap = createBitmap(
            (webView.width*SCREENSHOT_SCALE).toInt(), (webView.height*SCREENSHOT_SCALE).toInt()
        )
        val canvas = Canvas(bitmap)
        canvas.scale(SCREENSHOT_SCALE,SCREENSHOT_SCALE)
        canvas.translate(-webView.scrollX.toFloat(),-webView.scrollY.toFloat())
        webView.draw(canvas)
        return bitmap
    }

    override fun close() {
        (webView as? ViewGroup)?.removeView(webView)
        webView.stopLoading()
        webView.destroy()
    }

    private val assets = context.assets
    private val assetCache = mutableMapOf<String, String>()
    private fun asset(name: String) = assetCache.getOrPut(name) {
        assets.open("companion/$name").bufferedReader().use {
            it.readText()
        }
    }

    private fun onLongClick(): Boolean {
        val type = webView.hitTestResult.type
        val isLinkOrImage = type == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                type == WebView.HitTestResult.IMAGE_TYPE ||
                type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
        if (!isLinkOrImage)
            return false //let webview handle text selection
        val handler = Handler(Looper.getMainLooper()) {msg ->
            events.onLongPress(msg.data.getString("url"),msg.data.getString("src"))
            true
        }
        webView.requestFocusNodeHref(handler.obtainMessage())
        return true
    }

    private inner class Client: WebViewClient() {
        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest
        ): Boolean {
            return request.isForMainFrame && events.onNavigate(request.url.toString())
        }

        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest
        ): WebResourceResponse? {
            val url = request.url.toString()
            if (request.isForMainFrame) {
                pageUrl = url
                return null
            }
            if (!adBlocker.shouldBlock(url, hostOf(pageUrl))) return null
            view.post { events.onBlocked(1) }
            return WebResourceResponse("text/plain","utf-8", ByteArrayInputStream(ByteArray(0)))
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            events.onUrl(url)
            events.onLoading(true)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            events.onUrl(url)
            events.onNavigationState(view.canGoBack(),view.canGoForward())
        }

        override fun onPageCommitVisible(view: WebView, url: String?) {
            injectStyle()
            events.onLoading(false)
            events.onNavigationState(view.canGoBack(),view.canGoForward())
        }

        override fun onPageFinished(view: WebView, url: String) {
            injectStyle()
            events.onLoading(false)
            events.onNavigationState(view.canGoBack(),view.canGoForward())
        }

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError
        ) {
            if (request.isForMainFrame) {
                events.onError(PageError(request.url.toString(), error.description.toString()))
            }
        }

        override fun onReceivedSslError(
            view: WebView,
            handler: SslErrorHandler,
            error: SslError
        ) {
            handler.cancel()
            if (error.url == pageUrl)
                events.onError(PageError(error.url,"The site's security certificate is invalid."))
        }

        override fun onReceivedHttpAuthRequest(
            view: WebView,
            handler: HttpAuthHandler,
            host: String,
            realm: String
        ) {
            events.onPrompt(PagePrompt("Sign in to $host", realm, input = "", asksPassword = true) {
                if (it == null) handler.cancel()
                else handler.proceed(it.text, it.password)
            })
        }

        override fun onRenderProcessGone(
            view: WebView?,
            detail: RenderProcessGoneDetail?
        ): Boolean {
            events.onCrash()
            return true // true = handled; otherwise Android kills the whole app
        }
    }

    private inner class Chrome: WebChromeClient() {

        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            events.onProgress(newProgress)
        }

        override fun onReceivedTitle(view: WebView, title: String) {
            events.onTitle(title)
        }

        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message
        ): Boolean {
            if (!isUserGesture) return false //popup blocker
            val session = events.onNewWindow() as? WebViewSession ?: return false
            (resultMsg.obj as WebView.WebViewTransport).webView = session.webView
            resultMsg.sendToTarget()
            return true
        }

        override fun onCloseWindow(window: WebView?) {
            events.onCloseWindow()
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            hideCustomView = callback
            events.onFullscreen(true, view)
        }

        override fun onHideCustomView() {
            hideCustomView = null
            events.onFullscreen(false, null)
        }

        override fun onJsAlert(
            view: WebView,
            url: String,
            message: String,
            result: JsResult
        ): Boolean {
            events.onPrompt(PagePrompt(
                pageTitle(url),message, canCancel = false
            ) {result.confirm()})
            return true
        }

        override fun onJsConfirm(
            view: WebView,
            url: String,
            message: String,
            result: JsResult
        ): Boolean {
            events.onPrompt(
                PagePrompt(
                    pageTitle(url), message
                ) {if (it==null) result.cancel() else result.confirm()}
            )
            return true
        }

        override fun onJsPrompt(
            view: WebView,
            url: String,
            message: String,
            defaultValue: String,
            result: JsPromptResult
        ): Boolean {
            events.onPrompt(PagePrompt(
                pageTitle(url), message, input = defaultValue.orEmpty()
            ) {
                if (it == null) result.cancel() else result.confirm(it.text)
            })
            return true
        }

        private fun pageTitle(url: String) = "${hostOf(url) ?: "This page"} says"

        override fun onPermissionRequest(request: PermissionRequest) {
            val wanted = request.resources.mapNotNull {
                when(it) {
                    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> it to SiteFeature.CAMERA
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> it to SiteFeature.MICROPHONE
                    else -> null
                }
            }

            val host = request.origin.host
            if (wanted.isEmpty() || host == null) return request.deny()
            events.onPermission(host, wanted.map { it.second }.toSet()) {
                allowed -> if (allowed) request.grant(wanted.map { it.first }.toTypedArray()) else request.deny()
            }
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String,
            callback: GeolocationPermissions.Callback
        ) {
            val host = hostOf(origin) ?: origin.toUri().host
            if (host == null) return callback.invoke(origin, false,false)
            events.onPermission(host, setOf(SiteFeature.LOCATION)) {callback.invoke(origin,it,false)}
        }

        override fun onShowFileChooser(
            webView: WebView,
            filePathCallback: ValueCallback<Array<out Uri>>,
            fileChooserParams: FileChooserParams
        ): Boolean {
            val multiple = fileChooserParams.mode == FileChooserParams.MODE_OPEN_MULTIPLE
            events.onChooseFiles(fileChooserParams.acceptTypes.filter { '/' in it }, multiple) {
                filePathCallback.onReceiveValue(it.toTypedArray().ifEmpty { null })
            }

            return true
        }

    }


}