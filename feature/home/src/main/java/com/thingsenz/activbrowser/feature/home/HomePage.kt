package com.thingsenz.activbrowser.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thingsenz.activbrowser.core.data.Bookmark
import com.thingsenz.activbrowser.core.data.displayHost
import com.thingsenz.activbrowser.core.ui.colorFor

@Composable
fun HomePage(
    viewModel: HomeViewModel,
    columns: Int,
    incognito: Boolean,
    onType: () -> Unit,
    onOpen: (url: String) -> Unit,
    onOpenInNewTab: (url: String) -> Unit,
) {
    val pinned by viewModel.shortcuts.collectAsStateWithLifecycle()
    val blocked by viewModel.blocked.collectAsStateWithLifecycle()
    val shortcuts = if (incognito) emptyList() else pinned

    Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.widthIn(max = 640.dp).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { Header(incognito, onType) }
            items(shortcuts, key = { it.url }) { bookmark ->
                Shortcut(
                    bookmark, onOpen = { onOpen(bookmark.url) }, onOpenInNewTab = { onOpenInNewTab(bookmark.url) },
                    onRemove = { viewModel.removeShortcut(bookmark) },
                )
            }
            if (!incognito && blocked > 0) item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "%,d ads and trackers blocked".format(blocked), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Header(incognito: Boolean, onType: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 72.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        if (incognito) {
            Icon(Icons.Default.VisibilityOff, null, Modifier.size(48.dp))
            Text(
                "History, cookies and site data from these tabs disappear when you close the last one. " +
                        "Websites and your network can still see you.",
                textAlign = TextAlign.Center,
            )
        } else {
            Text("ActivBrowser", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
        }
        Surface(
            onClick = onType, modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {
            Row(
                Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Default.Search, null)
                Text("Search or type an address")
            }
        }
    }
}

@Composable
private fun Shortcut(bookmark: Bookmark, onOpen: () -> Unit, onOpenInNewTab: () -> Unit, onRemove: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val host = displayHost(bookmark.url)
    Column(
        Modifier.combinedClickable(
            onLongClickLabel = "Options", onLongClick = { menuOpen = true }, onClick = onOpen,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(56.dp).background(colorFor(host), MaterialTheme.shapes.medium), Alignment.Center) {
            Text(host.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, color = Color.White)
        }
        Text(
            bookmark.title, Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
        )
        DropdownMenu(menuOpen, { menuOpen = false }) {
            DropdownMenuItem({ Text("Open in new tab") }, { menuOpen = false; onOpenInNewTab() })
            DropdownMenuItem({ Text("Remove from home") }, { menuOpen = false; onRemove() })
        }
    }
}