package com.linn.linnclip.presentation.common

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Formats a length in seconds as m:ss. */
fun formatClock(totalSeconds: Long): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

fun formatMegabytes(bytes: Long): String = "%.1f MB".format(bytes / (1024.0 * 1024.0))

/**
 * Date in the selected UI language only: Myanmar month names/digits when
 * Myanmar is selected, English otherwise. Reading [AppStrings.language]
 * here means callers composed with this recompose on a language switch.
 */
fun formatDate(millis: Long): String {
    val locale = if (AppStrings.isMyanmar) Locale("my", "MM") else Locale.ENGLISH
    return SimpleDateFormat("d MMM yyyy", locale).format(Date(millis))
}
