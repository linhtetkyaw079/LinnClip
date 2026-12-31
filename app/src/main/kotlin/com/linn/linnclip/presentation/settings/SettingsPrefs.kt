package com.linn.linnclip.presentation.settings

import android.content.Context

/**
 * Small on-device preferences chosen on the Settings screen: the UI
 * language ("my" or "en"), the theme mode ("light", "dark" or
 * "system") and the default narration voice id
 * (e.g. "my-f", matching [com.linn.linnclip.domain.model.VoiceOption.id]).
 *
 * Stored in SharedPreferences because the app's DataStore instance is
 * private to the DI container and only the auth session is exposed to
 * Settings; these values still persist across restarts. Other screens
 * can read [defaultVoiceId] / [uiLanguage] to use them as defaults.
 */
object SettingsPrefs {

    private const val PREFS_NAME = "linnclip_settings_prefs"
    private const val KEY_UI_LANGUAGE = "ui_language"
    private const val KEY_DEFAULT_VOICE = "default_voice_id"
    private const val KEY_TUTORIAL_SEEN = "tutorial_seen"
    private const val KEY_THEME_MODE = "theme_mode"

    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"
    const val THEME_SYSTEM = "system"

    const val LANGUAGE_MYANMAR = "my"
    const val LANGUAGE_ENGLISH = "en"
    const val DEFAULT_VOICE_ID = "my-f"

    /** Theme choice; defaults to following the phone. */
    fun themeMode(context: Context): String =
        prefs(context).getString(KEY_THEME_MODE, THEME_SYSTEM)
            ?: THEME_SYSTEM

    fun setThemeMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_THEME_MODE, mode).apply()
    }

    fun uiLanguage(context: Context): String =
        prefs(context).getString(KEY_UI_LANGUAGE, LANGUAGE_MYANMAR)
            ?: LANGUAGE_MYANMAR

    fun setUiLanguage(context: Context, code: String) {
        prefs(context).edit().putString(KEY_UI_LANGUAGE, code).apply()
    }

    fun defaultVoiceId(context: Context): String =
        prefs(context).getString(KEY_DEFAULT_VOICE, DEFAULT_VOICE_ID)
            ?: DEFAULT_VOICE_ID

    fun setDefaultVoiceId(context: Context, voiceId: String) {
        prefs(context).edit().putString(KEY_DEFAULT_VOICE, voiceId).apply()
    }

    /** First-use tutorial: shown once after first login, then never again. */
    fun tutorialSeen(context: Context): Boolean =
        prefs(context).getBoolean(KEY_TUTORIAL_SEEN, false)

    fun setTutorialSeen(context: Context) {
        prefs(context).edit().putBoolean(KEY_TUTORIAL_SEEN, true).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
