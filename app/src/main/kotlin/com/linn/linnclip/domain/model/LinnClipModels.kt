package com.linn.linnclip.domain.model

enum class VoiceLanguage(val label: String, val code: String) {
    MYANMAR(label = "မြန်မာ", code = "my"),
    ENGLISH(label = "English", code = "en"),
    THAI(label = "ไทย", code = "th"),
    JAPANESE(label = "日本語", code = "ja"),
}

enum class LinnClipLength(val label: String, val code: String) {
    SHORT(label = "Short (1-3 min)", code = "short"),
    MEDIUM(label = "Medium (3-6 min)", code = "medium"),
    LONG(label = "Long (5-10 min)", code = "long"),
}

/** Choices the user makes before a clip job is submitted to the backend. */
data class LinnClipSettings(
    val language: VoiceLanguage = VoiceLanguage.MYANMAR,
    /** Named voice id from [VoiceOption.id], e.g. "my-f" (Nilar). */
    val voiceId: String = "my-f",
    val length: LinnClipLength = LinnClipLength.SHORT,
    val subtitles: Boolean = true,
    /** True = blur subtitles burned into the original video. Default on. */
    val blurOriginalSubtitles: Boolean = true,
    /** True = keep the original audio quietly under the narration.
     * Default off — narration only, as before. */
    val keepOriginal: Boolean = false,
    /** True = male lines male voice, female lines female voice,
     * old person deeper voice. Default on. */
    val characterVoices: Boolean = true,
    /** True (default, file uploads only) = upload a small proxy for
     * analysis and render the final video on this phone at original
     * quality. False = upload the original, server renders. */
    val proxyLocal: Boolean = true,
) {
    /** Voice code the LinnClip API expects, e.g. "my-f" / "en-jenny".
     * Falls back to the language default if the picked voice is for
     * another language. */
    val voiceCode: String
        get() = if (voiceId == VoiceOption.CLONE_ID) {
            VoiceOption.CLONE_ID
        } else {
            voiceId.takeIf { it.startsWith(language.code + "-") }
                ?: "${language.code}-f"
        }
}

data class SelectedVideo(
    val uri: String,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val mimeType: String,
    /** Display width/height in pixels (rotation applied); 0 = unknown. */
    val width: Int = 0,
    val height: Int = 0,
)

data class TranscriptSegment(
    val startSeconds: Double,
    val endSeconds: Double,
    val text: String,
    val speaker: String? = null,
)

enum class JobStatus {
    QUEUED,
    PROCESSING,
    COMPLETED,
    FAILED,
    CANCELLED,
    ;

    companion object {
        fun fromApi(value: String?): JobStatus = when (value?.lowercase()) {
            "processing" -> PROCESSING
            "completed" -> COMPLETED
            "failed" -> FAILED
            "cancelled" -> CANCELLED
            else -> QUEUED
        }
    }
}

/**
 * One clip job on the backend, as returned by the LinnClip API.
 * The blur / key-points fields are optional on the server: an older
 * server that does not send them leaves them null / empty.
 */
data class LinnClipJob(
    val jobId: String,
    val status: JobStatus,
    val stage: String?,
    val isDemo: Boolean,
    val error: String?,
    val title: String?,
    /** Whether original-subtitle blur was requested for this job. */
    val blurOriginalSubtitles: Boolean? = null,
    /** Whether the server actually blurred the original subtitles. */
    val blurApplied: Boolean? = null,
    /** Honest server note about the blur (e.g. none detected), if any. */
    val blurNote: String? = null,
    /** Whether original audio under the narration was requested. */
    val originalAudioRequested: Boolean? = null,
    /** Whether the server actually mixed the original audio in. */
    val originalAudioApplied: Boolean? = null,
    /** Honest server note when the mix could not be applied, if any. */
    val originalAudioNote: String? = null,
    /** Key points of the recap; empty when the server sent none. */
    val keyPoints: List<String> = emptyList(),
    /** "gemini", "script_fallback", or null when unknown. */
    val keyPointsSource: String? = null,
    /** "proxy_local" when the phone renders the final video, else null/"server". */
    val renderMode: String? = null,
    /** Where to GET the edit plan JSON (proxy_local jobs). */
    val editPlanUrl: String? = null,
    /** Combined narration audio location, when the server sends one. */
    val narrationAudioUrl: String? = null,
) {
    val isRunning: Boolean get() = status == JobStatus.QUEUED || status == JobStatus.PROCESSING

    /** True when this job's final video is rendered on the phone. */
    val isProxyLocal: Boolean get() = renderMode == RENDER_MODE_PROXY_LOCAL
}

/** render_mode value for proxy upload + on-phone original-quality render. */
const val RENDER_MODE_PROXY_LOCAL = "proxy_local"

/** Transcript segments for a finished job. [isDemo] mirrors the API flag. */
data class TranscriptResult(
    val segments: List<TranscriptSegment>,
    val isDemo: Boolean,
    /** Same optional blur / key-points fields as [LinnClipJob]. */
    val blurOriginalSubtitles: Boolean? = null,
    val blurApplied: Boolean? = null,
    val blurNote: String? = null,
    val originalAudioRequested: Boolean? = null,
    val originalAudioApplied: Boolean? = null,
    val originalAudioNote: String? = null,
    val keyPoints: List<String> = emptyList(),
    val keyPointsSource: String? = null,
)

/** Output language for the Subtitles tool; [code] is what the API expects. */
enum class SubtitleLanguage(val label: String, val code: String) {
    ORIGINAL(label = "Original", code = "original"),
    MYANMAR(label = "မြန်မာ", code = "my"),
    ENGLISH(label = "English", code = "en"),
    THAI(label = "ไทย", code = "th"),
    JAPANESE(label = "日本語", code = "ja"),
    ;

    companion object {
        fun fromCode(code: String?): SubtitleLanguage =
            entries.firstOrNull { it.code == code?.lowercase() } ?: ORIGINAL
    }
}

/** Choices the user makes before a subtitles job is submitted to the backend. */
data class SubtitleSettings(
    val language: SubtitleLanguage = SubtitleLanguage.ORIGINAL,
    /** True = burn the subtitles into a copy of the video. With
     * [proxyLocal] the burn is not done on the phone (see result note);
     * an .srt is saved next to the locally rendered video instead. */
    val burn: Boolean = false,
    /** True (default, file uploads only) = small proxy upload, final
     * video rendered on this phone at original quality. */
    val proxyLocal: Boolean = true,
)

/**
 * One subtitles job on the backend, as returned by the LinnClip API.
 * [transcript], [language], [translated], [srtAvailable] and
 * [videoAvailable] are only meaningful once the job is COMPLETED.
 */
data class SubtitleJob(
    val jobId: String,
    val status: JobStatus,
    val stage: String?,
    val isDemo: Boolean,
    val error: String?,
    val title: String?,
    val transcript: String?,
    /** Output language code the server produced ("original"/"my"/"en"/"th"/"ja"). */
    val language: String?,
    /** True when the server translated the subtitles from the spoken language. */
    val translated: Boolean,
    val srtAvailable: Boolean,
    val videoAvailable: Boolean,
    /** "proxy_local" when the phone renders the final video. */
    val renderMode: String? = null,
    val editPlanUrl: String? = null,
    val narrationAudioUrl: String? = null,
) {
    val isRunning: Boolean get() = status == JobStatus.QUEUED || status == JobStatus.PROCESSING
    val isProxyLocal: Boolean get() = renderMode == RENDER_MODE_PROXY_LOCAL
}

/**
 * One selectable AI voice from GET api/v1/voices. [id] is the value sent
 * back to the API as "voice" (e.g. "my-f", the same code shape the recap
 * settings build); [languageCode] is "my"/"en"/"th"/"ja" when known, so the picker
 * can show only voices for the chosen language.
 */
data class VoiceOption(
    val id: String,
    val labelMy: String,
    val labelEn: String = labelMy,
    val languageCode: String? = null,
) {
    /** Label in the selected UI language only. */
    val label: String
        get() = com.linn.linnclip.presentation.common.AppStrings.t(labelMy, labelEn)

    companion object {
        /** Voice id sent to the API for the user's own cloned voice. */
        const val CLONE_ID = "clone"

        /** The user's own voice; offered in every language picker. */
        val clone: VoiceOption = VoiceOption(CLONE_ID, "ကိုယ့်အသံ", "My voice", null)

        /**
         * Shown when the voice list cannot be fetched, so the tool still
         * works with the standard female/male voices in every language.
         */
        val defaults: List<VoiceOption> = listOf(
            VoiceOption("my-f", "Nilar · အမျိုးသမီး", "Nilar · Female", "my"),
            VoiceOption("my-m", "Thiha · အမျိုးသား", "Thiha · Male", "my"),
            VoiceOption("en-f", "Aria · အမျိုးသမီး", "Aria · Female", "en"),
            VoiceOption("en-jenny", "Jenny · အမျိုးသမီး", "Jenny · Female", "en"),
            VoiceOption("en-m", "Guy · အမျိုးသား", "Guy · Male", "en"),
            VoiceOption("en-christopher", "Christopher · အမျိုးသား", "Christopher · Male", "en"),
            VoiceOption("th-f", "Premwadee · အမျိုးသမီး", "Premwadee · Female", "th"),
            VoiceOption("th-m", "Niwat · အမျိုးသား", "Niwat · Male", "th"),
            VoiceOption("ja-f", "Nanami · အမျိုးသမီး", "Nanami · Female", "ja"),
            VoiceOption("ja-m", "Keita · အမျိုးသား", "Keita · Male", "ja"),
            VoiceOption("el-rachel", "Rachel · ElevenLabs", "Rachel · ElevenLabs", null),
            VoiceOption("el-bella", "Bella · ElevenLabs", "Bella · ElevenLabs", null),
            VoiceOption("el-adam", "Adam · ElevenLabs", "Adam · ElevenLabs", null),
            VoiceOption("el-antoni", "Antoni · ElevenLabs", "Antoni · ElevenLabs", null),
        )
    }
}

/**
 * Own-voice (clone) state from GET api/v1/voice-clone/status:
 * [hasSample] = the user uploaded a sample, [cloneConfigured] = the
 * admin has set the clone service up on the server, [ready] = the
 * server says the cloned voice can be used now.
 */
data class VoiceCloneStatus(
    val hasSample: Boolean = false,
    val cloneConfigured: Boolean = false,
    val ready: Boolean = false,
) {
    /** True only when picking "clone" will really use the user's voice. */
    val usable: Boolean get() = ready && hasSample && cloneConfigured
}

/** Choices the user makes before a voiceover job is submitted to the backend. */
data class VoiceoverSettings(
    /** Script typed/pasted by the user; ignored when [autoScript] is true. */
    val scriptText: String = "",
    /** True = the server writes the script from the video itself. */
    val autoScript: Boolean = false,
    val language: VoiceLanguage = VoiceLanguage.MYANMAR,
    /** Voice id from [VoiceOption.id], e.g. "my-f". */
    val voice: String = "my-f",
    /** True = keep the original audio quietly under the voiceover. */
    val keepOriginal: Boolean = false,
    /** True = character-matched voices (male/female/old). Default on. */
    val characterVoices: Boolean = true,
    /** True = blur subtitles burned into the original video.
     * Default on, same as Recap. With [proxyLocal] the phone cannot
     * blur (honest result note); the server fallback is blurred. */
    val blurOriginalSubtitles: Boolean = true,
    /** True (default, file uploads only) = small proxy upload, final
     * video rendered on this phone at original quality. */
    val proxyLocal: Boolean = true,
) {
    /** A manual script must have real words; an auto script needs none. */
    val scriptReady: Boolean get() = autoScript || scriptText.isNotBlank()
}

/**
 * One voiceover job on the backend, as returned by the LinnClip API.
 * [scriptText], [language] and [voice] describe what was actually used
 * and are only meaningful once the job is COMPLETED.
 */
data class VoiceoverJob(
    val jobId: String,
    val status: JobStatus,
    val stage: String?,
    val isDemo: Boolean,
    val error: String?,
    val title: String?,
    /** The script that was spoken (typed by the user or written by AI). */
    val scriptText: String?,
    /** Language code the server produced ("my"/"en"/"th"/"ja"). */
    val language: String?,
    /** Voice id the server used. */
    val voice: String?,
    /** Server-relative/absolute video location when finished, if sent. */
    val videoUrl: String?,
    /** Whether original-subtitle blur was requested for this job. */
    val blurOriginalSubtitles: Boolean? = null,
    /** Whether the server actually blurred the original subtitles. */
    val blurApplied: Boolean? = null,
    /** Honest server note about the blur, if any. */
    val blurNote: String? = null,
    /** "proxy_local" when the phone renders the final video. */
    val renderMode: String? = null,
    val editPlanUrl: String? = null,
    val narrationAudioUrl: String? = null,
) {
    val isRunning: Boolean get() = status == JobStatus.QUEUED || status == JobStatus.PROCESSING
    val isProxyLocal: Boolean get() = renderMode == RENDER_MODE_PROXY_LOCAL
}

/** What kind of speech the Translate tool listens for; [code] is the API value. */
enum class TranslateMode(val code: String) {
    VIDEO(code = "video"),
    MUSIC(code = "music"),
    ;

    companion object {
        fun fromCode(code: String?): TranslateMode =
            entries.firstOrNull { it.code == code?.lowercase() } ?: VIDEO
    }
}

/** Burned-in subtitle size for the Translate tool; [code] is the API value. */
enum class TranslateSubtitleSize(val code: String) {
    SMALL(code = "s"),
    MEDIUM(code = "m"),
    LARGE(code = "l"),
    ;

    companion object {
        fun fromCode(code: String?): TranslateSubtitleSize =
            entries.firstOrNull { it.code == code?.lowercase() } ?: MEDIUM
    }
}

/** Burned-in subtitle colour for the Translate tool; [code] is the API value. */
enum class TranslateSubtitleColor(val code: String) {
    WHITE(code = "white"),
    YELLOW(code = "yellow"),
    ;

    companion object {
        fun fromCode(code: String?): TranslateSubtitleColor =
            entries.firstOrNull { it.code == code?.lowercase() } ?: WHITE
    }
}

/**
 * Choices the user makes before a translate job is submitted. Translated
 * subtitles only — the original audio is never replaced (no dubbing).
 * The target language reuses [VoiceLanguage] (my/en/th/ja, no "original").
 */
data class TranslateSettings(
    val mode: TranslateMode = TranslateMode.VIDEO,
    val targetLanguage: VoiceLanguage = VoiceLanguage.MYANMAR,
    /** True = burn the translated subtitles into a copy of the video. */
    val burnIn: Boolean = true,
    /** True = blur subtitles burned into the original video. Default on. */
    val blurOriginalSubtitles: Boolean = true,
    val subtitleSize: TranslateSubtitleSize = TranslateSubtitleSize.MEDIUM,
    val subtitleColor: TranslateSubtitleColor = TranslateSubtitleColor.WHITE,
)

/**
 * One translate job on the backend, as returned by the LinnClip API.
 * The result fields are only meaningful once the job is COMPLETED;
 * optional booleans stay null when the server did not send them, so the
 * result screen never claims a burn/blur the server did not report.
 */
data class TranslateJob(
    val jobId: String,
    val status: JobStatus,
    val stage: String?,
    val error: String?,
    /** Target language code the server produced ("my"/"en"/"th"/"ja"). */
    val targetLanguage: String?,
    /** "video" or "music" as sent by the server. */
    val mode: String?,
    /** Detected spoken language code, when the server reports one. */
    val sourceLanguage: String?,
    /** True when the subtitles were actually translated. */
    val translated: Boolean,
    /** True when translation failed and the text may be the original. */
    val translationUnavailable: Boolean,
    /** Whether burn-in was requested for this job. */
    val burnInRequested: Boolean?,
    /** True when the server burned the subtitles into [videoUrl]. */
    val burned: Boolean,
    /** Honest server note about the burn (e.g. font fallback), if any. */
    val burnNote: String?,
    /** Whether original-subtitle blur was requested for this job. */
    val blurOriginalSubtitles: Boolean?,
    /** Whether the server actually blurred the original subtitles. */
    val blurApplied: Boolean?,
    /** Burned-in subtitle size code ("s"/"m"/"l"), when reported. */
    val subtitleSize: String?,
    /** Burned-in subtitle colour code ("white"/"yellow"), when reported. */
    val subtitleColor: String?,
    /** Server location of the .srt file when finished, if sent. */
    val srtUrl: String?,
    /** Server location of the burned-in video when finished, if sent. */
    val videoUrl: String?,
    /** Translated subtitle text, when the job carries it. */
    val transcript: String?,
) {
    val isRunning: Boolean get() = status == JobStatus.QUEUED || status == JobStatus.PROCESSING

    /** True when the server says a burned-in video is ready to download. */
    val videoAvailable: Boolean get() = !videoUrl.isNullOrBlank()
}

/** A finished clip kept in the on-device library. */
data class SavedClip(
    val id: String,
    val title: String,
    val createdAtMillis: Long,
    val videoPath: String,
    val transcriptText: String,
    val isDemo: Boolean = false,
    val isFavorite: Boolean = false,
    /** Tool that made this clip: "recap", "splitter", "longtoshort", ... */
    val tool: String = "recap",
)

/** Choices for the Splitter tool: cut a long video into equal parts. */
data class SplitterSettings(
    /** Length of each part in minutes; the API accepts 1, 2, 3 or 5. */
    val partMinutes: Int = 3,
)

/** Choices for the Long to Short tool: pick the best short clips. */
data class LongToShortSettings(
    /** How many short clips to make; the API accepts 1..5. */
    val clipCount: Int = 3,
    /** Original audio with Myanmar subtitles burned in. */
    val mode: String = "original_mm",
)

/** One finished part/clip of a splitter or long-to-short job. */
data class OutputVideoItem(
    val index: Int,
    val title: String?,
    val durationSeconds: Double?,
    val videoUrl: String?,
    val downloadUrl: String?,
)

/**
 * One splitter or long-to-short job on the backend. Both tools return
 * the same job shape as translate (id/job_id, status, progress, stage,
 * message, error, credit fields) plus a list of output videos:
 * "parts" for splitter, "clips" for long-to-short — both land in
 * [items] here, with [parts]/[clips] as readable aliases.
 */
data class MultiVideoJob(
    val jobId: String,
    val status: JobStatus,
    val stage: String?,
    val progress: Int?,
    val message: String?,
    val error: String?,
    /** Credits charged for this job, when the server reports it. */
    val creditCost: Int?,
    val title: String?,
    val items: List<OutputVideoItem> = emptyList(),
) {
    val isRunning: Boolean get() = status == JobStatus.QUEUED || status == JobStatus.PROCESSING

    /** Splitter parts (same list as [items]). */
    val parts: List<OutputVideoItem> get() = items

    /** Long-to-short clips (same list as [items]). */
    val clips: List<OutputVideoItem> get() = items
}

/** A splitter job; see [MultiVideoJob]. */
typealias SplitterJob = MultiVideoJob

/** A long-to-short job; see [MultiVideoJob]. */
typealias LongToShortJob = MultiVideoJob

/** One narration segment of a recap script (edit + re-render). */
data class RecapScriptSegment(
    val narrationText: String,
    val sourceStart: Double,
    val sourceEnd: Double,
    val language: String? = null,
)

/**
 * Editable recap script from GET /recaps/{id}/script.
 * [freeRerenderAvailable] is true once per original job; after that a
 * re-render costs [rerenderCost] credits (server decides, app shows it).
 */
data class RecapScript(
    val summary: String,
    val keyPoints: List<String>,
    val segments: List<RecapScriptSegment>,
    val freeRerenderAvailable: Boolean,
    val rerenderCost: Int,
)

/** Background scene for the Dhamma Studio tool; [code] is the API value. */
enum class DhammaBackground(val code: String) {
    PAGODA(code = "pagoda"),
    LOTUS(code = "lotus"),
    TEMPLE(code = "temple"),
    PLAIN(code = "plain"),
    ;

    companion object {
        fun fromCode(code: String?): DhammaBackground =
            entries.firstOrNull { it.code == code?.lowercase() } ?: PAGODA
    }
}

/** Output shape for the Dhamma Studio tool; [code] is the API value. */
enum class DhammaAspect(val code: String) {
    WIDE(code = "16:9"),
    VERTICAL(code = "9:16"),
    ;

    companion object {
        fun fromCode(code: String?): DhammaAspect =
            entries.firstOrNull { it.code == code } ?: WIDE
    }
}

/** An image picked for a Dhamma job (custom background or monk photo). */
data class SelectedImage(
    val uri: String,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String,
)

/**
 * Choices the user makes before a Dhamma Studio job is submitted.
 * [pitchSemitones] shifts the voice pitch, -6..+6 (0 = original).
 * The optional background/monk images travel with a file upload only;
 * a link job sends these settings as JSON without images.
 */
data class DhammaSettings(
    val title: String = "",
    val pitchSemitones: Int = 0,
    val background: DhammaBackground = DhammaBackground.PAGODA,
    val aspect: DhammaAspect = DhammaAspect.WIDE,
    /** True = burn subtitles into the rendered video. */
    val subtitles: Boolean = true,
)

/**
 * One Dhamma Studio job on the backend, as returned by the LinnClip API
 * (same shape as the other single-output tools). The result fields are
 * only meaningful once the job is COMPLETED; optional values stay null
 * when the server did not send them.
 */
data class DhammaJob(
    val jobId: String,
    val status: JobStatus,
    val stage: String?,
    /** Server-reported progress 0-100, when it sends one. */
    val progress: Int?,
    val message: String?,
    val error: String?,
    val title: String?,
    /** Pitch shift the server used, in semitones. */
    val pitchSemitones: Int?,
    /** Background code the server used ("pagoda"/"lotus"/"temple"/"plain"). */
    val background: String?,
    /** Aspect code the server used ("16:9"/"9:16"). */
    val aspect: String?,
    /** Whether subtitles were burned in, when reported. */
    val subtitles: Boolean?,
    /** Credits charged for this job, when the server reports it. */
    val creditCost: Int?,
    /** Server location of the finished video when done, if sent. */
    val videoUrl: String?,
) {
    val isRunning: Boolean get() = status == JobStatus.QUEUED || status == JobStatus.PROCESSING

    /** True when the server says a finished video is ready to download. */
    val videoAvailable: Boolean get() = !videoUrl.isNullOrBlank()
}

/**
 * Edit plan for a proxy_local job (GET edit_plan_url). The server only
 * analysed a small proxy; the phone renders the final video from the
 * ORIGINAL file following this plan. Times are seconds (Double).
 * [segments] cut the source into output order; a segment whose output
 * span is longer than its source span holds (freezes) its last frame.
 * [narrationSegments] carry one downloadable audio file each, placed
 * at [EditPlanNarrationSegment.outputStart] on the output timeline.
 * [fallbackVideoUrl] is the server-rendered (720p) video used when the
 * on-phone render cannot run or the user cancels it.
 */
data class EditPlan(
    val version: Int,
    val tool: String,
    val jobId: String,
    val segments: List<EditPlanSegment>,
    val subtitleSegments: List<EditPlanSubtitleSegment>,
    val narrationSegments: List<EditPlanNarrationSegment>,
    val keepOriginal: Boolean,
    val blurOriginalSubtitles: Boolean,
    val subtitlesEnabled: Boolean,
    val fallbackVideoUrl: String?,
) {
    /** Output length in seconds: the latest segment/narration end. */
    val outputDurationSeconds: Double
        get() = maxOf(
            segments.maxOfOrNull { it.outputEnd } ?: 0.0,
            narrationSegments.maxOfOrNull { it.outputStart + it.duration } ?: 0.0,
        )
}

/** One cut of the original video placed on the output timeline. */
data class EditPlanSegment(
    val index: Int,
    val sourceStart: Double,
    val sourceEnd: Double,
    val outputStart: Double,
    val outputEnd: Double,
    val text: String,
    val speakerType: String?,
)

/** One subtitle cue on the output timeline (saved as .srt on-device). */
data class EditPlanSubtitleSegment(
    val start: Double,
    val end: Double,
    val text: String,
)

/** One narration clip to mix at [outputStart] on the output timeline. */
data class EditPlanNarrationSegment(
    val index: Int,
    val outputStart: Double,
    val duration: Double,
    val text: String,
    val speakerType: String?,
    /** Relative or absolute audio location; resolved by the API client. */
    val audioUrl: String?,
)

/**
 * Honest outcome notes for a proxy_local finish, shown on the result
 * screen in the selected language only. Flags, not pre-built strings,
 * so a language switch re-renders the note correctly.
 */
data class LocalRenderOutcome(
    /** True = final video rendered on this phone from the original. */
    val renderedLocally: Boolean = false,
    /** True = server fallback video used instead of a local render. */
    val usedServerFallback: Boolean = false,
    /** True = subtitles were wanted but not burned in locally (.srt saved). */
    val subtitleBurnSkipped: Boolean = false,
    /** True = original-subtitle blur was wanted but not done locally. */
    val blurSkipped: Boolean = false,
    /** True = user cancelled the local render; fallback kept, no refund. */
    val localRenderCancelled: Boolean = false,
)
