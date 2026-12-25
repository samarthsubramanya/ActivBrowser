package com.thingsenz.activbrowser.core.vault

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val IV_BYTES = 12
private const val TAG_BYTES = 16
private const val CHUNK_BYTES = 256*1024
const val AES_GCM = "AES/GCM/NoPadding"

/**
 * Encrypts with AES-256-GCM, which also detects any change to the data.
 * Every item is tied to its [name], so nobody can swap one encrypted item for another.
 * Plain Java on purpose: it can be tested without a phone.
 */
class Sealer (private val key: SecretKey) {

    /** Result: random IV followed by the encrypted bytes. */
    fun seal(plain: ByteArray, name: String): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(name.toByteArray())
        return cipher.iv + cipher.doFinal(plain)
    }

    /** Throws if the key is wrong or a single bit was changed. */
    fun open(sealed: ByteArray, name: String): ByteArray {
        if (sealed.size < IV_BYTES+TAG_BYTES) throw GeneralSecurityException()
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BYTES*8, sealed,0,IV_BYTES))
        cipher.updateAAD(name.toByteArray())
        return cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
    }

    /**
     * Files are sealed in chunks, so a long video never has to fit in memory.
     * The chunk number and "is last" are part of each name: reordered, missing
     * or cut-off chunks fail to open instead of giving you a damaged file.
     */
    fun sealStream(input: InputStream, output: OutputStream, name: String) {
        val out = DataOutputStream(output)
        var chunk = input.readChunk()
        var index = 0
        while (true) {
            val next = input.readChunk()
            val last = next.isEmpty()
            val sealed = seal(chunk, chunkName(name, index,last))
            out.writeBoolean(last)
            out.writeInt(sealed.size)
            out.write(sealed)
            if (last)
                break
            chunk = next
            index++
        }
        out.flush()
    }

    fun openStream(input: InputStream, output: OutputStream, name: String) {
        val source = DataInputStream(input)
        var index = 0
        do {
            val last = source.readBoolean()
            val size = source.readInt()
            if (size !in IV_BYTES+TAG_BYTES..CHUNK_BYTES+IV_BYTES+TAG_BYTES) throw IOException("Corrupted file")
            val sealed = ByteArray(size)
            source.readFully(sealed)
            output.write(open(sealed, chunkName(name,index,last)))
            index++
        } while(!last)
    }

    /** A full chunk, or less at the end. One read() call may return only part of what we ask for. */
    private fun InputStream.readChunk(): ByteArray {
         val buffer = ByteArray(CHUNK_BYTES)
        var filled = 0
        while (filled < buffer.size) {
            val cnt = read(buffer, filled, buffer.size - filled)
            if (cnt < 0) break
            filled += cnt
        }
        return buffer.copyOf(filled)
    }

    private fun chunkName(name: String, index: Int, last: Boolean) = "$name/$index/$last"


}