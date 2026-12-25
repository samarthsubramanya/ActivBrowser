package com.thingsenz.activbrowser.core.vault

import android.app.Activity
import com.thingsenz.activbrowser.core.data.Messages
import java.security.GeneralSecurityException
import kotlinx.coroutines.CancellationException

/** The only door to the locker for all features. It also decides when to lock again. */
class LockerGate(private val locker: Locker, private val messages: Messages) {

    /** While the locker screen is open, the locker stays open between two actions. */
    private var screenOpen = false

    /** Set while a file picker of the locker covers the app. */
    private var pickerOpen = false

    /**
     * Unlocks if needed, runs [task] and turns every failure into a message.
     * The [activity] is only needed for Android's fingerprint dialog; nobody keeps it.
     */
    suspend fun enter(activity: Activity, task: suspend (Locker) -> Unit) {
        try {
            locker.unlock(activity)
            task(locker)
        } catch (e: CancellationException) {
            throw e
        } catch (e: LockerException) {
            messages.show(e.message.orEmpty())
        } catch (_: GeneralSecurityException) {
            messages.show("This item is damaged and cannot be opened.")
        } catch (e: Exception) {
            messages.show("The locker could not finish: ${e.message}")
        } finally {
            if (!screenOpen) locker.lock()
        }
    }

    fun onScreenOpened() {
        screenOpen = true
    }

    fun onScreenClosed() {
        screenOpen = false
        locker.lock()
    }

    fun onPickerOpened() {
        pickerOpen = true
    }

    fun onAppHidden() {
        if (!pickerOpen) locker.lock()
    }

    fun onAppVisible() {
        pickerOpen = false
    }
}