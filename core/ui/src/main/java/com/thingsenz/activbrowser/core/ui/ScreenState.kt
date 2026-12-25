package com.thingsenz.activbrowser.core.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/**
 * Turns a flow into state for a screen. It runs only while a screen is watching,
 * plus five seconds, so a quick look at another screen does not start the query again.
 */
fun <T> ViewModel.screenState(flow: Flow<T>, initial: T): StateFlow<T>  =
    flow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)