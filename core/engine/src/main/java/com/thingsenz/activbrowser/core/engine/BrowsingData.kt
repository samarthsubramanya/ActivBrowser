package com.thingsenz.activbrowser.core.engine

import android.content.Context
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.suspendCancellableCoroutine
import org.mozilla.geckoview.StorageController
import kotlin.coroutines.resume

/** Erases what the engines stored. Close all tabs first, or pages may write new data. */
suspend fun clearEngineData(context: Context, gecko: GeckoEngine?) {
    clearWebView(context)
    gecko?.runtime?.storageController?.clearData(StorageController.ClearFlags.ALL)?.await()
}

private suspend fun clearWebView(context: Context) {
    val cookies = CookieManager.getInstance()
    suspendCancellableCoroutine { waiting -> cookies.removeAllCookies { waiting.resume(Unit) } }
    cookies.flush()

    if (WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
        suspendCancellableCoroutine { waiting -> WebStorageCompat.deleteBrowsingData(WebStorage.getInstance()) {waiting.resume(
            Unit)} }
    } else {
        WebStorage.getInstance().deleteAllData()
        WebView(context).run {
            clearCache(true)
            destroy()
        }
    }
    GeolocationPermissions.getInstance().clearAll()
    WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
}