package com.thingsenz.activbrowser.feature.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thingsenz.activbrowser.core.session.BrowserState
import com.thingsenz.activbrowser.core.session.Screen
import com.thingsenz.activbrowser.core.session.Tab
import com.thingsenz.activbrowser.core.ui.IconAction
import com.thingsenz.activbrowser.core.ui.ScreenFrame
import com.thingsenz.activbrowser.core.ui.colorFor

@Composable
fun TabsScreen(browser: BrowserState) {
    var group by remember { mutableStateOf(browser.current?.group) }
    val private = browser.showingIncognito
    val visible = browser.tabs.filter { it.incognito == private }
    val groups = visible.mapNotNull { it.group }.distinct()
    val shown = visible.filter { group == null || it.group == group }

    ScreenFrame(
        title = if (shown.size == 1) "1 tab" else "${shown.size} tabs",
        onBack = {browser.screen = Screen.BROWSER},
        actions = {
            if (private && visible.isNotEmpty())
                TextButton(onClick = {browser.closeAllIncognito()}) { Text("Close All") }
            IconToggleButton(private, {browser.showingIncognito = it; group = null}) {
                Icon(Icons.Default.VisibilityOff, if (private) "Show normal tabs" else "Show incognito tabs")
            }
            IconAction(Icons.Default.Restore, "Reopen closed tab", browser.closedTabs.isNotEmpty()) { browser.reopenClosedTab() }
        },
        floatingButton = {
            FloatingActionButton(onClick = {browser.newTab(incognito = private, group = group)}) {
                Icon(Icons.Default.Add, "New Tab")
            }
        }
    ) {
        Column {
            if (groups.isNotEmpty()) GroupChips(groups, group, onPick = { group = it})
            LazyVerticalGrid(
                GridCells.Adaptive(160.dp),
                contentPadding = PaddingValues(12.dp,12.dp,12.dp,96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(shown, key = {it.id }) { tab ->
                    TabCard(
                        browser, tab, groups
                    )
                }
            }
        }
    }
}


@Composable
private fun GroupChips(groups: List<String>, selected: String? , onPick: (String?) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(selected == null, {onPick(null)}, { Text("All") })
        groups.forEach {
            name -> FilterChip(selected == name, {onPick(name)}, {Text(name)}, leadingIcon = {GroupDot(name)})
        }
    }
}

@Composable
private fun GroupDot(nae: String) {
    Box(Modifier.size(12.dp).background(colorFor(nae), CircleShape))
}

@Composable
private fun TabCard(browser: BrowserState, tab: Tab, groups: List<String>) {
    val isCurrent = tab === browser.current
    var menuOpen by remember { mutableStateOf(false) }
    var namingGroup by remember  { mutableStateOf(false) }

    Surface(
        onClick = {browser.select(tab)},
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (isCurrent) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Column(
            Modifier.height(210.dp)
        ) {
            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                tab.group?.let { GroupDot(it) }
                Text(tab.label, Modifier.weight(1f).padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                Box {
                    IconAction(Icons.Default.MoreVert, "Tab options") { menuOpen = true }
                    DropdownMenu(menuOpen, {menuOpen = false}) {
                        groups.filter { it != tab.group }.forEach { name ->
                            DropdownMenuItem({Text("Move to $name")}, {tab.group = name; menuOpen = false})
                        }
                        DropdownMenuItem({Text("New group")}, {
                            namingGroup = true
                            menuOpen = false
                        })
                        if (tab.group != null) {
                            DropdownMenuItem({Text("Remove from group")}, {tab.group = null; menuOpen = false})
                            DropdownMenuItem({Text("Close Group")}, {
                                menuOpen = false
                                browser.closeGroup(tab.group)
                            })
                        }
                    }
                }
                IconAction(Icons.Default.Close, "Close Tab") { browser.close(tab, stayInTabs = true) }
            }
            val thumbnail = tab.thumbnail
            if (thumbnail != null) {
                Image(
                    remember(thumbnail) { thumbnail.asImageBitmap() }, null, Modifier.fillMaxSize(),
                    alignment = Alignment.TopCenter, contentScale = ContentScale.Crop
                )
            } else Box(Modifier.fillMaxSize(), Alignment.Center) {
                Icon(Icons.Default.Public, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.outline)
            }
        }
    }

    if (namingGroup)
        NameDialog("New Group", onCancel = {namingGroup = false}) {
            tab.group = it
            namingGroup = false

        }
}


@Composable
fun NameDialog(title: String, initial: String = "", onCancel: () -> Unit, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), singleLine = true) },
        confirmButton = { TextButton(onClick = { onDone(text.trim()) }, enabled = text.isNotBlank()) { Text("OK") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}
