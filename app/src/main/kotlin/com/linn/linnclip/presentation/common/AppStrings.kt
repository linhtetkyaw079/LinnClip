package com.linn.linnclip.presentation.common

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.linn.linnclip.presentation.settings.SettingsPrefs

/**
 * Central single-language UI strings (Linn, 2026-12-22): when Myanmar is
 * selected the app shows Myanmar ONLY, when English is selected English
 * ONLY — never both mixed in one string.
 *
 * Usage everywhere: `AppStrings.t("မြန်မာစာ", "English text")`.
 * [language] is Compose snapshot state, so reading it during composition
 * (which [t] does) makes every screen recompose immediately when the
 * Settings selector changes it. The choice persists via [SettingsPrefs];
 * default is Myanmar.
 */
object AppStrings {

    var language: String by mutableStateOf(SettingsPrefs.LANGUAGE_MYANMAR)
        private set

    val isMyanmar: Boolean get() = language != SettingsPrefs.LANGUAGE_ENGLISH

    /** Load the persisted choice; call once from MainActivity. */
    fun init(context: Context) {
        language = SettingsPrefs.uiLanguage(context)
    }

    /** Switch the whole app immediately and persist the choice. */
    fun setLanguage(context: Context, code: String) {
        language = code
        SettingsPrefs.setUiLanguage(context, code)
    }

    /** Pick the string for the selected language. */
    fun t(myanmar: String, english: String): String =
        if (isMyanmar) myanmar else english

    /** Own-voice picker label. */
    fun cloneVoiceLabel(): String = t("ကိုယ့်အသံ", "My voice")

    /** Clone picked but the admin has not set it up on the server yet. */
    fun cloneNotConfigured(): String = t(
        "ကိုယ့်အသံ clone အတွက် ElevenLabs Starter လိုပါတယ်။ AI အသံကို သုံးထားပါတယ်။",
        "Voice clone needs ElevenLabs Starter. An AI voice is selected instead.",
    )

    /** Clone picked but no sample uploaded yet. */
    fun cloneNoSample(): String = t(
        "ကိုယ့်အသံ နမူနာ မတင်ရသေးပါ။ Settings မှာ ကိုယ့်အသံ တင်ပါ။ AI အသံကို သုံးထားပါတယ်။",
        "No voice sample yet. Upload one under Settings. An AI voice is selected instead.",
    )

    /** Sample uploaded but the cloned voice is not ready to use yet. */
    fun cloneNotReady(): String = t(
        "ကိုယ့်အသံ အဆင်မသင့်သေးပါ၊ admin ပြင်ဆင်နေသည်။ AI အသံကို သုံးထားပါတယ်။",
        "My voice is not ready yet; the admin is setting it up. An AI voice is selected instead.",
    )

    /**
     * Map a known server error code/message to the selected language.
     * Unknown server text is returned as-is.
     */
    fun errorText(raw: String?): String {
        if (raw.isNullOrBlank()) {
            return t("အမှားတစ်ခု ဖြစ်သွားပါတယ်။", "Something went wrong.")
        }
        val text = raw.trim()
        // Already in the selected language: keep the full detail as-is.
        val hasMyanmar = text.any { it in '\u1000'..'\u109F' }
        if (isMyanmar && hasMyanmar) return text
        if (!isMyanmar && !hasMyanmar && !text.contains('_')) return text
        val lower = text.lowercase()
        return when {
            lower.contains("insufficient_credits") || lower.contains("not enough credits") ->
                t(
                    "Credits မလုံလောက်ပါ။ Plans မှာ ဝယ်ယူနိုင်ပါတယ်။",
                    "Not enough credits. You can buy more in Plans.",
                )
            lower.contains("already_running") || lower.contains("already running") ->
                t(
                    "အလုပ်တစ်ခု လုပ်ဆောင်နေဆဲပါ။ ပြီးအောင် စောင့်ပါ။",
                    "A job is already running. Please wait for it to finish.",
                )
            lower.contains("invalid_or_expired_code") ->
                t(
                    "Code မှားနေပါတယ် သို့မဟုတ် သက်တမ်းကုန်သွားပါပြီ။ အသစ် တောင်းပါ။",
                    "That code is wrong or expired. Request a new one.",
                )
            lower.contains("unauthorized") || lower.contains("session expired") ->
                t(
                    "Login သက်တမ်း ကုန်သွားပါပြီ။ ပြန် Login ဝင်ပါ။",
                    "Your session expired. Please log in again.",
                )
            lower.contains("network") || lower.contains("unable to resolve host") ||
                lower.contains("failed to connect") || lower.contains("timeout") ->
                t(
                    "အင်တာနက် ချိတ်ဆက်မှု ပြဿနာ ဖြစ်နေပါတယ်။ ပြန်ကြိုးစားပါ။",
                    "Network problem. Please check your connection and try again.",
                )
            lower.contains("file_too_large") || lower.contains("too large") ->
                t(
                    "ဖိုင်အရွယ် ကြီးလွန်းပါတယ်။",
                    "That file is too large.",
                )
            lower.contains("clone") &&
                (lower.contains("not_configured") || lower.contains("not configured")) ->
                cloneNotConfigured()
            lower.contains("clone") &&
                (lower.contains("not_ready") || lower.contains("no_sample") ||
                    lower.contains("sample_required")) ->
                cloneNotReady()
            lower.contains("consent") ->
                t(
                    "ကိုယ့်အသံအစစ်ဖြစ်ကြောင်း အမှန်ခြစ်ပေးပါ။",
                    "Please confirm this is your own voice.",
                )
            lower.contains("unsupported") ->
                t(
                    "ဒီဖိုင်/လင့်ခ်ကို မထောက်ပံ့သေးပါ။",
                    "That file or link is not supported yet.",
                )
            else -> text
        }
    }
}
