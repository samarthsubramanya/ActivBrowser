package com.thingsenz.activbrowser.core.engine

import android.annotation.SuppressLint
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature
import java.util.UUID

private const val PREFIX = "incognito-"

/**
 * Throw-away cookie and storage area for private WebView tabs.
 * GeckoView has private mode built in; WebView does not, so we give private tabs
 * their own profile and delete it. Call everything on the main thread.
 */
object IncognitoProfile {

    private var name: String? = null

    /** Old WebView versions would silently mix private and normal cookies. */
    val isSupported get() = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    /** All private tabs share one profile, so a login works across them. */
    fun current(): String = name ?: (PREFIX + UUID.randomUUID()).also { name = it }

    /** The last private tab was closed: empty the profile and never use it again. */
    @SuppressLint("RequiresFeature")
    fun end() {
        val ended = name ?: return
        name = null
        ProfileStore.getInstance().getProfile(ended)?.run {
            cookieManager.removeAllCookies(null)
            webStorage.deleteAllData()
            geolocationPermissions.clearAll()
        }
    }

    /** WebView refuses to delete a profile it used in this run, so the folders go at the next start. */
    @SuppressLint("RequiresFeature")
    fun deleteLeftovers() {
        if (!isSupported) return
        val store = ProfileStore.getInstance()
        store.allProfileNames.filter { it.startsWith(PREFIX) && it != name }.forEach {
            runCatching { store.deleteProfile(it) }
        }
    }

}