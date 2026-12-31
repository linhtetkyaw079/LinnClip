package com.linn.linnclip.domain.repository

import java.io.File

/** Copies generated files out of app-private storage into shared folders the user can open. */
interface LinnClipExporter {
    /** Saves a rendered video to the gallery (Movies/LinnClip). */
    suspend fun saveVideoToGallery(file: File, displayName: String)

    /** Saves a text file to Downloads (Download/LinnClip). */
    suspend fun saveTextToDownloads(fileName: String, text: String)

    /** Copies an existing file (e.g. a .srt) to Downloads (Download/LinnClip). */
    suspend fun saveFileToDownloads(file: File, displayName: String, mimeType: String)
}
