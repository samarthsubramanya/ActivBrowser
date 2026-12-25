package com.thingsenz.activbrowser.core.session

import android.graphics.Bitmap
import android.view.View
import androidx.collection.mutableIntSetOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.thingsenz.activbrowser.core.data.EngineKind
import com.thingsenz.activbrowser.core.data.PageError
import com.thingsenz.activbrowser.core.data.displayHost
import com.thingsenz.activbrowser.core.engine.EngineSession
import java.util.UUID

/** Everything the UI shows about one tab. Compose redraws whatever reads a changed field. */
class Tab (
    engine: EngineKind,
    val incognito: Boolean = false,
    url: String = "",
    title: String = "",
    group: String? = null,
    val id: String = UUID.randomUUID().toString(),
    val openedBy: Tab? = null
) {
    var engine by mutableStateOf(engine)

    /** Empty means the home page. */
    var url by mutableStateOf(url)
    var title by mutableStateOf(title)
    var group by mutableStateOf(group)


    /** Null while the tab is asleep: restored tabs only load when you open them. */
    var session by mutableStateOf<EngineSession?>(null)

    var loading by mutableStateOf(false)
    var progress by mutableIntStateOf(0)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    var error by mutableStateOf<PageError?>(null)
    var blocked by mutableIntStateOf(0)
    var desktopMode by mutableStateOf(false)
    var thumbnail by mutableStateOf<Bitmap?>(null)

    var fullscreen by mutableStateOf(false)
    var fullscreenView by mutableStateOf<View?>(null)

    var findOpen by mutableStateOf(false)
    var findCurrent by mutableIntStateOf(0)
    var findTotal by mutableIntStateOf(0)

    var lastUsed = 0L

    /** Last address changed from http to https, to notice sites that keep sending us back. */
    var lastUpgrade: String? = null
    var lastUpgradeAt = 0L

    val isHome get() = url.isEmpty()
    val label get() = title.ifBlank { if (isHome) "New Tab" else displayHost(url) }
}