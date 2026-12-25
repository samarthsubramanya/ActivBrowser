package com.thingsenz.activbrowser.core.session

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.CAMERA
import android.Manifest.permission.RECORD_AUDIO
import android.content.pm.PackageManager.PERMISSION_GRANTED
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import com.thingsenz.activbrowser.core.data.BrowserDao
import com.thingsenz.activbrowser.core.data.SiteFeature
import com.thingsenz.activbrowser.core.data.SiteRule
import com.thingsenz.activbrowser.core.data.decision
import com.thingsenz.activbrowser.core.data.with
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Two doors must open before a site can use the camera, microphone or location:
 * the user's decision for that site, and Android's own permission for our app.
 */
class SitePermissions(private val activity: ComponentActivity, private val dao: BrowserDao) {

    /** Decisions made in private tabs. Never written to disk. */
    private val incognitoRules = mutableMapOf<String, SiteRule>()

    private var androidAnswer: CompletableDeferred<Unit>? = null
    private val launcher = activity.registerForActivityResult(RequestMultiplePermissions()) {
        androidAnswer?.complete(Unit)
    }

    // One question at a time, also when two tabs ask at once.
    private val lock = Mutex()

    suspend fun request(
        host: String, features: Set<SiteFeature>, incognito: Boolean, askUser: suspend () -> Boolean,
    ): Boolean = lock.withLock {
        val rule = find(host, incognito)
        val decisions = features.map { rule.decision(it) }
        val allowed = when {
            decisions.any { it == false } -> false
            decisions.all { it == true } -> true
            else -> askUser().also { save(features.fold(rule) { r, f -> r.with(f, it) }, incognito) }
        }
        allowed && features.all { askAndroid(it) }
    }

    fun forgetIncognito() = incognitoRules.clear()

    private suspend fun find(host: String, incognito: Boolean): SiteRule =
        if (incognito) incognitoRules[host] ?: SiteRule(host)
        else dao.siteRules().first().firstOrNull { it.host == host } ?: SiteRule(host)

    private suspend fun save(rule: SiteRule, incognito: Boolean) {
        if (incognito) incognitoRules[rule.host] = rule else dao.saveSiteRule(rule)
    }

    private suspend fun askAndroid(feature: SiteFeature): Boolean {
        // Approximate location is enough; the user may refuse the precise one.
        val permissions = when (feature) {
            SiteFeature.CAMERA -> listOf(CAMERA)
            SiteFeature.MICROPHONE -> listOf(RECORD_AUDIO)
            SiteFeature.LOCATION -> listOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION)
        }
        fun granted() = permissions.any { activity.checkSelfPermission(it) == PERMISSION_GRANTED }
        if (!granted()) {
            val answer = CompletableDeferred<Unit>()
            androidAnswer = answer
            launcher.launch(permissions.toTypedArray())
            answer.await()
        }
        return granted()
    }
}