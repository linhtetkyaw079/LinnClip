package com.linn.linnclip.data.local

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Recent in-app errors for the Debug screen (last 20, in memory).
 * Messages are the user-facing error strings only — tokens and other
 * secrets are scrubbed before anything is stored or copied.
 */
object AppErrorLog {

    data class Entry(val timeMillis: Long, val message: String) {
        fun formatted(): String {
            val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                .format(Date(timeMillis))
            return "$time $message"
        }
    }

    private const val MAX_ENTRIES = 20
    private val entries = ArrayDeque<Entry>()

    @Synchronized
    fun record(message: String?) {
        val clean = scrub(message.orEmpty()).trim()
        if (clean.isBlank()) return
        entries.addFirst(Entry(System.currentTimeMillis(), clean.take(300)))
        while (entries.size > MAX_ENTRIES) entries.removeLast()
    }

    @Synchronized
    fun snapshot(): List<Entry> = entries.toList()

    @Synchronized
    fun clear() = entries.clear()

    private fun scrub(text: String): String =
        text
            .replace(Regex("(?i)Bearer\\s+\\S+"), "Bearer [hidden]")
            .replace(Regex("\\b\\d{6,}:[A-Za-z0-9_-]{20,}\\b"), "[token hidden]")
}
