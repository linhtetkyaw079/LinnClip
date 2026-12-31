package com.linn.linnclip.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.linn.linnclip.domain.model.AuthSession
import com.linn.linnclip.domain.repository.AuthStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class DataStoreAuthStore(
    private val dataStore: DataStore<Preferences>,
) : AuthStore {

    override fun observeSession(): Flow<AuthSession?> =
        dataStore.data.map { prefs ->
            val token = prefs[KEY_TOKEN]?.takeIf { it.isNotBlank() }
            val telegramId = prefs[KEY_TELEGRAM_ID]
            if (token != null && telegramId != null) {
                AuthSession(token = token, telegramId = telegramId)
            } else {
                null
            }
        }

    override suspend fun saveSession(session: AuthSession) {
        dataStore.edit { prefs ->
            prefs[KEY_TOKEN] = session.token
            prefs[KEY_TELEGRAM_ID] = session.telegramId
            // Drop the old manual backend settings (API key / base URL /
            // Telegram UID fields) from before Telegram code login.
            prefs.remove(LEGACY_KEY_BASE_URL)
            prefs.remove(LEGACY_KEY_API_KEY)
            prefs.remove(LEGACY_KEY_TELEGRAM_USER_ID)
        }
    }

    override suspend fun clearSession() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_TOKEN)
            prefs.remove(KEY_TELEGRAM_ID)
        }
    }

    private companion object {
        val KEY_TOKEN = stringPreferencesKey("auth_token")
        val KEY_TELEGRAM_ID = longPreferencesKey("auth_telegram_id")
        val LEGACY_KEY_BASE_URL = stringPreferencesKey("backend_base_url")
        val LEGACY_KEY_API_KEY = stringPreferencesKey("backend_api_key")
        val LEGACY_KEY_TELEGRAM_USER_ID =
            stringPreferencesKey("backend_telegram_user_id")
    }
}
