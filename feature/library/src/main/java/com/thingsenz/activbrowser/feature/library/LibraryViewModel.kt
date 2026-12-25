package com.thingsenz.activbrowser.feature.library

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thingsenz.activbrowser.core.data.Bookmark
import com.thingsenz.activbrowser.core.data.BrowserDao
import com.thingsenz.activbrowser.core.data.DownloadedFile
import com.thingsenz.activbrowser.core.data.Downloads
import com.thingsenz.activbrowser.core.data.Messages
import com.thingsenz.activbrowser.core.ui.screenState
import com.thingsenz.activbrowser.core.vault.LockerGate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class LibraryViewModel(private val dao: BrowserDao,
    private val downloads: Downloads,
    private val messages: Messages,
    private val gate: LockerGate) : ViewModel() {

    val bookmarks = screenState(dao.bookmarks(), emptyList())
    val history = screenState(dao.history(), emptyList())

    fun togglePin(bookmark: Bookmark) {
        viewModelScope.launch { dao.saveBookmark(bookmark.copy(pinned = !bookmark.pinned)) }
    }

    fun deleteBookmark(url: String) {
        viewModelScope.launch { dao.deleteBookmark(url) }
    }

    fun deleteVisit(url: String) {
        viewModelScope.launch { dao.deleteVisit(url) }
    }

    fun clearHistory() {
        viewModelScope.launch { dao.clearHistory() }
    }

    val activeDownloads = downloads.active

    private val _files = MutableStateFlow(emptyList<DownloadedFile>())
    val files = _files.asStateFlow()

    fun refreshFiles() {
        viewModelScope.launch { _files.value = downloads.list() }
    }

    fun deleteFile(file: DownloadedFile) {
        viewModelScope.launch {
            downloads.delete(file)
            refreshFiles()
        }
    }

    fun onNoAppFound() = messages.show("No installed app can open this file.")

    fun moveToLocker(activity: Activity, file: DownloadedFile) {
        viewModelScope.launch {
            gate.enter(activity) {
                it.addFile(file.uri) // checks its own copy first, so deleting is safe
                downloads.delete(file)
                refreshFiles()
                messages.show("Moved to the Safe Locker.")
            }
        }
    }
}