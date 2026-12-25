package com.thingsenz.activbrowser.core.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.view.Display
import androidx.core.content.contentValuesOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import kotlin.jvm.Throws

private val FOLDER = Environment.DIRECTORY_DOWNLOADS+"/ActivBrowser/"
private const val MAX_REDIRECTS = 10

data class DownloadedFile(val uri: Uri, val name: String, val size: Long, val mimeType: String?, val addedAt: Long)

data class ActiveDownload(val name: String,  val received: MutableStateFlow<Long> = MutableStateFlow(0L), var job: Job? = null )

/**
 * Saves files to Download/ActivBrowser. Needs no storage permission, because
 * Android lets an app manage the files it added itself.
 *
 * ponytail: downloads stop if Android kills the app, and cannot be resumed.
 * Move [start] into a foreground service if you often download large files.
 */
class Downloads (private val context: Context, private val scope: CoroutineScope) {

    private val _active = MutableStateFlow(emptyList<ActiveDownload>())
    val active = _active.asStateFlow()

    fun start(request: DownloadRequest, onFinished: (message: String) -> Unit) {
        val download = ActiveDownload(request.fileName)
        _active.update { it + download }
        download.job = scope.launch {
            try {
                withContext(Dispatchers.IO) {save(request,download)}
                onFinished("Downloaded ${request.fileName}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onFinished("Download failed: ${e.message ?: "connection lost"}")
            } finally {
                _active.update { it - download }
            }
        }
    }

    private suspend fun save(request: DownloadRequest, download: ActiveDownload) {
        val resolver = context.contentResolver
        (request.body ?: open(request)).use { inputStream ->
            val file = resolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                contentValuesOf(
                    MediaStore.Downloads.DISPLAY_NAME to request.fileName,
                    MediaStore.Downloads.MIME_TYPE to request.mimeType,
                    MediaStore.Downloads.RELATIVE_PATH to FOLDER,
                    MediaStore.Downloads.IS_PENDING to 1
                )
            ) ?: throw IOException("No storage available")
            try {
                val output = resolver.openOutputStream(file) ?: throw IOException("Cannot write the file")
                output.use {
                    val buff = ByteArray(54*1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = inputStream.read(buff)
                        if (count<0) break
                        it.write(buff, 0,count)
                        download.received.value += count
                    }
                }
                resolver.update(file, contentValuesOf(MediaStore.Downloads.IS_PENDING to 0), null,null)
            } catch (e: Throwable) {
                resolver.delete(file,null,null)
                throw e
            }
        }
    }


    /** WebView only tells us the address, so fetch it again with the page's cookies. */
    private fun open(request: DownloadRequest): InputStream {
        if (request.url.startsWith("data:")) return decodeDataUrl(request.url)
        var url = request.url
        repeat(MAX_REDIRECTS) {
            if (!isWebURL(url)) throw IOException("Unsupported address")
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 20_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = false
            request.userAgent?.let { connection.setRequestProperty("User-Agent",it) }
            if (hostOf(url) == hostOf(request.url)) {
                request.cookies?.let { connection.setRequestProperty("Cookie",it) }
            }
            when (val code = connection.responseCode) {
                in 200..299 -> return connection.getInputStream()
                in 300..399 -> {
                    val next = connection.getHeaderField("Location")
                    connection.disconnect()
                    url = URL(URL(url), next ?: throw IOException("Broken redirect")).toString()
                }
                else -> {
                    connection.disconnect()
                    throw IOException("The server answrered $code")
                }
            }
        }
        throw IOException("Too many redirects")
    }

    private fun decodeDataUrl(url: String): InputStream {
        val header = url.substringBefore(',')
        val data = url.substringAfter(',',"")
        val bytes = try {
            if (header.startsWith(";base64")) Base64.decode(URLDecoder.decode(data.replace("+","%2B"),"UTF-8"),
                Base64.DEFAULT)
            else URLDecoder.decode(data, "UTF-8").toByteArray()
        } catch (e: IllegalArgumentException) {
            throw IOException("Damaged data",e)
        }
        return ByteArrayInputStream(bytes)
    }


    suspend fun list(): List<DownloadedFile> = withContext(Dispatchers.IO) {
        val columns = arrayOf(
            MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME, MediaStore.Downloads.SIZE,
            MediaStore.Downloads.MIME_TYPE, MediaStore.Downloads.DATE_ADDED
        )
        val files = mutableListOf<DownloadedFile>()
        context.contentResolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI, columns,
            "${MediaStore.Downloads.RELATIVE_PATH} = ?", arrayOf(FOLDER),
            "${MediaStore.Downloads.DATE_ADDED} DESC"
        )?.use { row ->
            while (row.moveToNext()) files += DownloadedFile(
                uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, row.getLong(0)),
                name = row.getString(1), size = row.getLong(2), mimeType = row.getString(3),
                addedAt = row.getLong(4)*1000
            )
        }
        files
    }

    suspend fun delete(file: DownloadedFile) = withContext(Dispatchers.IO) {
        context.contentResolver.delete(file.uri, null, null)
    }

}