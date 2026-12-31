package com.linn.linnclip.presentation.common

/**
 * Single-language label for a library item's tool id. Unknown ids are
 * shown as sent (capitalised), never hidden, so a future tool's output
 * still displays in the Library.
 */
fun toolLabel(tool: String): String = when (tool.lowercase()) {
    "recap", "recaps", "clip" -> AppStrings.t("AI အကျဉ်းချုပ်", "AI Recap")
    "subtitles", "subtitle" -> AppStrings.t("စာတန်းထိုး", "Subtitles")
    "voiceover" -> AppStrings.t("အသံထည့်", "Voiceover")
    "translate" -> AppStrings.t("ဘာသာပြန်", "Translate")
    "splitter", "split" -> AppStrings.t("ဗီဒီယို ခွဲမယ်", "Splitter")
    "longtoshort", "long_to_short", "long-to-short" ->
        AppStrings.t("အရှည်မှ အတို", "Long to Short")
    "dhamma" -> AppStrings.t("တရားတော် Studio", "Dhamma Studio")
    else -> tool.replaceFirstChar { it.uppercase() }
}
