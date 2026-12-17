package com.thingsenz.activbrowser

import android.app.Application
import com.thingsenz.activbrowser.core.data.Settings
import com.thingsenz.activbrowser.core.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class App : Application() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val settings by lazy { SettingsStore(this, scope) }

}
