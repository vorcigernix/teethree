package com.example.teethree.data

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** Where a picture in a message lives, decided the way T3 Code's web client decides it. */
sealed interface MessageImageSource {
    /** On the web, fetched as it is. */
    data class Web(val url: String) : MessageImageSource

    /** Written into the message itself, as a `data:image/…` URI. */
    data class Inline(val uri: String) : MessageImageSource

    /**
     * A file on the machine the agent runs on: an absolute path, or one relative to the thread's
     * workspace. It never loads directly, only through a link the server signs for it.
     */
    data class HostFile(val path: String) : MessageImageSource

    /** Not loaded: a context reference, another scheme, a home or network path. */
    data object Blocked : MessageImageSource
}

private val uriScheme = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")
private val windowsDrive = Regex("^[A-Za-z]:[\\\\/]")
private val slashWindowsDrive = Regex("^/[A-Za-z]:[\\\\/]")
private val videoExtensions = setOf("mp4", "m4v", "mov", "webm", "mkv", "avi", "ogv")
private val audioExtensions =
    setOf("mp3", "wav", "ogg", "oga", "flac", "aac", "m4a", "opus", "aiff", "weba")

fun classifyMessageImage(destination: String): MessageImageSource {
    val trimmed = destination.trim()
    val source =
        if (trimmed.length >= 2 && trimmed.startsWith("<") && trimmed.endsWith(">"))
            trimmed.substring(1, trimmed.length - 1)
        else trimmed
    if (source.isEmpty() || source.startsWith("#") || source.startsWith("?"))
        return MessageImageSource.Blocked
    val lower = source.lowercase()
    when {
        lower.startsWith("http://") || lower.startsWith("https://") ->
            return MessageImageSource.Web(source)
        source.startsWith("//") -> return MessageImageSource.Web("https:$source")
        lower.startsWith("data:") ->
            return if (lower.startsWith("data:image/")) MessageImageSource.Inline(source)
            else MessageImageSource.Blocked
    }
    val written =
        if (lower.startsWith("file:")) fileUrlPath(source) ?: return MessageImageSource.Blocked
        else decodePercent(source.substringBefore('#').substringBefore('?'))
    val path = if (slashWindowsDrive.containsMatchIn(written)) written.substring(1) else written
    return when {
        path.isEmpty() -> MessageImageSource.Blocked
        // A network share: rendering is not a click, so nothing loads from one.
        path.startsWith("//") || path.startsWith("\\\\") -> MessageImageSource.Blocked
        path.startsWith("/") || windowsDrive.containsMatchIn(path) ->
            MessageImageSource.HostFile(path)
        uriScheme.containsMatchIn(path) || path.startsWith("~") -> MessageImageSource.Blocked
        else -> MessageImageSource.HostFile(path)
    }
}

/** Video and audio stay words for now; anything else is tried as a picture. */
fun MessageImageSource.isPicture(): Boolean {
    val path =
        when (this) {
            is MessageImageSource.Web -> url.substringBefore('#').substringBefore('?')
            is MessageImageSource.HostFile -> path
            is MessageImageSource.Inline -> return true
            MessageImageSource.Blocked -> return false
        }
    val extension = path.substringAfterLast('/').substringAfterLast('\\')
        .substringAfterLast('.', "").lowercase()
    return extension !in videoExtensions && extension !in audioExtensions
}

/** What to call a picture that has no words of its own. */
fun MessageImageSource.label(): String =
    when (this) {
        is MessageImageSource.Web ->
            url.substringBefore('#').substringBefore('?').trimEnd('/').substringAfterLast('/')
        is MessageImageSource.HostFile -> path.substringAfterLast('/').substringAfterLast('\\')
        else -> ""
    }.ifBlank { "Picture" }

private fun fileUrlPath(source: String): String? = try {
    val uri = URI(source)
    val path = decodePercent(uri.rawPath ?: return null)
    val host = uri.host
    if (host.isNullOrEmpty() || host.equals("localhost", true)) path else "//$host$path"
} catch (_: Exception) {
    null
}

/** Percent-decodes a path the way decodeURIComponent does, leaving `+` alone. */
internal fun decodePercent(value: String): String {
    if ('%' !in value) return value
    val bytes = ByteArrayOutputStream()
    var index = 0
    while (index < value.length) {
        if (value[index] == '%') {
            if (index + 2 >= value.length) return value
            val byte = value.substring(index + 1, index + 3).toIntOrNull(16) ?: return value
            bytes.write(byte)
            index += 3
        } else {
            val point = value.codePointAt(index)
            bytes.write(String(Character.toChars(point)).toByteArray(Charsets.UTF_8))
            index += Character.charCount(point)
        }
    }
    return try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes.toByteArray()))
            .toString()
    } catch (_: CharacterCodingException) {
        value
    }
}

/** A picture ready to draw, with the size of the file it came from. */
class MessagePicture(val bitmap: Bitmap, val width: Int, val height: Int)

private const val MAX_PICTURE_BYTES = 25L * 1024 * 1024

/** Decoded pictures, shared by every chat so scrolling back or reopening one costs nothing. */
private object MessagePictureCache :
    LruCache<String, MessagePicture>(
        (Runtime.getRuntime().maxMemory() / 8).coerceAtMost(64L * 1024 * 1024).toInt()
    ) {
    override fun sizeOf(key: String, value: MessagePicture) = value.bitmap.allocationByteCount
}

private val assetHttp: OkHttpClient by lazy {
    OkHttpClient.Builder()
        // A signed link answers itself; a redirect would leave the environment.
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()
}
private val webHttp: OkHttpClient by lazy {
    assetHttp.newBuilder().followRedirects(true).followSslRedirects(true).build()
}

/**
 * Loads the pictures one thread's messages show: files on the host through links the server
 * signs (the `media-file` and `attachment` assets the web client asks for), and pictures on the
 * web or written into the message as they are.
 */
class MessageImageLoader(private val repository: T3Repository, private val threadId: String) {
    private val scope get() = repository.connectionId.orEmpty()

    fun cached(source: MessageImageSource): MessagePicture? =
        MessagePictureCache.get(key(source))

    fun cached(attachment: ChatAttachment): MessagePicture? =
        MessagePictureCache.get(key(attachment))

    suspend fun load(source: MessageImageSource): MessagePicture {
        val key = key(source)
        MessagePictureCache.get(key)?.let {
            return it
        }
        val bytes =
            when (source) {
                is MessageImageSource.Web -> fetch(webHttp, source.url)
                is MessageImageSource.Inline -> inlineBytes(source.uri)
                is MessageImageSource.HostFile ->
                    signed(
                        buildJsonObject {
                            put("_tag", "media-file")
                            put("threadId", threadId)
                            put("path", source.path)
                        }
                    )
                MessageImageSource.Blocked -> throw IOException("This picture can't be loaded.")
            }
        return decode(bytes).also { MessagePictureCache.put(key, it) }
    }

    suspend fun load(attachment: ChatAttachment): MessagePicture {
        val key = key(attachment)
        MessagePictureCache.get(key)?.let {
            return it
        }
        val bytes =
            signed(
                buildJsonObject {
                    put("_tag", "attachment")
                    put("attachmentId", attachment.id)
                    put("fileName", attachment.name)
                    put("mimeType", attachment.mimeType)
                }
            )
        return decode(bytes).also { MessagePictureCache.put(key, it) }
    }

    private fun key(source: MessageImageSource) =
        when (source) {
            // The web and the message itself are the same wherever they are read from.
            is MessageImageSource.Web -> "web:${source.url}"
            is MessageImageSource.Inline -> "inline:${source.uri.hashCode()}:${source.uri.length}"
            is MessageImageSource.HostFile -> "host:$scope:$threadId:${source.path}"
            MessageImageSource.Blocked -> "blocked"
        }

    private fun key(attachment: ChatAttachment) = "attachment:$scope:${attachment.id}"

    private suspend fun signed(resource: JsonObject): ByteArray {
        val connection =
            checkNotNull(repository.connectionId) { "Connect to the environment to see this." }
        val origin = checkNotNull(repository.httpBaseUrl) { "Connect to the environment to see this." }
        val target =
            repository
                .callTool(
                    "assets.createUrl",
                    buildJsonObject { put("resource", resource) },
                    expectedConnectionId = connection,
                    publishError = false,
                )
                .jsonObject
        return fetch(assetHttp, resolveSignedAssetUrl(origin, target.string("relativeUrl"), "/api/assets/"))
    }

    private suspend fun fetch(client: OkHttpClient, url: String): ByteArray =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(url).get().build()
            execute(client, request).use { response ->
                if (!response.isSuccessful)
                    throw IOException(
                        if (response.code == 404) "Not found." else "HTTP ${response.code}."
                    )
                val body = checkNotNull(response.body) { "The picture was empty." }
                if (body.contentLength() > MAX_PICTURE_BYTES)
                    throw IOException("The picture is too large to show.")
                body.byteStream().use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        if (output.size() > MAX_PICTURE_BYTES)
                            throw IOException("The picture is too large to show.")
                    }
                    output.toByteArray()
                }
            }
        }

    private suspend fun execute(client: OkHttpClient, request: Request): Response =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (continuation.isActive)
                            continuation.resumeWithException(
                                IOException("The picture could not be downloaded.", e)
                            )
                    }

                    override fun onResponse(call: Call, response: Response) {
                        continuation.resume(
                            response,
                            onCancellation = { _, abandoned, _ -> abandoned.close() },
                        )
                    }
                }
            )
        }
}

private fun inlineBytes(uri: String): ByteArray {
    val comma = uri.indexOf(',')
    if (comma < 0 || !uri.substring(0, comma).endsWith(";base64", ignoreCase = true))
        throw IOException("This picture can't be shown here.")
    val data = uri.substring(comma + 1)
    if (data.length > MAX_PICTURE_BYTES * 4 / 3 + 4)
        throw IOException("The picture is too large to show.")
    return try {
        Base64.getMimeDecoder().decode(data)
    } catch (failure: IllegalArgumentException) {
        throw IOException("This picture can't be shown here.", failure)
    }
}

private suspend fun decode(bytes: ByteArray): MessagePicture =
    withContext(Dispatchers.Default) {
        var width = 0
        var height = 0
        val bitmap =
            try {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) {
                    decoder,
                    info,
                    _ ->
                    width = info.size.width
                    height = info.size.height
                    // Large enough to zoom into, small enough for a long chat of screenshots.
                    val sample = imageDecodeSample(width, height)
                    if (sample > 1) decoder.setTargetSampleSize(sample)
                }
            } catch (failure: Exception) {
                throw IOException("This picture's format can't be shown here.", failure)
            }
        if (width <= 0 || height <= 0) throw IOException("This picture's format can't be shown here.")
        MessagePicture(bitmap, width, height)
    }
