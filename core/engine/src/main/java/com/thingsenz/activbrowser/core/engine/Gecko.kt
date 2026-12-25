package com.thingsenz.activbrowser.core.engine

import android.content.Context
import com.thingsenz.activbrowser.core.adblock.AdBlocker
import kotlinx.coroutines.CoroutineScope
import org.mozilla.geckoview.StorageController
import java.io.File

/** Starts GeckoView on first use, so someone who only uses WebView never pays for it. */
class Gecko(private val context: Context, private val adBlocker: AdBlocker, private val scope: CoroutineScope) {

    private val marker = File(context.filesDir, "gecko-used")

    val engine by lazy {
        marker.createNewFile()
        GeckoEngine(context, adBlocker, scope)
    }

    /** For clearing data: starts Gecko only if it ever ran on this phone and so may have stored something. */
    val engineIfUsed get() = if (marker.exists()) engine else null

    /** Gecko also remembers location decisions by itself. */
    fun forgetSite(host: String) {
        engineIfUsed?.runtime?.storageController?.clearDataFromHost(host, StorageController.ClearFlags.PERMISSIONS)
    }
}