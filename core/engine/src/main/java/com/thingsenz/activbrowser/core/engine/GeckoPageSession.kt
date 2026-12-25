package com.thingsenz.activbrowser.core.engine

import android.Manifest
import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.URLUtil
import androidx.core.graphics.scale
import com.thingsenz.activbrowser.core.data.DownloadRequest
import com.thingsenz.activbrowser.core.data.EngineKind
import com.thingsenz.activbrowser.core.data.PageError
import com.thingsenz.activbrowser.core.data.PagePrompt
import com.thingsenz.activbrowser.core.data.PageStyle
import com.thingsenz.activbrowser.core.data.SiteFeature
import com.thingsenz.activbrowser.core.data.hostOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse
import kotlin.collections.toTypedArray
import kotlin.time.Duration.Companion.milliseconds

private val THUMBNAIL_SCALE = 0.4f

class GeckoPageSession (
    private val activity: Activity,
    val events: EngineEvents,
    private val engine: GeckoEngine,
    private val scope: CoroutineScope,
    incognito: Boolean,
    openedByPage: Boolean
): EngineSession {

    override val kind: EngineKind
        get() = EngineKind.GECKO

    private val session = GeckoSession(GeckoSessionSettings.Builder().usePrivateMode(incognito).build())
    private val geckoView by lazy { GeckoView(activity).also { it.setSession(session) } }
    override val view: View
        get() = geckoView

    var currentUrl = ""
        private set

    private var style = PageStyle(textScale = 100, forceDark = false, hideAds = false)
    private var page: WebExtension.Port? = null
    private var article: CompletableDeferred<String?>? = null

    private val connected = scope.launch(start = CoroutineStart.UNDISPATCHED) {
        val extension = engine.extension.await() ?: return@launch
        session.webExtensionController.setMessageDelegate(extension, PageConnection(), EXTENSION_CHANNEL)
    }

    init {
        session.navigationDelegate = Navigation()
        session.progressDelegate = Progress()
        session.contentDelegate = Content()
        session.promptDelegate = Prompts()
        session.permissionDelegate = Permissions()
        if (!openedByPage) session.open(engine.runtime)
        engine.sessions += this
    }

    override fun load(url: String) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            connected.join() // otherwise the first page would miss the companion
            if (session.isOpen) session.loadUri(url)
        }
    }

    override fun goBack() = session.goBack()

    override fun goForward() = session.goForward()

    override fun reload() = session.reload()

    override fun stop() = session.stop()

    override fun find(text: String, forward: Boolean) {
        val dir = if (forward) GeckoSession.FINDER_FIND_FORWARD else GeckoSession.FINDER_FIND_BACKWARDS
        session.finder.find(text, dir).accept { res ->
            if (res != null) events.onFindResult(res.current, res.total)
        }
    }

    override fun clearFind() = session.finder.clear()

    override fun setDesktopMode(on: Boolean) {
        session.settings.userAgentMode = if (on) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        session.settings.viewportMode = if (on) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        if (session.isOpen) session.reload()
    }

    override fun applyStyle(style: PageStyle) {
        this.style = style
        engine.runtime.settings.fontSizeFactor = style.textScale / 100f
        sendStyle()
    }

    private fun sendStyle() {
        page?.postMessage(
            JSONObject().put("type","style").put("forceDark", style.forceDark).put("hideAds", style.hideAds)
        )
    }

    override fun exitFullScreen() = session.exitFullScreen()

    override fun setActive(active: Boolean) = session.setActive(active)

    override suspend fun readArticle(): String? {
        val port = page ?: return null
        val answer = CompletableDeferred<String?>()
        article = answer
        port.postMessage(JSONObject().put("type","article"))
        return withTimeoutOrNull(5_000.milliseconds) {answer.await()}
    }

    override suspend fun screenshot(): Bitmap? {
        return runCatching {
            val full = geckoView.capturePixels().await() ?: return null
            full.scale((full.width*THUMBNAIL_SCALE).toInt(), (full.height*THUMBNAIL_SCALE).toInt())
        }.getOrNull()
    }

    override fun close() {
        engine.sessions -= this
        connected.cancel()
        (geckoView.parent as? ViewGroup)?.removeView(geckoView)
        geckoView.releaseSession()
        session.close()
    }

    //talk to content.js
    private inner class PageConnection: WebExtension.MessageDelegate, WebExtension.PortDelegate {
        override fun onConnect(p0: WebExtension.Port) {
            p0.setDelegate(this)
            page = p0
            sendStyle()
        }

        override fun onPortMessage(p0: Any, p1: WebExtension.Port) {
            val json = p0 as? JSONObject ?: return
            if (json.optString("type")=="article")
                    article?.complete(if (json.isNull("json")) null else json.optString("json"))
        }

        override fun onDisconnect(p0: WebExtension.Port) {
            if (page == p0)
                page = null
        }
    }

    private inner class Navigation: GeckoSession.NavigationDelegate {

        override fun onLocationChange(
            p0: GeckoSession,
            p1: String?,
            p2: List<GeckoSession.PermissionDelegate.ContentPermission?>,
            p3: Boolean
        ) {
            if (p1 == null || p1 == "about:blank") return
            currentUrl = p1
            events.onUrl(p1)
        }

        private var back = false
        private var forward = false

        override fun onCanGoBack(p0: GeckoSession, p1: Boolean) {
            back = p1
            events.onNavigationState(back,forward)
        }

        override fun onCanGoForward(p0: GeckoSession, p1: Boolean) {
            forward = p1
            events.onNavigationState(back,forward)
        }

        override fun onLoadRequest(
            p0: GeckoSession,
            p1: GeckoSession.NavigationDelegate.LoadRequest
        ): GeckoResult<AllowOrDeny?>? {
            return if (events.onNavigate(p1.uri)) GeckoResult.deny() else GeckoResult.allow()
        }

        override fun onNewSession(p0: GeckoSession, p1: String): GeckoResult<GeckoSession?>? =
            (events.onNewWindow() as? GeckoPageSession)?.let { GeckoResult.fromValue(it.session) }

        override fun onLoadError(
            p0: GeckoSession,
            p1: String?,
            p2: WebRequestError
        ): GeckoResult<String?>? {
            events.onError(PageError(p1 ?: currentUrl, describe(p2)))
            return null
        }

        private fun describe(error: WebRequestError) = when(error.category) {
            WebRequestError.ERROR_CATEGORY_SECURITY -> "The site's security certificate is not valid."
            WebRequestError.ERROR_CATEGORY_SAFEBROWSING -> "This site is reported as dangerous."
            WebRequestError.ERROR_CATEGORY_URI -> "The address was not found."
            WebRequestError.ERROR_CATEGORY_NETWORK -> "The site could not be reached."
            else -> "Something went wrong (code ${error.code})."
        }

    }

    private inner class Progress: GeckoSession.ProgressDelegate {
        override fun onPageStart(p0: GeckoSession, p1: String) = events.onLoading(true)
        override fun onPageStop(p0: GeckoSession, p1: Boolean) = events.onLoading(false)
        override fun onProgressChange(p0: GeckoSession, p1: Int) = events.onProgress(p1)
    }

    private inner class Content : GeckoSession.ContentDelegate {

        override fun onTitleChange(p0: GeckoSession, p1: String?) = events.onTitle(p1.orEmpty())

        override fun onFullScreen(p0: GeckoSession, p1: Boolean) = events.onFullscreen(p1, null)

        override fun onCloseRequest(p0: GeckoSession) = events.onCloseWindow()

        override fun onCrash(p0: GeckoSession) = events.onCrash()

        override fun onKill(p0: GeckoSession) = events.onCrash()

        override fun onContextMenu(
            p0: GeckoSession,
            p1: Int,
            p2: Int,
            p3: GeckoSession.ContentDelegate.ContextElement
        ) {
            val isImage = p3.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE
            if (p3.linkUri != null || isImage)
                    events.onLongPress(p3.linkUri, p3.srcUri.takeIf { isImage })
        }

        override fun onExternalResponse(p0: GeckoSession, p1: WebResponse) {
            fun header(name: String) = p1.headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
            val mimeType = header("content-type")?.substringBefore(';')
            val name = URLUtil.guessFileName(p1.uri, header("content-disposition"), mimeType)
            events.onDownload(DownloadRequest(p1.uri, name, mimeType, body = p1.body))
        }

    }

    /** GeckoView draws no dialogs at all, not even for <select>, so we must handle each kind. */
    private inner class Prompts: GeckoSession.PromptDelegate {

        private fun ask(
            prompt: GeckoSession.PromptDelegate.BasePrompt,
            create: (onAnswer: (PagePrompt.Answer?) -> Unit) -> PagePrompt,
            confirm: (PagePrompt.Answer) -> GeckoSession.PromptDelegate.PromptResponse,
            cancel: () -> GeckoSession.PromptDelegate.PromptResponse = {prompt.dismiss()}
        ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
            val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
            events.onPrompt(create { ans ->
                if (!prompt.isComplete) res.complete(if (ans == null) cancel() else confirm(ans))
            })
            return res
        }

        private val title get() = "${hostOf(currentUrl) ?: "This page"} says"

        override fun onAlertPrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.AlertPrompt) = ask(
            prompt, { PagePrompt(title, prompt.message.orEmpty(), canCancel = false, onAnswer = it) },
            confirm = { prompt.dismiss() },
        )

        override fun onButtonPrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.ButtonPrompt) = ask(
            prompt, { PagePrompt(title, prompt.message.orEmpty(), onAnswer = it) },
            confirm = { prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE) },
            cancel = { prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE) },
        )

        override fun onTextPrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.TextPrompt) = ask(
            prompt, { PagePrompt(title, prompt.message.orEmpty(), input = prompt.defaultValue.orEmpty(), onAnswer = it) },
            confirm = { prompt.confirm(it.text) },
        )

        override fun onBeforeUnloadPrompt(
            session: GeckoSession, prompt: GeckoSession.PromptDelegate.BeforeUnloadPrompt,
        ) = ask(
            prompt, { PagePrompt("Leave this page?", "Changes you made may not be saved.", onAnswer = it) },
            confirm = { prompt.confirm(AllowOrDeny.ALLOW) },
            cancel = { prompt.confirm(AllowOrDeny.DENY) },
        )

        override fun onRepostConfirmPrompt(
            session: GeckoSession, prompt: GeckoSession.PromptDelegate.RepostConfirmPrompt,
        ) = ask(
            prompt, { PagePrompt("Send the form again?", "This may repeat a purchase or a post.", onAnswer = it) },
            confirm = { prompt.confirm(AllowOrDeny.ALLOW) },
            cancel = { prompt.confirm(AllowOrDeny.DENY) },
        )

        override fun onAuthPrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.AuthPrompt): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
            val onlyPassword = prompt.authOptions.flags and GeckoSession.PromptDelegate.AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD != 0
            return ask(
                prompt,
                {
                    PagePrompt(
                        "Sign in to ${hostOf(prompt.authOptions.uri) ?: "this site"}", prompt.message.orEmpty(),
                        input = if (onlyPassword) null else "", asksPassword = true, onAnswer = it,
                    )
                },
                confirm = { if (onlyPassword) prompt.confirm(it.password) else prompt.confirm(it.text, it.password) },
            )
        }


        override fun onChoicePrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.ChoicePrompt): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
            // <optgroup> nests choices; show them as one flat list with the group name disabled.
            fun flatten(items: Array<GeckoSession.PromptDelegate.ChoicePrompt.Choice>): List<PagePrompt.Choice> = items.flatMap { item ->
                val children = item.items
                listOf(PagePrompt.Choice(item.id, item.label, item.selected, !item.disabled && children == null)) +
                        (children?.let(::flatten) ?: emptyList())
            }
            val multiple = prompt.type == GeckoSession.PromptDelegate.ChoicePrompt.Type.MULTIPLE
            return ask(
                prompt,
                {
                    PagePrompt(
                        prompt.title ?: "Choose", prompt.message.orEmpty(),
                        choices = flatten(prompt.choices), multipleChoice = multiple, onAnswer = it,
                    )
                },
                confirm = {
                    if (multiple) prompt.confirm(it.choiceIds.toTypedArray()) else prompt.confirm(it.choiceIds.first())
                },
            )
        }

        // ponytail: typed text instead of real date and colour pickers. Swap in Material's
        // DatePicker and TimePicker if you use many sites with such fields.
        override fun onDateTimePrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.DateTimePrompt): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
            val format = when (prompt.type) {
                GeckoSession.PromptDelegate.DateTimePrompt.Type.DATE -> "YYYY-MM-DD"
                GeckoSession.PromptDelegate.DateTimePrompt.Type.MONTH -> "YYYY-MM"
                GeckoSession.PromptDelegate.DateTimePrompt.Type.WEEK -> "YYYY-W##"
                GeckoSession.PromptDelegate.DateTimePrompt.Type.TIME -> "HH:MM"
                else -> "YYYY-MM-DDTHH:MM"
            }
            return ask(
                prompt, { PagePrompt("Enter a date or time", format, input = prompt.defaultValue.orEmpty(), onAnswer = it) },
                confirm = { prompt.confirm(it.text.trim()) },
            )
        }

        override fun onColorPrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.ColorPrompt) = ask(
            prompt, { PagePrompt("Enter a colour", "#RRGGBB", input = prompt.defaultValue ?: "#000000", onAnswer = it) },
            confirm = { prompt.confirm(it.text.trim()) },
        )

        override fun onFilePrompt(session: GeckoSession, prompt: GeckoSession.PromptDelegate.FilePrompt): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
            val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
            val multiple = prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE
            events.onChooseFiles(prompt.mimeTypes?.filter { '/' in it }.orEmpty(), multiple) { files: List<Uri> ->
                result.complete(
                    if (files.isEmpty()) prompt.dismiss() else prompt.confirm(activity, files.toTypedArray())
                )
            }
            return result
        }
    }


    private inner class Permissions : GeckoSession.PermissionDelegate {

        override fun onAndroidPermissionsRequest(
            session: GeckoSession, permissions: Array<out String>?, callback: GeckoSession.PermissionDelegate.Callback,
        ) {
            val features = permissions.orEmpty().mapNotNull {
                when (it) {
                    Manifest.permission.CAMERA -> SiteFeature.CAMERA
                    Manifest.permission.RECORD_AUDIO -> SiteFeature.MICROPHONE
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION -> SiteFeature.LOCATION
                    else -> null
                }
            }.toSet()
            val host = hostOf(currentUrl)
            if (features.isEmpty() || host == null) return callback.reject()
            events.onPermission(host, features) { if (it) callback.grant() else callback.reject() }
        }

        override fun onContentPermissionRequest(
            session: GeckoSession, permission: GeckoSession.PermissionDelegate.ContentPermission,
        ): GeckoResult<Int>? {
            val host = hostOf(permission.uri)
            return when (permission.permission) {
                GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> {
                    if (host == null) return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                    val result = GeckoResult<Int>()
                    events.onPermission(host, setOf(SiteFeature.LOCATION)) {
                        result.complete(if (it) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                    }
                    result
                }
                // Silent videos may start by themselves; everything else is refused.
                GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE ->
                    GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                else -> GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
            }
        }

        override fun onMediaPermissionRequest(
            session: GeckoSession, uri: String,
            video: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
            audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
            callback: GeckoSession.PermissionDelegate.MediaCallback,
        ) {
            val camera = video?.firstOrNull()
            val microphone = audio?.firstOrNull()
            val features = setOfNotNull(
                SiteFeature.CAMERA.takeIf { camera != null }, SiteFeature.MICROPHONE.takeIf { microphone != null },
            )
            val host = hostOf(uri)
            if (features.isEmpty() || host == null) return callback.reject()
            events.onPermission(host, features) { if (it) callback.grant(camera, microphone) else callback.reject() }
        }
    }

}