package com.thingsenz.activbrowser.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thingsenz.activbrowser.core.data.Bookmark
import com.thingsenz.activbrowser.core.data.BrowserDao
import com.thingsenz.activbrowser.core.data.SettingsStore
import com.thingsenz.activbrowser.core.ui.screenState
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class HomeViewModel(private val dao: BrowserDao, settings: SettingsStore) : ViewModel() {

    val shortcuts = screenState(dao.bookmarks().map { all -> all.filter { it.pinned } }, emptyList())
    val blocked = settings.blockedTotal

    fun removeShortcut(bookmark: Bookmark) {
        viewModelScope.launch { dao.saveBookmark(bookmark.copy(pinned = false)) }
    }
}