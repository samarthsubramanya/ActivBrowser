package com.thingsenz.activbrowser.feature.browser

import android.graphics.drawable.Icon
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Css
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.thingsenz.activbrowser.core.data.Settings
import com.thingsenz.activbrowser.core.data.isSecure
import com.thingsenz.activbrowser.core.session.BrowserState
import com.thingsenz.activbrowser.core.session.Tab
import com.thingsenz.activbrowser.core.ui.IconAction

@Composable
fun BrowserScreen(
    browser: BrowserState,
    viewModel: BrowserViewModel,
    settings: Settings,
    home: @Composable (onType: () -> Unit) -> Unit
) {

    val tab = browser.current ?: return
    var typing by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    BackHandler(enabled = browser.canGoBack(tab)) {browser.goBack(tab) }

    if (tab.fullscreen) {
        Fullscreen(browser, tab)
        return
    }

    Column(Modifier.keepScreenOn().fillMaxSize().background(MaterialTheme.colorScheme.surface).safeDrawingPadding()) {
        val bar = @Composable {
            if (tab.findOpen) FindBar(browser,tab)
            else AddressBar(browser,tab, settings, onType = {typing = true}, onMenu = {menuOpen = true})
        }
        if (!settings.barAtBottom) bar()
        Box(Modifier.weight(1f).fillMaxWidth()) {
            PageArea(browser, tab, home = { home {typing = true}})
        }
        if (settings.barAtBottom) bar()
    }
    if (menuOpen) MenuSheet(browser,viewModel,tab, settings,onClose = {menuOpen = false})
    if (typing) Omnibox(browser, viewModel, tab, onClose = {typing = false})
    browser.linkMenu?.let { LinkSheet(browser, it, onClose = {browser.linkMenu = null}) }
    browser.prompts.firstOrNull { it.tab === tab }?.let { waiting ->
        PromptDialog(waiting.prompt, onClosed = {browser.prompts.remove(waiting)})
    }

}



@Composable
private fun PageArea(browser: BrowserState, tab: Tab, home: @Composable () -> Unit) {
    val error = tab.error
    val session = tab.session
    when {
        error != null -> ErrorPage(browser,tab)
        tab.isHome -> home()
        session != null -> NativeView(session.view)
    }
}

/** Shows a regular Android view inside Compose. The key swaps it when the tab changes. */
@Composable
private fun NativeView(view: View) = key(view) {
    AndroidView(
        factory = {
            (view.parent as? ViewGroup)?.removeView(view)
            // Without a fixed size, WebView tells pages that the screen is 0 pixels high.
            view.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            view
        },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun Fullscreen(browser: BrowserState, tab: Tab) {
    val root = LocalView.current
    val window = LocalActivity.current?.window?: return
    DisposableEffect(Unit) {
        val bars = WindowCompat.getInsetsController(window, root)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.statusBars())
        onDispose { bars.show(WindowInsetsCompat.Type.systemBars()) }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        (tab.fullscreenView ?: tab.session?.view)?.let {
            NativeView(it)
        }
    }
}

@Composable
private fun ErrorPage(browser: BrowserState, tab: Tab) {
    val error =tab.error ?: return
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
        Text("Can't open this page", style = MaterialTheme.typography.headlineSmall)
        Text(error.message, textAlign = TextAlign.Center)
        Text(error.url, style = MaterialTheme.typography.bodySmall, maxLines = 3, textAlign = TextAlign.Center)
        Button(onClick = {browser.reload(tab)}) {
            Text("Try again")
        }
        if (isSecure(error.url)) {
            OutlinedButton(onClick = {browser.openInsecurely(tab)}) {
                Text("Open without encryption")
            }
            Text("Others on your network could read or change the page.",
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}


@Composable
private fun FindBar(browser: BrowserState, tab: Tab) {
    var text by remember { mutableStateOf("") }
    var focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = text,
                onValueChange = {
                    text = it
                    if (it.isEmpty()) tab.session?.clearFind() else tab.session?.find(it)
                },
                modifier = Modifier.weight(1f).focusRequester(focus),
                placeholder = {Text("Find in page")},
                suffix = {if (text.isNotEmpty()) Text(("${tab.findCurrent}/${tab.findTotal}"))},
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {if (text.isNotEmpty()) tab.session?.find(text)}),
            )
            val hasText = text.isNotEmpty()
            IconAction(Icons.Default.KeyboardArrowUp, "Previous match", hasText) { tab.session?.find(text, forward = false) }
            IconAction(Icons.Default.KeyboardArrowDown, "Next match", hasText) { tab.session?.find(text) }
            IconAction(Icons.Default.Close, "Close") { browser.closeFind(tab) }
        }
    }
}