package com.linn.linnclip.data.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.linn.linnclip.domain.model.SelectedVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads name, size, MIME type and duration of a video picked with the system document picker. */
class VideoMetadataReader(private val context: Context) {

    suspend fun read(uri: Uri): SelectedVideo = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var displayName = DEFAULT_NAME
        var sizeBytes = 0L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    displayName = cursor.getString(0) ?: DEFAULT_NAME
                    if (!cursor.isNull(1)) sizeBytes = cursor.getLong(1)
                }
            }
        val dimensions = readDimensions(uri)
        SelectedVideo(
            uri = uri.toString(),
            displayName = displayName,
            durationMs = readDurationMs(uri),
            sizeBytes = sizeBytes,
            mimeType = resolver.getType(uri).orEmpty(),
            width = dimensions.first,
            height = dimensions.second,
        )
    }

    /** Display width/height (rotation applied); 0 to 0 when unreadable. */
    private fun readDimensions(uri: Uri): Pair<Int, Int> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val width = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val height = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            if (rotation == 90 || rotation == 270) height to width else width to height
        } catch (error: RuntimeException) {
            0 to 0
        } finally {
            retriever.release()
        }
    }

    private fun readDurationMs(uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (error: RuntimeException) {
            0L
        } finally {
            retriever.release()
        }
    }

    private companion object {
        const val DEFAULT_NAME = "video"
    }
}
