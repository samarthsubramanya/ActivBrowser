package com.thingsenz.activbrowser.core.vault

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class SealerTest {
    private fun newSealer() = Sealer(KeyGenerator.getInstance("AES").apply { init(256) }.generateKey())
    private val sealer = newSealer()
    private val text = "my secret".toByteArray()

    private fun sealFile(data: ByteArray) =
        ByteArrayOutputStream().also { sealer.sealStream(data.inputStream(), it, "file") }.toByteArray()

    private fun openFile(sealed: ByteArray, name: String = "file") =
        ByteArrayOutputStream().also { sealer.openStream(sealed.inputStream(), it, name) }.toByteArray()

    @Test
    fun opensWhatItSealed() {
        val sealed = sealer.seal(text, "a")
        assertArrayEquals(text, sealer.open(sealed, "a"))
        assertFalse(String(sealed, Charsets.ISO_8859_1).contains("secret"))
        assertFalse("same input must look different each time", sealed.contentEquals(sealer.seal(text, "a")))
    }

    @Test
    fun refusesChangedMovedOrForeignData() {
        val sealed = sealer.seal(text, "a")
        val changed = sealed.clone().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }
        assertThrows(GeneralSecurityException::class.java) { sealer.open(changed, "a") }
        assertThrows(GeneralSecurityException::class.java) { sealer.open(sealed, "b") }
        assertThrows(GeneralSecurityException::class.java) { newSealer().open(sealed, "a") }
        assertThrows(GeneralSecurityException::class.java) { sealer.open(ByteArray(3), "a") }
    }

    @Test
    fun filesOfEverySize() {
        val chunk = 256 * 1024
        for (size in listOf(0, 1, chunk - 1, chunk, chunk + 1, 3 * chunk)) {
            val data = Random.nextBytes(size)
            assertArrayEquals("size $size", data, openFile(sealFile(data)))
        }
    }

    @Test
    fun noticesCutOffFiles() {
        val sealed = sealFile(Random.nextBytes(600 * 1024))
        val firstChunk = 1 + 4 + 12 + 256 * 1024 + 16
        assertThrows(IOException::class.java) { openFile(sealed.copyOf(firstChunk)) }
        // Pretending that the first chunk is the last one must fail too.
        val faked = sealed.copyOf(firstChunk).also { it[0] = 1 }
        assertThrows(GeneralSecurityException::class.java) { openFile(faked) }
    }
}