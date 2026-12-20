package com.example.teethree.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.teethree.BuildConfig
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Photos taken from the composer. The camera app writes each one into this app's cache, through
 * the file provider; it is copied for upload and then deleted, so none outlives its message.
 */
internal object CameraCaptures {
    private const val Folder = "camera"
    private const val Authority = "${BuildConfig.APPLICATION_ID}.files"
    private val Stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

    private fun folder(context: Context) = File(context.cacheDir, Folder)

    /** Somewhere new for the camera app to save a photo. Clears out photos never sent. */
    fun create(context: Context, now: LocalDateTime = LocalDateTime.now()): Uri {
        val folder = folder(context).apply { mkdirs() }
        // A photo still around after an hour was cancelled, failed, or lost with the app.
        val stale = System.currentTimeMillis() - 60 * 60 * 1000
        folder.listFiles()?.filter { it.lastModified() < stale }?.forEach(File::delete)
        val file = File(folder, "photo-${now.format(Stamp)}.jpg")
        return FileProvider.getUriForFile(context, Authority, file)
    }

    fun isCapture(uri: Uri): Boolean = isCapture(uri.authority, uri.pathSegments)

    internal fun isCapture(authority: String?, path: List<String>): Boolean =
        authority == Authority && path.size == 2 && path[0] == Folder

    fun discard(context: Context, uri: Uri) {
        if (isCapture(uri)) File(folder(context), uri.pathSegments[1]).delete()
    }
}
