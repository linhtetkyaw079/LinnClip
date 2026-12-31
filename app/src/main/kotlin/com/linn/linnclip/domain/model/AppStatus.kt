package com.linn.linnclip.domain.model

/**
 * Server status from GET app-status: maintenance on/off + the admin's
 * maintenance message, plus the same update info as [AppUpdate].
 * When [maintenance] is true Home shows a top maintenance banner
 * screen instead of the tools (the server also rejects new jobs).
 */
data class AppStatus(
    val maintenance: Boolean,
    /** Admin message exactly as written; null = show the default text. */
    val maintenanceMessage: String?,
    val update: AppUpdate,
)
