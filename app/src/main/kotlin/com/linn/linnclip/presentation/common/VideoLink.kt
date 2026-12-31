package com.linn.linnclip.presentation.common

/** Hosts the server accepts for link jobs; used only for a friendly early hint. */
private val LinkHosts = listOf(
    "youtube.com", "youtu.be", "tiktok.com",
)

/** True when [url] looks like a YouTube or TikTok link the server accepts. */
fun looksLikeSupportedLink(url: String): Boolean {
    val trimmed = url.trim().lowercase()
    if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return false
    return LinkHosts.any { host -> trimmed.contains(host) }
}
