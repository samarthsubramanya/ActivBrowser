package com.thingsenz.activbrowser.feature.browser

import android.content.Context
import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thingsenz.activbrowser.core.data.EngineKind
import com.thingsenz.activbrowser.core.data.Settings
import com.thingsenz.activbrowser.core.data.hostOf
import com.thingsenz.activbrowser.core.session.BrowserState
import com.thingsenz.activbrowser.core.session.Screen
import com.thingsenz.activbrowser.core.session.Tab
import com.thingsenz.activbrowser.core.ui.IconAction
import com.thingsenz.activbrowser.core.ui.MenuItem
import com.thingsenz.activbrowser.core.ui.MenuSwitch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuSheet(browser: BrowserState, viewModel: BrowserViewModel, tab: Tab, settings: Settings, onClose: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current ?: return
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val rules by viewModel.adRules.collectAsStateWithLifecycle()
    val bookmark = bookmarks.firstOrNull { it.url == tab.url }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                IconAction(Icons.AutoMirrored.Filled.ArrowBack, "Back", browser.canGoBack(tab)) {
                    browser.goBack(tab)
                    onClose()
                }
                IconAction(Icons.AutoMirrored.Filled.ArrowForward," Forward", tab.canGoForward) {
                    tab.session?.goForward()
                    onClose()
                }
                IconAction(Icons.Default.Refresh, "Reload", !tab.isHome) {
                    browser.reload(tab)
                    onClose()
                }
                IconAction(Icons.Default.Home, "Home", !tab.isHome) {
                    browser.goHome(tab)
                    onClose()
                }
                IconAction(Icons.Default.Share, "Share", !tab.isHome) {
                    share(context, tab.url)
                    onClose()
                }
            }
            MenuItem(Icons.Default.Add, "New tab") {
                onClose()
                browser.newTab(incognito = false)
            }
            MenuItem(Icons.Default.VisibilityOff, "New incognito tab") {
                onClose()
                browser.newTab(incognito = true)
            }
            MenuItem(Icons.Default.CollectionsBookmark, "Library", "Bookmarks, History & Downloads") {
                onClose()
                browser.screen = Screen.LIBRARY
            }
            MenuItem(Icons.Default.Lock, "Safe Locker", "Encrypted files, passwords, bookmarks and notes") {
                onClose()
                browser.screen = Screen.LOCKER
            }
            //open page
            if (tab.session != null) {
                MenuSwitch(Icons.Default.Star, "Bookmark", bookmark != null) {
                    if (bookmark != null) viewModel.deleteBookmark(bookmark.url)
                    else viewModel.addBookmark(tab.url, tab.label)
                }
                MenuItem(Icons.Default.EnhancedEncryption, "Save link in Safe Locker") {
                    onClose()
                    viewModel.saveInLocker(activity, tab.url, tab.label)
                }
                if (bookmark != null) MenuSwitch(Icons.Default.PushPin,"Show on home page", bookmark.pinned) {
                    viewModel.togglePin(bookmark)
                }
                //not in private tabs
                if (settings.adBlock && !tab.incognito) {
                    val block = hostOf(tab.url) !in rules?.offHosts.orEmpty()
                    MenuSwitch(Icons.Default.Block, "Block ads on this site",block, "${tab.blocked} blocked on this page") {
                        browser.toggleAdBlock(tab)
                        onClose()
                    }
                }
                MenuItem(Icons.AutoMirrored.Filled.Article, "Reader mode") { onClose(); browser.openReader(tab) }
                MenuItem(Icons.Default.FindInPage, "Find in page") { onClose(); tab.findOpen = true }
                MenuSwitch(Icons.Default.Computer, "Desktop site", tab.desktopMode) { browser.toggleDesktopMode(tab) }
            }
            MenuSwitch(Icons.Default.DarkMode, "Dark Pages",settings.forceDark) {
                viewModel.toggleDarkPages()
            }
            val other = if (tab.engine == EngineKind.WEBVIEW) EngineKind.GECKO else EngineKind.WEBVIEW
            MenuItem(Icons.Default.LocalFireDepartment, "Burn data", "Erase tabs, history, cookies and logins") { onClose(); browser.burnDialog = true }
            MenuItem(Icons.Default.Settings,"Settings") { onClose(); browser.screen = Screen.SETTINGS }
            MenuItem(Icons.Default.SwapHoriz,"Switch to ${other.label}","This tab uses ${tab.engine.label}") {
                browser.switchEngine(tab)
                onClose()
            }
        }
    }
}

fun share(context: Context, url: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
    context.startActivity(Intent.createChooser(send, null))
}