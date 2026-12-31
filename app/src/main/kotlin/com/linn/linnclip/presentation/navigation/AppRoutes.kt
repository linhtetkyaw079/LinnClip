package com.linn.linnclip.presentation.navigation

/** Route names for the app's navigation graph. */
object AppRoutes {
    const val SPLASH = "splash"
    const val LOGIN = "login"
    const val TUTORIAL = "tutorial"
    const val TUTORIAL_REPLAY = "tutorial/replay"
    const val HOME = "home"
    const val EDITOR = "editor"
    const val LIBRARY = "library"
    const val LIBRARY_PREVIEW = "library/preview/{clipId}"

    fun libraryPreview(clipId: String): String =
        "library/preview/" + android.net.Uri.encode(clipId)
    const val SETTINGS = "settings"
    const val PLANS = "plans"
    const val PAYMENT_HISTORY = "plans/history"
    const val PRIVACY_POLICY = "privacy-policy"
    const val FEEDBACK = "feedback"
    const val DEBUG = "debug"

    const val CLIP_GRAPH = "clip"
    const val CLIP_CREATE = "clip/create"
    const val CLIP_SETTINGS = "clip/settings"
    const val CLIP_PROCESSING = "clip/processing"
    const val CLIP_TRANSCRIPT = "clip/transcript"
    const val CLIP_PREVIEW = "clip/preview"

    const val SUBTITLES_GRAPH = "subtitles"
    const val SUBTITLES_CREATE = "subtitles/create"
    const val SUBTITLES_PROCESSING = "subtitles/processing"
    const val SUBTITLES_RESULT = "subtitles/result"

    const val TRANSLATE_GRAPH = "translate"
    const val TRANSLATE_CREATE = "translate/create"
    const val TRANSLATE_PROCESSING = "translate/processing"
    const val TRANSLATE_RESULT = "translate/result"

    const val VOICEOVER_GRAPH = "voiceover"
    const val VOICEOVER_CREATE = "voiceover/create"
    const val VOICEOVER_PROCESSING = "voiceover/processing"
    const val VOICEOVER_RESULT = "voiceover/result"

    const val SPLITTER_GRAPH = "splitter"
    const val SPLITTER_CREATE = "splitter/create"
    const val SPLITTER_PROCESSING = "splitter/processing"
    const val SPLITTER_RESULT = "splitter/result"

    const val LONG_TO_SHORT_GRAPH = "longtoshort"
    const val LONG_TO_SHORT_CREATE = "longtoshort/create"
    const val LONG_TO_SHORT_PROCESSING = "longtoshort/processing"
    const val LONG_TO_SHORT_RESULT = "longtoshort/result"

    const val DHAMMA_GRAPH = "dhamma"
    const val DHAMMA_CREATE = "dhamma/create"
    const val DHAMMA_PROCESSING = "dhamma/processing"
    const val DHAMMA_RESULT = "dhamma/result"
}
