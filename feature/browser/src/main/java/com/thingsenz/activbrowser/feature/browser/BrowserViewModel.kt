package com.thingsenz.activbrowser.feature.browser

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thingsenz.activbrowser.core.adblock.AdBlocker
import com.thingsenz.activbrowser.core.data.Bookmark
import com.thingsenz.activbrowser.core.data.BrowserDao
import com.thingsenz.activbrowser.core.data.Messages
import com.thingsenz.activbrowser.core.data.SettingsStore
import com.thingsenz.activbrowser.core.ui.screenState
import com.thingsenz.activbrowser.core.vault.LockerGate
import com.thingsenz.activbrowser.core.vault.LockerItem
import com.thingsenz.activbrowser.core.vault.LockerKind
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch

/** The stored data behind the address bar and the menu. Everything about open pages is in BrowserState. */
class BrowserViewModel(private val dao: BrowserDao, private val settings: SettingsStore
, adBlocker: AdBlocker, private val gate: LockerGate, private val messages: Messages): ViewModel() {

    private val typed = MutableStateFlow("")

    /** mapLatest drops a search that is still running as soon as you type on. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val suggestions = screenState(
        typed.mapLatest { if (it.isEmpty()) emptyList() else dao.suggest(it)}, emptyList()
    )

    fun onTyped(text: String) {
        typed.value = text.trim()
    }

    val bookmarks = screenState(dao.bookmarks(), emptyList())

    fun addBookmark(url: String, title: String) {
        viewModelScope.launch { dao.saveBookmark(Bookmark(url, title)) }
    }

    fun deleteBookmark(url: String) {
        viewModelScope.launch { dao.deleteBookmark(url) }
    }

    fun togglePin(bookmark: Bookmark) {
        viewModelScope.launch { dao.saveBookmark(bookmark.copy(pinned = !bookmark.pinned)) }
    }

    fun toggleDarkPages() =
        settings.update { it.copy(forceDark = !it.forceDark) }

    val adRules = adBlocker.rules

    fun saveInLocker(activity: Activity, url: String, title: String) {
        viewModelScope.launch {
            gate.enter(activity) {
                it.save(LockerItem(LockerKind.BOOKMARK, title, url = url))
                messages.show("Saved in the Safe Locker.")
            }
        }
    }

}