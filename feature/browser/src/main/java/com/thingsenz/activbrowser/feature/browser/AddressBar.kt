package com.thingsenz.activbrowser.feature.browser

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thingsenz.activbrowser.core.data.Settings
import com.thingsenz.activbrowser.core.data.ToolbarAction
import com.thingsenz.activbrowser.core.data.displayHost
import com.thingsenz.activbrowser.core.data.isSecure
import com.thingsenz.activbrowser.core.session.BrowserState
import com.thingsenz.activbrowser.core.session.Tab
import com.thingsenz.activbrowser.core.ui.IconAction

@Composable
fun AddressBar(browser: BrowserState, tab: Tab, settings: Settings, onType: () -> Unit, onMenu: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            if (tab.loading) LinearProgressIndicator(progress = {tab.progress/100f}, Modifier.fillMaxWidth())
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ToolbarAction.entries.filter { it in settings.toolbar }.forEach { ToolbarButton(it, browser, tab) }
                AddressPill(tab, Modifier.weight(1f), onType)
                TabCounter(browser.tabs.size, onClick = {browser.showTabs()})
                IconAction(Icons.Default.MoreVert, "Menu", onClick = onMenu)
            }
        }
    }
}


@Composable
fun AddressPill(tab: Tab, modifier: Modifier, onType: () -> Unit) {
    Surface(
        onClick = onType,
        modifier = modifier.height(48.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val (icon, label) = when {
                tab.isHome -> Icons.Default.Search to "Search"
                isSecure(tab.url) && tab.error == null -> Icons.Default.Lock to "Secure connection"
                else -> Icons.Default.LockOpen to "Not secure"
            }
            Icon(icon, label, Modifier.size(18.dp))
            Text(
                if (tab.isHome) "Search or type an address" else displayHost(tab.url),
                maxLines = 1, overflow = TextOverflow.StartEllipsis
            )
        }
    }
}

@Composable
private fun ToolbarButton(action: ToolbarAction, browser: BrowserState, tab: Tab) {
    when (action) {
        ToolbarAction.BACK -> IconAction(Icons.AutoMirrored.Filled.ArrowBack, "Back", browser.canGoBack(tab)) {browser.goBack(tab)}
        ToolbarAction.FORWARD -> IconAction(Icons.AutoMirrored.Filled.ArrowForward, "Forward", tab.canGoForward) { tab.session?.goForward() }
        ToolbarAction.RELOAD ->  if (tab.loading) IconAction(Icons.Default.Close, "Stop") { tab.session?.stop() }
        else IconAction(Icons.Default.Refresh, "Reload", !tab.isHome) { browser.reload(tab) }

        ToolbarAction.HOME -> IconAction(Icons.Default.Home, "Home", !tab.isHome) { browser.goHome(tab) }
        ToolbarAction.READER -> IconAction(Icons.AutoMirrored.Filled.Article, "Reader", tab.session != null) { browser.openReader(tab) }
        ToolbarAction.BURN -> IconAction(Icons.Default.LocalFireDepartment,"Burn data") { browser.burnDialog = true }
    }
}

/** Full-screen typing mode with suggestions from bookmarks and history. */
@Composable
fun Omnibox(browser: BrowserState, viewModel: BrowserViewModel, tab: Tab, onClose: () -> Unit ) {
    var text by remember { mutableStateOf(TextFieldValue(tab.url, TextRange(0, tab.url.length ))) }
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(text.text) { viewModel.onTyped(if (text.text == tab.url) "" else text.text) }
    BackHandler(onBack = onClose)

    fun go(input: String) {
        onClose()
        browser.open(input)
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding()
        ) {
            TextField(
                value = text,
                onValueChange = {text=it},
                modifier = Modifier.fillMaxWidth().padding(8.dp).focusRequester(focus),
                shape = MaterialTheme.shapes.large,
                singleLine = true,
                placeholder = {Text("Search or type an address")},
                leadingIcon = {IconAction(Icons.AutoMirrored.Filled.ArrowBack,"Cancel", onClick = onClose) },
                trailingIcon = {IconAction(Icons.Default.Close, "Clear") {   text =
                    TextFieldValue() }},
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false
                ),
                keyboardActions = KeyboardActions(onGo = {go(text.text)})
            )
            LazyColumn {
                items(suggestions, key = {it.url}) {item ->
                    ListItem(
                        content = {Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis)},
                        supportingContent = {Text(item.url, maxLines = 1, overflow = TextOverflow.Ellipsis)},
                        modifier = Modifier.clickable {go(item.url)}
                    )
                }
            }
        }
    }
}

@Composable
private fun TabCounter(count: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick, Modifier.semantics { contentDescription = "$count open tabs" }) {
        Box(
            Modifier.size(24.dp).border(2.dp, LocalContentColor.current, MaterialTheme.shapes.extraSmall),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (count > 99) ":D" else "$count", style = MaterialTheme.typography.labelSmall)
        }
    }
}