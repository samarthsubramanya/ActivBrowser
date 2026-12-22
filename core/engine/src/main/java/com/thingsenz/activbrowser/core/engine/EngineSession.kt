package com.thingsenz.activbrowser.core.engine

import android.graphics.Bitmap
import android.view.View
import com.thingsenz.activbrowser.core.data.EngineKind
import com.thingsenz.activbrowser.core.data.PageStyle

/**
 * One open web page in some engine. The rest of the app only knows this interface,
 * which is what makes the engines interchangeable.
 */
interface EngineSession {

    val kind: EngineKind
    val view: View

    fun load(url: String)
    fun goBack()
    fun goForward()
    fun reload()
    fun stop()

    /** Finds [text]; calling it again with the same text moves to the next match. */
    fun find(text: String, forward: Boolean = true)
    fun clearFind()

    fun setDesktopMode(on: Boolean)
    fun applyStyle(style: PageStyle)
    fun exitFullScreen()

    /** Background tabs are paused to save battery. */
    fun setActive(active: Boolean)

    /** Article as JSON (see page.js), or null if the page is not an article. */
    suspend fun readArticle(): String?
    suspend fun screenshot(): Bitmap?
    fun close()

}