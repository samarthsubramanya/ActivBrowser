package com.thingsenz.activbrowser.feature.locker

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thingsenz.activbrowser.core.data.Messages
import com.thingsenz.activbrowser.core.vault.Locker
import com.thingsenz.activbrowser.core.vault.LockerGate
import com.thingsenz.activbrowser.core.vault.LockerItem
import kotlinx.coroutines.launch

/** Every function that may have to unlock borrows the activity for the fingerprint dialog. */
class LockerViewModel(
    private val locker: Locker,
    private val gate: LockerGate,
    private val messages: Messages,
) : ViewModel() {

    /** Null while locked. */
    val items = locker.items
    val exists get() = locker.exists

    private fun withLocker(activity: Activity, task: suspend (Locker) -> Unit) {
        viewModelScope.launch { gate.enter(activity, task) }
    }

    fun onOpened(activity: Activity) {
        gate.onScreenOpened()
        unlock(activity)
    }

    fun onClosed() = gate.onScreenClosed()

    /** The file picker covers our app, which must not lock the locker. */
    fun onPickerOpened() = gate.onPickerOpened()

    fun unlock(activity: Activity) = withLocker(activity) { }

    fun save(activity: Activity, item: LockerItem) = withLocker(activity) { it.save(item) }

    fun delete(activity: Activity, item: LockerItem) = withLocker(activity) { it.delete(item) }

    fun addFile(activity: Activity, file: Uri) = withLocker(activity) { it.addFile(file) }

    fun exportFile(activity: Activity, item: LockerItem, target: Uri) = withLocker(activity) {
        it.exportFile(item, target)
        messages.show("Saved a readable copy.")
    }

    /** The screen keeps the picture, so it disappears together with the dialog. */
    suspend fun preview(activity: Activity, item: LockerItem): Bitmap? {
        var picture: Bitmap? = null
        gate.enter(activity) { picture = it.preview(item) }
        return picture
    }

    fun destroy() {
        viewModelScope.launch {
            locker.destroy()
            messages.show("The Safe Locker is destroyed.")
        }
    }
}