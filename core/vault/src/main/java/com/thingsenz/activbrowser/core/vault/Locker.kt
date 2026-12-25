package com.thingsenz.activbrowser.core.vault

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.thingsenz.activbrowser.core.data.BrowserDao
import com.thingsenz.activbrowser.core.data.LockerRow
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val MAX_PREVIEW_BYTES = 30L * 1024 * 1024

enum class LockerKind(val label: String) { PASSWORD("Passwords"), BOOKMARK("Bookmarks"), NOTE("Notes"), FILE("Files") }

data class LockerItem(
    val kind: LockerKind,
    val title: String,
    val url: String = "",
    val user: String = "",
    /** The password or the text of a note. */
    val secret: String = "",
    val mimeType: String = "",
    val size: Long = 0,
    val id: String = UUID.randomUUID().toString(),
) {
    fun toJson(): String = JSONObject()
        .put("kind", kind.name).put("title", title).put("url", url).put("user", user)
        .put("secret", secret).put("mimeType", mimeType).put("size", size).toString()

    companion object {
        fun fromJson(id: String, json: String): LockerItem = JSONObject(json).run {
            LockerItem(
                LockerKind.valueOf(getString("kind")), getString("title"), getString("url"), getString("user"),
                getString("secret"), getString("mimeType"), getLong("size"), id,
            )
        }
    }
}

/** The open or closed locker. While closed, the master key is not in memory. */
class Locker(private val context: Context, private val dao: BrowserDao) {

    private val folder = File(context.filesDir, "locker")
    private val key = LockerKey(File(folder, "master.key"))
    private var sealer: Sealer? = null

    private val _items = MutableStateFlow<List<LockerItem>?>(null)

    /** Null while locked. */
    val items = _items.asStateFlow()

    val exists get() = key.exists

    suspend fun unlock(activity: Activity) {
        if (_items.value != null) return
        val open = Sealer(key.unlock(activity))
        val loaded = withContext(Dispatchers.Default) {
            // A single damaged record must not block access to all others.
            dao.lockerRows().mapNotNull { row ->
                runCatching { LockerItem.fromJson(row.id, String(open.open(row.payload, row.id))) }.getOrNull()
            }
        }
        sealer = open
        _items.value = loaded.sortedBy { it.title.lowercase() }
    }

    fun lock() {
        sealer = null
        _items.value = null
    }

    private fun openSealer() = sealer ?: throw LockerException("The locker is closed.")

    suspend fun save(item: LockerItem) {
        val sealed = openSealer().seal(item.toJson().toByteArray(), item.id)
        dao.saveLockerRow(LockerRow(item.id, sealed))
        _items.update { items -> items?.let { old -> (old.filter { it.id != item.id } + item).sortedBy { it.title.lowercase() } } }
    }

    suspend fun delete(item: LockerItem) {
        dao.deleteLockerRow(item.id)
        withContext(Dispatchers.IO) { fileOf(item).delete() }
        _items.update { items -> items?.filter { it.id != item.id } }
    }

    /** Encrypts a copy of the file. The original stays where it is. */
    suspend fun addFile(source: Uri): LockerItem {
        val sealer = openSealer()
        val resolver = context.contentResolver
        val item = withContext(Dispatchers.IO) {
            var name = "File"
            var size = 0L
            resolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst()) {
                    name = it.getString(0) ?: name
                    size = it.getLong(1)
                }
            }
            val item = LockerItem(LockerKind.FILE, name, mimeType = resolver.getType(source).orEmpty(), size = size)
            folder.mkdirs()
            val target = fileOf(item)
            try {
                val input = resolver.openInputStream(source) ?: throw IOException("Cannot read the file")
                input.use { from -> target.outputStream().buffered().use { sealer.sealStream(from, it, item.id) } }
                // Read it back before anyone deletes the original.
                target.inputStream().buffered().use { sealer.openStream(it, NoOutput, item.id) }
            } catch (e: Throwable) {
                target.delete()
                throw e
            }
            item
        }
        save(item)
        return item
    }

    suspend fun exportFile(item: LockerItem, target: Uri) {
        val sealer = openSealer()
        withContext(Dispatchers.IO) {
            val output = context.contentResolver.openOutputStream(target) ?: throw IOException("Cannot write the file")
            output.use { out -> fileOf(item).inputStream().buffered().use { sealer.openStream(it, out, item.id) } }
        }
    }

    /** Opens a picture in memory only; nothing readable touches the disk. */
    suspend fun preview(item: LockerItem): Bitmap? {
        if (!item.mimeType.startsWith("image/") || item.size > MAX_PREVIEW_BYTES) return null
        val sealer = openSealer()
        return withContext(Dispatchers.IO) {
            val bytes = ByteArrayOutputStream()
            fileOf(item).inputStream().buffered().use { sealer.openStream(it, bytes, item.id) }
            val data = bytes.toByteArray()
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, options)
            var shrink = 1 // a 100-megapixel photo would not fit in memory
            while (maxOf(options.outWidth, options.outHeight) / shrink > 2048) shrink *= 2
            BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = shrink })
        }
    }

    /** Deletes the key first: from then on, everything left is unreadable noise. */
    suspend fun destroy() {
        lock()
        withContext(Dispatchers.IO) {
            key.destroy()
            folder.deleteRecursively()
        }
        dao.clearLocker()
    }

    private fun fileOf(item: LockerItem) = File(folder, item.id)

    private object NoOutput : java.io.OutputStream() {
        override fun write(byte: Int) {}
        override fun write(bytes: ByteArray, offset: Int, length: Int) {}
    }
}