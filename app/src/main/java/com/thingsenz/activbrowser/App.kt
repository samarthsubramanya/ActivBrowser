package com.thingsenz.activbrowser

import android.app.Application
import com.thingsenz.activbrowser.core.adblock.AdBlocker
import com.thingsenz.activbrowser.core.data.Downloads
import com.thingsenz.activbrowser.core.data.Messages
import com.thingsenz.activbrowser.core.data.Settings
import com.thingsenz.activbrowser.core.data.SettingsStore
import com.thingsenz.activbrowser.core.data.openDatabase
import com.thingsenz.activbrowser.core.engine.Gecko
import com.thingsenz.activbrowser.core.vault.Locker
import com.thingsenz.activbrowser.core.vault.LockerGate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class App : Application() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val settings by lazy { SettingsStore(this, scope) }

    val dao by lazy { openDatabase(this) }

    val adBlocker by lazy { AdBlocker(this,dao, settings, scope) }

    val messages = Messages()

    val gecko by lazy { Gecko(this, adBlocker, scope) }

    val downloads by lazy { Downloads(this, scope) }

    val locker by lazy { Locker(this,dao) }

    val lockerGate by lazy { LockerGate(locker, messages) }

}


//TODO(koin)
//TODO(PDF)
//TODO(Adaptive)