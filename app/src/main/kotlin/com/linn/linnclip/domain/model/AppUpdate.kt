package com.linn.linnclip.domain.model

/**
 * Admin-managed app update from GET app-update: the latest version
 * name + the APK download link the admin set in the login bot.
 * Null fields (admin has not set them / cleared) = no prompt, ever.
 */
data class AppUpdate(
    val latestVersionName: String?,
    val apkUrl: String?,
    /** Optional admin note shown in the dialog, exactly as written. */
    val note: String?,
)

/**
 * True only when [latest] is strictly NEWER than [installed] —
 * equal or older (downgrade) never prompts. Numeric dotted compare:
 * "1.10.0" > "1.9.0", "1.1" == "1.1.0", a leading "v" is ignored,
 * and anything unparseable is treated as not newer.
 */
fun isNewerVersion(latest: String?, installed: String?): Boolean {
    val latestParts = parseVersion(latest) ?: return false
    val installedParts = parseVersion(installed) ?: return false
    val length = maxOf(latestParts.size, installedParts.size)
    for (index in 0 until length) {
        val latestPart = latestParts.getOrElse(index) { 0 }
        val installedPart = installedParts.getOrElse(index) { 0 }
        if (latestPart != installedPart) return latestPart > installedPart
    }
    return false
}

private fun parseVersion(version: String?): List<Int>? {
    val text = version?.trim()?.removePrefix("v")?.removePrefix("V")
        ?: return null
    if (text.isEmpty()) return null
    val parts = text.split(".")
    if (parts.size > 4) return null
    return parts.map { part -> part.toIntOrNull() ?: return null }
}
