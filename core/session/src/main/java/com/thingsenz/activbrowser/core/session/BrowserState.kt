package com.thingsenz.activbrowser.core.session

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.lifecycleScope
import com.thingsenz.activbrowser.core.adblock.AdBlocker
import com.thingsenz.activbrowser.core.data.Article
import com.thingsenz.activbrowser.core.data.BrowserDao
import com.thingsenz.activbrowser.core.data.DownloadRequest
import com.thingsenz.activbrowser.core.data.Downloads
import com.thingsenz.activbrowser.core.data.EngineKind
import com.thingsenz.activbrowser.core.data.HistoryEntry
import com.thingsenz.activbrowser.core.data.Messages
import com.thingsenz.activbrowser.core.data.PageError
import com.thingsenz.activbrowser.core.data.PagePrompt
import com.thingsenz.activbrowser.core.data.PageStyle
import com.thingsenz.activbrowser.core.data.SavedTab
import com.thingsenz.activbrowser.core.data.SettingsStore
import com.thingsenz.activbrowser.core.data.SiteFeature
import com.thingsenz.activbrowser.core.data.SiteRule
import com.thingsenz.activbrowser.core.data.displayHost
import com.thingsenz.activbrowser.core.data.hostOf
import com.thingsenz.activbrowser.core.data.isWebURL
import com.thingsenz.activbrowser.core.data.resolveInput
import com.thingsenz.activbrowser.core.data.upgradeToHttps
import com.thingsenz.activbrowser.core.engine.EngineEvents
import com.thingsenz.activbrowser.core.engine.EngineSession
import com.thingsenz.activbrowser.core.engine.Gecko
import com.thingsenz.activbrowser.core.engine.GeckoPageSession
import com.thingsenz.activbrowser.core.engine.IncognitoProfile
import com.thingsenz.activbrowser.core.engine.WebViewSession
import com.thingsenz.activbrowser.core.engine.clearEngineData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds


private const val MAX_LIVE_SESSIONS = 6

/** Addresses without a website behind them that engines need for themselves. */
private val ENGINE_INTERNAL = Regex("^(about|blob):")

enum class Screen {BROWSER, TABS, LIBRARY, READER, SETTINGS, LOCKER}

data class TabPrompt(val tab: Tab, val prompt: PagePrompt)

data class LinkMenu(val link: String?, val image: String?)

/**
 * The brain of the browser: owns the tabs and reacts to engine events.
 * It is a state holder, not a ViewModel: it lives exactly as long as the activity, because web views need one.
 * (The manifest's configChanges keep the activity alive through rotation.)
 */
class BrowserState (

    private val activity: ComponentActivity,
    private val dao: BrowserDao,
    private val store: SettingsStore,
    private val adBlocker: AdBlocker,
    private val messages: Messages,
    private val gecko: Gecko,
    private val downloads: Downloads

) {

    private val scope = activity.lifecycleScope
    val tabs = mutableStateListOf<Tab>()
    var current by mutableStateOf<Tab?>(null)
        private set
    var screen by mutableStateOf(Screen.BROWSER)

    /** For "reopen closed tab". Kept in memory only. */
    val closedTabs = mutableStateListOf<Tab>()

    /** Which half of the tab switcher is open. */
    var showingIncognito by mutableStateOf(false)

    /** True while private tabs are on screen. */
    val privateLook get() = if (screen == Screen.TABS) showingIncognito else current?.incognito == true

    /** Hides the app from screenshots, screen sharing and the recent-apps preview. */
    val secure get() = privateLook || screen == Screen.LOCKER

    val prompts = mutableStateListOf<TabPrompt>()
    var burnDialog by mutableStateOf(false)
    var burning by mutableStateOf(false)
        private set
    var article by mutableStateOf<Article?>(null)
    var linkMenu by mutableStateOf<LinkMenu?>(null)

    private val sitePermissions = SitePermissions(activity,dao)

    private var filesAnswer: ((List<Uri>) -> Unit)? = null
    private val filePicker = activity.registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {files ->
        filesAnswer?.invoke(files)
        filesAnswer = null
    }

    /** Sites the user opened without https, until the app restarts. */
    private val allowedInsecure = mutableSetOf<String>()

    private val settings get() = store.now

    suspend fun start() {
        IncognitoProfile.deleteLeftovers()
        if (settings.burnOnStart) {
            runCatching { erase(siteRules = false, bookmarks = false) }
                .onFailure { messages.show("Some data could not be erase. Please use Burn data.") }
        }
        adBlocker.awaitReady()
        tabs += dao.tabs().map { Tab(it.engine, url = it.url, title = it.title, group = it.groupName, id=it.id) }
        if (current == null) select(tabs.lastOrNull() ?: newTab())
        scope.launch { saveTabsOnChange() }
        scope.launch { restyleOnChange() }
    }

    fun burn(siteRules: Boolean, bookmarks: Boolean) {
        scope.launch {
            burning = true
            val failed = try {
                tabs.forEach(::endSession)
                tabs.clear()
                closedTabs.clear()
                current = null
                article = null
                allowedInsecure.clear()
                endIncognito()
                erase(siteRules, bookmarks)
                false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                true
            } finally {
                burning = false
                if (tabs.isEmpty()) newTab(incognito = false)
            }
            // Never claim that data is gone if a step failed.
            messages.show(if (failed) "Some data could not be erased. Please try again." else "Your data is gone.")
        }
    }

    private suspend fun erase(siteRules: Boolean, bookmarks: Boolean) {
        dao.clearTabs()
        dao.clearHistory()
        if (siteRules) dao.clearSiteRules()
        if (bookmarks) dao.clearBookmarks()
        clearEngineData(activity.applicationContext, gecko.engineIfUsed)
    }

    @OptIn(FlowPreview::class)
    private suspend fun saveTabsOnChange() {
        snapshotFlow {
            tabs.filter { !it.incognito && isWebURL(it.url) }
                .mapIndexed { i, tab ->
                    SavedTab(
                        tab.id,
                        i,
                        tab.url,
                        tab.title,
                        tab.engine,
                        tab.group
                    )
                }
        }.drop(1).debounce(500.milliseconds).collect { dao.replaceTabs(it) }
    }

    private suspend fun restyleOnChange() {
        combine(store.flow, adBlocker.rules) {_,_ ->}.collect {
            tabs.forEach { t -> t.session?.applyStyle(styleFor(t)) }
        }
    }

    private fun styleFor(tab: Tab): PageStyle {
        val rules = adBlocker.rules.value
        val hideAds = rules != null && rules.enabled && hostOf(tab.url) !in rules.offHosts
        return PageStyle(settings.textScale, settings.forceDark, hideAds)
    }


    fun newTab(
        url: String = "",
        incognito: Boolean = current?.incognito ?: false,
        engine: EngineKind = settings.engine,
        openedBy: Tab? = null,
        group: String? = openedBy?.group
    ): Tab {
        val tab = Tab(engine, incognito, group = group, openedBy = openedBy)
        val safeEngine = if (incognito) privateEngine(engine) else engine
        val parentIndex = tabs.indexOf(openedBy)
        if (parentIndex >= 0) tabs.add(parentIndex+1, tab) else tabs+=tab
        select(tab)
        if (url.isNotEmpty()) load(tab,url)
        return tab
    }

    fun select(tab: Tab) {
        current?.takeIf { it!==tab }?.session?.setActive(false)
        current = tab
        tab.lastUsed = System.currentTimeMillis()
        val session = tab.session
        if (session!= null) session?.setActive(true)
        else if (!tab.isHome && tab.error == null) load(tab, tab.url)
        sleepOldTabs()
        screen = Screen.BROWSER
    }

    fun close(tab: Tab, stayInTabs: Boolean = false) {
        if (!tabs.remove(tab)) return
        endSession(tab)
        if (!tab.incognito && !tab.isHome) {
            closedTabs.add(tab)
            if (closedTabs.size > 20)
                closedTabs.removeAt(0)
        }
        if (tab == current) {
            val sameMode = tabs.filter { it.incognito == tab.incognito }
            select(tab.openedBy?.takeIf { it in tabs } ?: sameMode.lastOrNull() ?: tabs.lastOrNull() ?: newTab(incognito = false))
        }
        if (tab.incognito && tabs.none { it.incognito }) endIncognito()
        if (stayInTabs)
            screen = Screen.TABS
    }

    private fun privateEngine(wanted: EngineKind) =
        if (wanted == EngineKind.WEBVIEW && !IncognitoProfile.isSupported) EngineKind.GECKO else wanted

    private fun endIncognito() {
        IncognitoProfile.end()
        showingIncognito = false
    }

    fun closeAllIncognito() {
        tabs.filter { it.incognito }.forEach { close(it, stayInTabs = true) }
    }

    fun reopenClosedTab() {
        val tab = closedTabs.removeLastOrNull() ?: return
        tabs += tab
        select(tab)
    }

    fun closeGroup(name: String?) {
        tabs.filter {
            it.group == name
        }.forEach { close(it, stayInTabs = true) }
    }

    /** Takes the picture first: an engine can only be photographed while it is visible. */
    fun showTabs() {
        scope.launch {
            current?.let { it.thumbnail = it.session?.screenshot() }
            showingIncognito = current?.incognito == true
            screen = Screen.TABS
        }
    }


    /** Frees the memory of tabs not used for a while. They reload when opened again. */
    private fun sleepOldTabs() {
        tabs.filter { it.session != null && it != current }
            .sortedByDescending { it.lastUsed }
            .drop(MAX_LIVE_SESSIONS - 1)
            .forEach(::endSession)
    }

    private fun endSession(tab: Tab) {
        val session = tab.session ?: return
        tab.session = null
        tab.canGoBack = false
        tab.canGoForward = false
        tab.fullscreen = false
        tab.fullscreenView = null
        tab.findOpen = false
        prompts.filter { it.tab === tab }.forEach {
            it.prompt.dismiss()
            prompts.remove(it)
        }
        session.close()
    }

    /** Address bar input: a URL or something to search for. */
    fun open(text: String) {
        if (text.isBlank()) return
        load(current ?: newTab(), resolveInput(text, settings.search))
        screen = Screen.BROWSER
    }

    fun load(tab: Tab, url: String) {
        val target = secure(url)
        tab.lastUpgrade = null
        tab.error = null
        tab.url = target
        val session = tab.session ?: createSession(tab)
        session.load(target)
    }

    private fun secure(url: String) = if (settings.httpsOnly) upgradeToHttps(url,allowedInsecure) else url

    fun reload(tab: Tab) {
        val session = tab.session
        if (session == null || tab.error != null) load(tab,tab.error?.url ?: tab.url) else session.reload()
    }

    fun openInsecurely(tab: Tab) {
        val url = tab?.error?.url ?: tab.url
        hostOf(url)?.let { allowedInsecure += it }
        load(tab, url.replaceFirst("https://","http://"))
    }

    fun goHome(tab: Tab) {
        endSession(tab)
        tab.error = null
        tab.title = ""
        tab.url = ""
    }

    fun toggleDesktopMode(tab: Tab) {
        tab.desktopMode = !tab.desktopMode
        tab.session?.setDesktopMode(tab.desktopMode)
    }

    fun closeFind(tab: Tab) {
        tab.findOpen = false
        tab.findTotal = 0
        tab.session?.clearFind()
    }

    fun openReader(tab: Tab) {
        scope.launch {
            //the json comes out of web page,
            article = runCatching { tab.session?.readArticle()?.let(Article::parse) }.getOrNull()
            if (article != null) screen = Screen.READER else messages.show("No article found on this page.")
        }
    }

    /** True if Back has something to do before leaving the app. */
    fun canGoBack(tab: Tab) = tab.fullscreen || tab.findOpen || !tab.isHome ||tab.openedBy in tabs

    fun goBack(tab: Tab) {
        when {
            tab.fullscreen -> tab.session?.exitFullScreen()
            tab.findOpen -> closeFind(tab)
            tab.canGoBack && tab.session != null -> {
                tab.error = null
                tab.session?.goBack()
            }
            tab.openedBy in tabs -> close(tab)
            !tab.isHome -> goHome(tab)
        }
    }

    fun toggleAdBlock(tab: Tab) {
        val host = hostOf(tab.url) ?: return
        scope.launch {
            val rule = dao.siteRules().first().firstOrNull { it.host == host } ?: SiteRule(host)
            dao.saveSiteRule(rule.copy(adBlockOff = !rule.adBlockOff))
            adBlocker.rules.first { it != null && (host in it.offHosts)!=rule.adBlockOff }
            reload(tab)
        }
    }

    fun switchEngine(tab: Tab) {
        val other = if (tab.engine == EngineKind.WEBVIEW) EngineKind.GECKO else EngineKind.WEBVIEW
        if (tab.incognito && privateEngine(other) != other) {
            messages.show("This phone's webview is too old for private tabs.")
            return
        }
        endSession(tab)
        tab.engine = other
        if (!tab.isHome) load(tab, tab.url)
    }

    private fun createSession(tab: Tab, openedByPage: Boolean = false): EngineSession {
        val events = TabEvents(tab)
        val session: EngineSession = when(tab.engine) {
            EngineKind.WEBVIEW -> WebViewSession(activity,events,adBlocker, profile = if (tab.incognito) IncognitoProfile.current() else null)
            EngineKind.GECKO -> GeckoPageSession(activity, events, gecko.engine, scope, tab.incognito, openedByPage)
        }
        session.applyStyle(styleFor(tab))
        if (tab.desktopMode) session.setDesktopMode(true)
        tab.session = session
        return session
    }

    /** Translates what the engine reports into tab state. */
    private inner class TabEvents(private val tab: Tab): EngineEvents {

        override fun onUrl(url: String) {
            val changedHost = hostOf(url) != hostOf(tab.url)
            tab.url = url
            if (changedHost) tab.session?.applyStyle(styleFor(tab))
        }

        override fun onTitle(title: String) {
            tab.title = title
            recordVisit()
        }

        override fun onLoading(loading: Boolean) {
            tab.loading = loading
            if (loading) {
                // An engine may report an error before the start of the same failed page: keep that error.
                if (tab.error?.url != tab.url) tab.error = null
                tab.blocked = 0
                tab.title = ""
            } else {
                recordVisit()
                if (tab.blocked>0) store.addBlocked(tab.blocked)
            }
        }

        private fun recordVisit() {
            if (tab.incognito || tab.error != null || !isWebURL(tab.url)) return
            val entry = HistoryEntry(tab.url, tab.label)
            scope.launch { dao.saveVisit(entry) }
        }

        override fun onProgress(percent: Int) {
            tab.progress = percent
        }

        override fun onNavigationState(canGoBack: Boolean, canGoForward: Boolean) {
            tab.apply {
                this.canGoForward = canGoForward
                this.canGoBack = canGoBack
            }
        }

        override fun onBlocked(count: Int) {
            tab.blocked += count
        }

        override fun onFindResult(current: Int, total: Int) {
            tab.findCurrent = current
            tab.findTotal = total
        }

        override fun onError(error: PageError) {
            tab.error = error
            tab.loading = false
        }

        override fun onCrash() {
            endSession(tab)
            onError(PageError(tab.url, "This page stopped working."))
        }

        override fun onNavigate(url: String): Boolean {
            if (ENGINE_INTERNAL.containsMatchIn(url)) return false
            if (!isWebURL(url)) {
                offerOtherApp(url)
                return true
            }
            val target = secure(url)
            if (target == url) return false
            val now = System.currentTimeMillis()
            if (target == tab.lastUpgrade && now - tab.lastUpgradeAt < 5_000) {
                // The site answered https by sending us back to http. Do not loop.
                onError(PageError(target, "This site does not support secure connections"))
                return true
            }
            load(tab, target)
            tab.lastUpgrade = target
            tab.lastUpgradeAt = now
            return true
        }

        override fun onLongPress(link: String?, image: String?) {
            linkMenu = LinkMenu(link?.takeIf(::isWebURL), image?.takeIf(::isWebURL))
                .takeIf { it.link != null || it.image != null }
        }

        override fun onPrompt(prompt: PagePrompt) {
            prompts += TabPrompt(tab, prompt)
        }

        override fun onDownload(request: DownloadRequest) {
            scope.launch {
                if (request.url.startsWith("blob:") && request.body == null)
                    messages.show("WebView cannot save this file. Switch to geckoView and retry.")
                else if (confirm("Download this file?", request.fileName, "Download", "Cancel"))
                    downloads.start(request,messages::show)
                else request.body?.close()
            }
        }


        private suspend fun confirm(title: String, message: String, yes: String, no: String): Boolean {
            val answer = CompletableDeferred<Boolean>()
            onPrompt(PagePrompt(title, message, confirmLabel = yes, cancelLabel = no) { answer.complete(it != null) })
            return answer.await()
        }

        override fun onPermission(host: String, features: Set<SiteFeature>, answer: (Boolean) -> Unit) {
            scope.launch {
                answer(sitePermissions.request(host, features, tab.incognito) {
                    val wanted = features.joinToString(" and ") { it.label }
                    confirm("Allow $host to use your $wanted?", "You can change this later in Settings.", "Allow", "Block")
                })
            }
        }

        override fun onChooseFiles(mimeTypes: List<String>, multiple: Boolean, answer: (List<Uri>) -> Unit) {
            filesAnswer?.invoke(emptyList())
            filesAnswer = { files -> answer(if (multiple) files else files.take(1)) }
            filePicker.launch(mimeTypes.ifEmpty { listOf("*/*") }.toTypedArray())
        }

        /** mailto:, tel:, intent: and so on. The page wrote this address, so treat it as hostile. */
        private fun offerOtherApp(url: String) {
            val scheme = url.substringBefore(':').lowercase()
            if (scheme in setOf("javascript", "data", "file", "content")) return
            val intent = runCatching { Intent.parseUri(url, Intent.URI_INTENT_SCHEME) }.getOrNull() ?: return
            intent.addCategory(Intent.CATEGORY_BROWSABLE) // only screens that expect web links
            intent.component = null // never a screen the page picked
            intent.selector = null
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK // drops any file access the page tried to grant
            scope.launch {
                if (!confirm("Leave the browser?", "${displayHost(tab.url)} wants to open another app.", "Open", "Stay")) return@launch
                try {
                    activity.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    val fallback = intent.getStringExtra("browser_fallback_url")
                    if (fallback != null && isWebURL(fallback)) load(tab, fallback)
                    else messages.show("No installed app can open this link.")
                } catch (_: SecurityException) {
                    messages.show("That app does not accept links.")
                }
            }
        }

        override fun onNewWindow(): EngineSession? {
            val child = newTab(incognito = tab.incognito, engine = tab.engine, openedBy = tab)
            child.url = "about:blank"
            return createSession(child, openedByPage = true)
        }

        override fun onCloseWindow() = close(tab)

        override fun onFullscreen(on: Boolean, view: View?) {
            tab.fullscreen = on
            tab.fullscreenView = view
        }


    }




}