package com.thingsenz.activbrowser.core.adblock

import android.content.Context
import com.thingsenz.activbrowser.core.data.BrowserDao
import com.thingsenz.activbrowser.core.data.SettingsStore
import com.thingsenz.activbrowser.core.data.hostOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val LIST_URL =
    "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=nohtml&showintro=0&mimetype=plaintext"
private const val MIN_EXPECTED_HOSTS = 500

/**
 * Decides which requests to block. Both engines read the same [rules]:
 * WebView through [shouldBlock], GeckoView through the companion extension.
 */
class AdBlocker (
    private val context: Context,
    dao: BrowserDao,
    settings: SettingsStore,
    scope: CoroutineScope
) {


    data class Rules(
        val list: HostList,
        val offHosts: Set<String>,
        val enabled: Boolean
    )

    private val downloaded = File(context.filesDir, "hosts.txt")
    private val list = MutableStateFlow<HostList?>(null)

    /** Null until the list has been read from disk. */
    val rules: StateFlow<Rules?> = combine(
        list.filterNotNull(),
        dao.siteRules().map { rules -> rules.filter { it.adBlockOff }.map { it.host }.toSet() },
        settings.flow.filterNotNull().map { it.adBlock }
    ) {list,off,enabled -> Rules(list,off,enabled) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** Waits until blocking works, so the first page load is covered too. */
    suspend fun awaitReady() {
        if (list.value == null)
            list.value = withContext(Dispatchers.IO) {
                val stream = if (downloaded.exists()) downloaded.inputStream() else context.assets.open("hosts.txt")
                stream.bufferedReader().useLines { HostList.parse(it) }
            }
        rules.filterNotNull().first()
    }

    /** Called by WebView on a background thread for every single request. */
    fun shouldBlock(reqUrl: String, pageHost: String?): Boolean {
        val rules = rules.value ?: return false
        if(!rules.enabled || pageHost == null || pageHost in rules.offHosts) return false
        val host = hostOf(reqUrl) ?: return false
        val firstParty = host == pageHost || host.endsWith(".$pageHost")
        return !firstParty && rules.list.matches(host)
    }

    /** Downloads a fresh list. Returns the number of domains, or throws. */
    suspend fun update(): Int = withContext(Dispatchers.IO) {
        val connection = URL(LIST_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        val text = try {
            connection.getInputStream().bufferedReader().readText()
        } finally {
            connection.disconnect()
        }
        val fresh = HostList.parse(text.lineSequence())
        check(fresh.hosts.size >= MIN_EXPECTED_HOSTS) {
            "The downloaded list looks broken"
        }
        downloaded.writeText(fresh.hosts.joinToString("\n"))
        list.value = fresh
        fresh.hosts.size
    }

}