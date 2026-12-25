package com.thingsenz.activbrowser.core.vault

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

private const val KEYSTORE = "AndroidKeyStore"
private const val ALIAS = "locker"
private const val IV_BYTES = 12

/** A problem we can explain to the user. */
class LockerException(message: String) : Exception(message)

/**
 * Two keys protect the locker:
 *  - the master key encrypts your items. It is stored only in encrypted form;
 *  - the door key encrypts the master key. It never leaves the phone's secure hardware,
 *    which uses it only right after you confirm with fingerprint, face or PIN.
 * So without your confirmation, not even this app can read the locker.
 */
class LockerKey(private val file: File) {

    val exists get() = file.exists()

    suspend fun unlock(activity: Activity): SecretKey {
        if (!activity.getSystemService(KeyguardManager::class.java).isDeviceSecure) {
            throw LockerException("Set a screen lock (PIN, pattern or password) on this phone first.")
        }
        return try {
            if (exists) openMasterKey(activity) else createMasterKey(activity)
        } catch (_: KeyPermanentlyInvalidatedException) {
            throw LockerException("The phone's screen lock was removed, so this locker can't be opened any more.")
        }
    }

    private suspend fun createMasterKey(activity: Activity): SecretKey {
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, createDoorKey())
        val confirmed = confirm(activity, "Create your Safe Locker", cipher)
        val master = ByteArray(32).also { SecureRandom().nextBytes(it) }
        write(confirmed.iv + confirmed.doFinal(master))
        return SecretKeySpec(master, "AES")
    }

    private suspend fun openMasterKey(activity: Activity): SecretKey {
        val saved = file.readBytes()
        val doorKey = keyStore().getKey(ALIAS, null) as? SecretKey
            ?: throw LockerException("The locker's key is missing on this phone.")
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, doorKey, GCMParameterSpec(128, saved, 0, IV_BYTES))
        val confirmed = confirm(activity, "Open your Safe Locker", cipher)
        return SecretKeySpec(confirmed.doFinal(saved, IV_BYTES, saved.size - IV_BYTES), "AES")
    }

    private fun createDoorKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            // 0 seconds: every single use needs its own confirmation.
            .setUserAuthenticationParameters(
                0, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
            )
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply { init(spec) }.generateKey()
    }

    /** Losing this file means losing the locker, so a crash must never leave it half written. */
    private fun write(bytes: ByteArray) {
        file.parentFile?.mkdirs()
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(bytes)
            atomic.finishWrite(stream)
        } catch (e: Exception) {
            atomic.failWrite(stream)
            throw e
        }
    }

    fun destroy() {
        file.delete()
        keyStore().deleteEntry(ALIAS)
    }

    private fun keyStore() = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    /** Shows Android's own fingerprint, face or PIN dialog and returns the now usable cipher. */
    private suspend fun confirm(activity: Activity, title: String, cipher: Cipher): Cipher =
        suspendCancellableCoroutine { waiting ->
            val cancel = CancellationSignal()
            waiting.invokeOnCancellation { cancel.cancel() }
            BiometricPrompt.Builder(activity)
                .setTitle(title)
                .setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
                .build()
                .authenticate(
                    BiometricPrompt.CryptoObject(cipher), cancel, activity.mainExecutor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            val usable = result.cryptoObject?.cipher
                            if (usable != null) waiting.resume(usable)
                            else waiting.resumeWithException(LockerException("The phone did not confirm it was you."))
                        }

                        override fun onAuthenticationError(code: Int, message: CharSequence) {
                            if (waiting.isActive) waiting.resumeWithException(LockerException(message.toString()))
                        }
                    },
                )
        }
}