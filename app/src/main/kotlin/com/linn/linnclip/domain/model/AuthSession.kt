package com.linn.linnclip.domain.model

/**
 * A logged-in session from the Telegram code login. The bearer [token] is
 * issued by the server after the user enters the 6-digit code from
 * @Linncliploginbot; it is stored only on this device.
 */
data class AuthSession(
    val token: String,
    val telegramId: Long,
)
