package com.thingsenz.activbrowser.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thingsenz.activbrowser.core.adblock.AdBlocker
import com.thingsenz.activbrowser.core.data.BrowserDao
import com.thingsenz.activbrowser.core.data.Messages
import com.thingsenz.activbrowser.core.data.Settings
import com.thingsenz.activbrowser.core.data.SettingsStore
import com.thingsenz.activbrowser.core.ui.screenState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val store: SettingsStore,
    private val dao: BrowserDao,
    private val adBlocker: AdBlocker,
    private val messages: Messages,
    /** An engine may remember things about a site too. This module does not need to know which one. */
    private val forgetInEngine: (host: String) -> Unit,
) : ViewModel() {

    val settings = store.flow
    val siteRules = screenState(dao.siteRules(), emptyList())

    fun update(change: (Settings) -> Settings) = store.update(change)

    fun deleteSiteRule(host: String) {
        viewModelScope.launch { dao.deleteSiteRule(host) }
        forgetInEngine(host)
    }

    fun updateBlockList() {
        viewModelScope.launch {
            messages.show(
                try {
                    "The list now has ${adBlocker.update()} domains."
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    "Could not update the list: ${e.message}"
                }
            )
        }
    }
}