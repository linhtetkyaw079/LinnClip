package com.linn.linnclip.presentation.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

private const val FILE_PROVIDER_AUTHORITY = "com.linn.linnclip.fileprovider"

/** Opens the system share sheet for a rendered clip video. */
fun shareVideoFile(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, FILE_PROVIDER_AUTHORITY, file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(
        Intent.createChooser(
            intent,
            AppStrings.t("Recap ဗီဒီယို မျှဝေမယ်", "Share recap video"),
        ),
    )
}

/**
 * Opens the system share sheet for a file in app-private storage, such as
 * a .srt subtitle file or a video with subtitles burned in. The file must
 * live under a path declared in res/xml/file_paths.xml.
 */
fun shareFile(context: Context, file: File, mimeType: String, title: String) {
    val uri = FileProvider.getUriForFile(context, FILE_PROVIDER_AUTHORITY, file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, title))
}

/** Opens the system share sheet for plain text, such as a clip script or transcript. */
fun shareText(context: Context, title: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, title))
}

/** Copies plain text to the clipboard under a single-language label. */
fun copyText(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}

/**
 * Key points as shareable text: a single-language heading plus a
 * numbered list. Empty when there are no key points.
 */
fun keyPointsShareText(keyPoints: List<String>): String {
    val points = keyPoints.map { it.trim() }.filter { it.isNotBlank() }
    if (points.isEmpty()) return ""
    val heading = AppStrings.t("အဓိက အချက်များ", "Key Points")
    val lines = points.mapIndexed { index, point -> "${index + 1}. $point" }
    return heading + "\n" + lines.joinToString("\n")
}

/**
 * Transcript share text with the key points first when the server sent
 * any; without key points the transcript is shared exactly as before.
 */
fun transcriptShareText(keyPoints: List<String>, transcript: String): String {
    val pointsText = keyPointsShareText(keyPoints)
    if (pointsText.isEmpty()) return transcript
    if (transcript.isBlank()) return pointsText
    val heading = AppStrings.t("စာသား", "Transcript")
    return pointsText + "\n\n" + heading + "\n" + transcript
}
