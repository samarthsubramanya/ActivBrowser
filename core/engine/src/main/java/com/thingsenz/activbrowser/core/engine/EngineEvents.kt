package com.thingsenz.activbrowser.core.engine

import android.net.Uri
import android.view.View
import com.thingsenz.activbrowser.core.data.DownloadRequest
import com.thingsenz.activbrowser.core.data.PageError
import com.thingsenz.activbrowser.core.data.PagePrompt
import com.thingsenz.activbrowser.core.data.SiteFeature

/**
 * Everything an engine reports back. All methods run on the main thread.
 * The defaults are the safe answer (refuse), so features can be added one by one.
 */
interface EngineEvents {

    fun onUrl(url: String) {}
    fun onTitle(title: String) {}
    fun onLoading(loading: Boolean) {}
    fun onProgress(percent: Int) {}
    fun onNavigationState(canGoBack: Boolean, canGoForward: Boolean) {}
    fun onBlocked(count: Int) {}
    fun onFindResult(current: Int, total: Int) {}
    fun onError(error: PageError) {}
    fun onCrash() {}

    /** Return true to cancel the navigation because the app handled it. */
    fun onNavigate(url: String): Boolean = false

    /** The page opens a window. Return a new session of the same engine, or null to refuse. */
    fun onNewWindow(): EngineSession? = null
    fun onCloseWindow() {}

    /** [view] is the player WebView hands over. GeckoView reuses its own view and passes null. */
    fun onFullscreen(on: Boolean, view: View?) {}
    fun onLongPress(link: String?, image: String?) {}
    fun onDownload(request: DownloadRequest) {
        request.body?.close()
    }
    fun onPrompt(prompt: PagePrompt) = prompt.dismiss()
    fun onPermission(host: String, features: Set<SiteFeature>, answer: (Boolean) -> Unit) = answer(false)
    fun onChooseFiles(mimeTypes: List<String>, multiple: Boolean, answer: (List<Uri>) -> Unit) = answer(emptyList())

}