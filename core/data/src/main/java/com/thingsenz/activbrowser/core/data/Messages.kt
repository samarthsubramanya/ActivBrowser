package com.thingsenz.activbrowser.core.data

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/** Short texts for the user. Any module can send one; the app shows them in a single place. */
class Messages {

    private val channel = Channel<String>(Channel.BUFFERED)
    val flow = channel.receiveAsFlow()

    fun show(text: String) {
        channel.trySend(text)
    }

}