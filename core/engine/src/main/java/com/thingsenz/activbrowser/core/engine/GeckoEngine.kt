package com.thingsenz.activbrowser.core.engine

import android.content.Context
import android.util.Log
import com.thingsenz.activbrowser.core.adblock.AdBlocker
import com.thingsenz.activbrowser.core.data.hostOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.WebExtension
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val EXTENSION_URL = "resource://android/assets/companion/" // the last slash is required
private const val EXTENSION_ID = "companion@activbrowser"

/** Must match connectNative("browser") in the extension's scripts. */
const val EXTENSION_CHANNEL = "browser"

/**
 * The one Gecko runtime of the app, plus the companion extension that
 * gives us ad blocking, dark pages and reader mode.
 */
class GeckoEngine (context: Context, private val adBlocker: AdBlocker, private val scope: CoroutineScope) {

    val runtime: GeckoRuntime = GeckoRuntime.create(
        context,
        GeckoRuntimeSettings.Builder()
            .automaticFontSizeAdjustment(false)
            .contentBlocking(
                ContentBlocking.Settings.Builder()
                    .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.STRICT)
                    .antiTracking(ContentBlocking.AntiTracking.STRICT)
                    .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
                    .safeBrowsing(ContentBlocking.SafeBrowsing.DEFAULT)
                    .build()
            ).build()
    )

    /** Completes with null if the extension could not start; browsing still works then. */
    val extension = CompletableDeferred<WebExtension?>()
    val sessions = mutableSetOf<GeckoPageSession>()

    init {
        scope.launch {
            val installed = runCatching {
                val controller = runtime.webExtensionController
                val builtIn = checkNotNull(controller.ensureBuiltIn(EXTENSION_URL,EXTENSION_ID).await())
                controller.setAllowedInPrivateBrowsing(builtIn, true).await()
            }.onFailure { Log.e("GeckoEngine", "The companion extension did not start", it) }.getOrNull()
            installed?.setMessageDelegate(BackgroundConnection(), EXTENSION_CHANNEL)
            extension.complete(installed)
        }
    }

    //background.js
    private inner class BackgroundConnection : WebExtension.MessageDelegate, WebExtension.PortDelegate {
        private var current: WebExtension.Port? = null
        private var sendingRules: Job? = null

        override fun onConnect(p0: WebExtension.Port) {
            p0.setDelegate(this)
            current = p0
            sendingRules?.cancel()
            sendingRules = scope.launch {
                adBlocker.rules.filterNotNull().collect { rules ->
                    p0.postMessage(JSONObject()
                        .apply {
                            put("hosts", JSONArray(rules.list.hosts))
                            put("off", JSONArray(rules.offHosts))
                            put("enabled", rules.enabled)
                        })
                }
            }
        }

        override fun onPortMessage(p0: Any, p1: WebExtension.Port) {
            val page = (p0 as? JSONObject)?.optString("page") ?: return
            sessions.filter { hostOf(it.currentUrl) == page }.forEach { it.events.onBlocked(1) }
        }

        override fun onDisconnect(p0: WebExtension.Port) {
            // On the very first start the extension connects twice, and the old connection closes last.
            if (current == p0) sendingRules?.cancel()
        }

    }


}

/** Lets us use Gecko's callbacks as normal suspend functions. Call on the main thread. */
suspend fun <T> GeckoResult<T>.await(): T? = suspendCancellableCoroutine { waiting ->
    accept({waiting.resume(it)}, {waiting.resumeWithException(it ?: RuntimeException("Gecko failed"))})
}