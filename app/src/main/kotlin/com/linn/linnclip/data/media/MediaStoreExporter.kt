package com.linn.linnclip.data.media

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.linn.linnclip.domain.repository.LinnClipExporter
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Writes files through MediaStore, which needs no storage permission on Android 10 (API 29) and later.
 * The app's minimum SDK is 24, so older devices get a clear error instead of a silent failure.
 */
class MediaStoreExporter(private val contentResolver: ContentResolver) : LinnClipExporter {

    override suspend fun saveVideoToGallery(file: File, displayName: String) {
        requireScopedStorage()
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, VIDEO_MIME_TYPE)
                put(MediaStore.Video.Media.RELATIVE_PATH, MOVIES_FOLDER)
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            writeNew(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) { output ->
                file.inputStream().use { input -> input.copyTo(output) }
            }
        }
    }

    override suspend fun saveTextToDownloads(fileName: String, text: String) {
        requireScopedStorage()
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, TEXT_MIME_TYPE)
                put(MediaStore.Downloads.RELATIVE_PATH, DOWNLOADS_FOLDER)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            writeNew(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) { output ->
                output.write(text.toByteArray(Charsets.UTF_8))
            }
        }
    }

    override suspend fun saveFileToDownloads(file: File, displayName: String, mimeType: String) {
        requireScopedStorage()
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, DOWNLOADS_FOLDER)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            writeNew(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) { output ->
                file.inputStream().use { input -> input.copyTo(output) }
            }
        }
    }

    /** Inserts a pending row, fills it, then marks it visible. A failed write leaves no row behind. */
    private fun writeNew(
        collection: Uri,
        values: ContentValues,
        write: (java.io.OutputStream) -> Unit,
    ) {
        val uri = contentResolver.insert(collection, values)
            ?: error("Could not create the file in the gallery.")
        try {
            val output = contentResolver.openOutputStream(uri)
                ?: error("Could not open the new file for writing.")
            output.use(write)
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            contentResolver.update(uri, done, null, null)
        } catch (error: Exception) {
            contentResolver.delete(uri, null, null)
            throw error
        }
    }

    private fun requireScopedStorage() {
        require(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "Saving files needs Android 10 or newer."
        }
    }

    private companion object {
        const val VIDEO_MIME_TYPE = "video/mp4"
        const val TEXT_MIME_TYPE = "text/plain"
        const val MOVIES_FOLDER = "Movies/LinnClip"
        const val DOWNLOADS_FOLDER = "Download/LinnClip"
    }
}
