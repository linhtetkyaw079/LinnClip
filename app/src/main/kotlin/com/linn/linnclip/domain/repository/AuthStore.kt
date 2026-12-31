package com.linn.linnclip.domain.repository

import com.linn.linnclip.domain.model.AuthSession
import kotlinx.coroutines.flow.Flow

/** Stores the login session (bearer token + Telegram ID) on this device. */
interface AuthStore {
    /** Emits the current session, or null when logged out. */
    fun observeSession(): Flow<AuthSession?>

    suspend fun saveSession(session: AuthSession)

    suspend fun clearSession()
}
