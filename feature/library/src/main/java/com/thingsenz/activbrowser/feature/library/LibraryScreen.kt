package com.thingsenz.activbrowser.feature.library

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thingsenz.activbrowser.core.data.DownloadedFile
import com.thingsenz.activbrowser.core.data.displayHost
import com.thingsenz.activbrowser.core.ui.EmptyState
import com.thingsenz.activbrowser.core.ui.IconAction
import com.thingsenz.activbrowser.core.ui.ScreenFrame

private enum class Section(val label: String) { BOOKMARKS("Bookmarks"), HISTORY("History"), DOWNLOADS("Downloads") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(viewModel: LibraryViewModel, onOpen: (url: String) -> Unit, onBack: () -> Unit) {
    var section by remember { mutableStateOf(Section.BOOKMARKS) }
    ScreenFrame(
        title = "Library",
        onBack = onBack,
        actions = {
            if (section == Section.HISTORY) {
                IconAction(Icons.Default.DeleteSweep, "Clear history") { viewModel.clearHistory() }
            }
        },
    ) {
        Column {
            PrimaryTabRow(section.ordinal) {
                Section.entries.forEach { Tab(it == section, { section = it }, text = { Text(it.label) }) }
            }
            when (section) {
                Section.BOOKMARKS -> Bookmarks(viewModel, onOpen)
                Section.HISTORY -> History(viewModel, onOpen)
                Section.DOWNLOADS -> DownloadList(viewModel)
            }
        }
    }
}

@Composable
private fun Bookmarks(viewModel: LibraryViewModel, onOpen: (String) -> Unit) {
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    if (bookmarks.isEmpty()) return EmptyState(Icons.Default.Star, "Bookmarks you add from the menu appear here.")
    LazyColumn {
        items(bookmarks, key = { it.url }) { bookmark ->
            LinkRow(bookmark.title, displayHost(bookmark.url), onClick = { onOpen(bookmark.url) }) {
                IconAction(
                    if (bookmark.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    if (bookmark.pinned) "Remove from home page" else "Show on home page",
                ) { viewModel.togglePin(bookmark) }
                IconAction(Icons.Default.Delete, "Delete") { viewModel.deleteBookmark(bookmark.url) }
            }
        }
    }
}

@Composable
private fun History(viewModel: LibraryViewModel, onOpen: (String) -> Unit) {
    val history by viewModel.history.collectAsStateWithLifecycle()
    if (history.isEmpty()) return EmptyState(Icons.Default.History, "Pages you visit appear here.")
    LazyColumn {
        items(history, key = { it.url }) { visit ->
            val time = DateUtils.getRelativeTimeSpanString(visit.visitedAt)
            LinkRow(visit.title, "$time · ${displayHost(visit.url)}", onClick = { onOpen(visit.url) }) {
                IconAction(Icons.Default.Delete, "Delete") { viewModel.deleteVisit(visit.url) }
            }
        }
    }
}

@Composable
private fun LinkRow(title: String, detail: String, onClick: () -> Unit, actions: @Composable () -> Unit) {
    ListItem(
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(detail, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = { Row { actions() } },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun DownloadList(viewModel: LibraryViewModel) {
    val context = LocalContext.current
    val activity = LocalActivity.current ?: return
    val active by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val files by viewModel.files.collectAsStateWithLifecycle()
    LaunchedEffect(active.size) { viewModel.refreshFiles() }

    if (files.isEmpty() && active.isEmpty()) return EmptyState(Icons.Default.Download, "Files you download appear here.")
    LazyColumn {
        items(active) { download ->
            val received by download.received.collectAsStateWithLifecycle()
            LinkRow(download.name, "${Formatter.formatFileSize(context, received)} so far", onClick = {}) {
                IconAction(Icons.Default.Close, "Cancel") { download.job?.cancel() }
            }
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        items(files, key = { it.uri }) { file ->
            val detail = "${Formatter.formatFileSize(context, file.size)} · ${DateUtils.getRelativeTimeSpanString(file.addedAt)}"
            LinkRow(file.name, detail, onClick = { if (!openFile(context, file)) viewModel.onNoAppFound() }) {
                IconAction(Icons.Default.EnhancedEncryption, "Move to Safe Locker") { viewModel.moveToLocker(activity,file) }
                IconAction(Icons.Default.Delete, "Delete") { viewModel.deleteFile(file) }
            }
        }
    }
}

/** False if no app can open it. */
private fun openFile(context: Context, file: DownloadedFile): Boolean {
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(file.uri, file.mimeType)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) // lets the other app read this one file
    return try {
        context.startActivity(view)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}