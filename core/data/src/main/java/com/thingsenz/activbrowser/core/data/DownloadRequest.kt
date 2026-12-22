package com.thingsenz.activbrowser.core.data

import java.io.InputStream

class DownloadRequest (
    val url: String,
    val fileName: String,
    val mimeType: String?,
    val userAgent: String? = null,
    val cookies: String? = null,
    /** GeckoView hands over the open response; WebView only gives us the address. */
    val body: InputStream? = null,
)