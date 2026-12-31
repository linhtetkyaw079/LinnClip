package com.linn.linnclip.domain.repository

import com.linn.linnclip.domain.model.AppStatus
import com.linn.linnclip.domain.model.DhammaJob
import com.linn.linnclip.domain.model.DhammaSettings
import com.linn.linnclip.domain.model.SelectedImage
import com.linn.linnclip.domain.model.AppUpdate
import com.linn.linnclip.domain.model.HomeBanner
import com.linn.linnclip.domain.model.LinnClipJob
import com.linn.linnclip.domain.model.LongToShortJob
import com.linn.linnclip.domain.model.LocalRenderOutcome
import com.linn.linnclip.domain.model.LongToShortSettings
import com.linn.linnclip.domain.model.SplitterJob
import com.linn.linnclip.domain.model.SplitterSettings
import com.linn.linnclip.domain.model.RecapScript
import com.linn.linnclip.domain.model.PaymentReceipt
import com.linn.linnclip.domain.model.PaymentRecord
import com.linn.linnclip.domain.model.PlansCatalog
import com.linn.linnclip.domain.model.UserAccount
import com.linn.linnclip.domain.model.LinnClipSettings
import com.linn.linnclip.domain.model.SavedClip
import com.linn.linnclip.domain.model.SelectedVideo
import com.linn.linnclip.domain.model.SubtitleJob
import com.linn.linnclip.domain.model.SubtitleSettings
import com.linn.linnclip.domain.model.TranslateJob
import com.linn.linnclip.domain.model.TranslateSettings
import com.linn.linnclip.domain.model.TranscriptResult
import com.linn.linnclip.domain.model.VoiceCloneStatus
import com.linn.linnclip.domain.model.VoiceOption
import com.linn.linnclip.domain.model.VoiceoverJob
import com.linn.linnclip.domain.model.VoiceoverSettings
import java.io.File
import kotlinx.coroutines.flow.Flow

/**
 * Result of finishing a proxy_local job on the phone: the final video
 * (rendered locally from the original, or the server fallback), the
 * .srt saved next to it when subtitle cues existed, and honest
 * outcome flags for the result screen note.
 */
data class ProxyFinishResult(
    val videoFile: File,
    val srtFile: File?,
    val outcome: LocalRenderOutcome,
)

/**
 * Clip jobs run on the backend; the app uploads, polls, and downloads.
 * The library stays on-device. Recap/Subtitles/Voiceover file uploads
 * default to proxy_local: a small proxy is uploaded for analysis and
 * the final video is rendered on the phone at original quality.
 */
interface LinnClipRepository {
    /**
     * Uploads the picked video and starts a clip job on the server.
     * [onProgress] reports real bytes sent / total bytes during the upload.
     */
    suspend fun submitClip(
        video: SelectedVideo,
        settings: LinnClipSettings,
        onCompressProgress: (Int) -> Unit = {},
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): LinnClipJob

    /**
     * Finishes a completed proxy_local recap: fetches the edit plan,
     * downloads narration clips, renders from the original file.
     * Any local failure falls back to the server fallback video.
     * [useServerFallbackOnly] skips the local render (user cancelled
     * it once; the fallback is kept, no refund is claimed).
     */
    suspend fun finishRecapProxyLocal(
        job: LinnClipJob,
        original: SelectedVideo,
        useServerFallbackOnly: Boolean = false,
        onRenderProgress: (Int) -> Unit = {},
    ): ProxyFinishResult

    /** Starts a clip job from a YouTube or TikTok link; the server downloads it. */
    suspend fun submitYoutubeClip(url: String, settings: LinnClipSettings): LinnClipJob

    suspend fun getJob(jobId: String): LinnClipJob

    suspend fun cancelJob(jobId: String): LinnClipJob

    suspend fun getTranscript(jobId: String): TranscriptResult

    /** Editable narration script of a finished recap (Preview/Library edit). */
    suspend fun getRecapScript(jobId: String): RecapScript

    /** Re-render with edited text; first per original job is free. */
    suspend fun rerenderRecap(jobId: String, script: RecapScript): LinnClipJob

    /** Downloads the finished clip video into app-private storage. */
    suspend fun downloadVideo(jobId: String): File

    /**
     * Uploads the picked video and starts a subtitles job on the server.
     * [onProgress] reports real bytes sent / total bytes during the upload.
     */
    suspend fun submitSubtitles(
        video: SelectedVideo,
        settings: SubtitleSettings,
        onCompressProgress: (Int) -> Unit = {},
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): SubtitleJob

    /** Finishes a completed proxy_local subtitles job on the phone. */
    suspend fun finishSubtitlesProxyLocal(
        job: SubtitleJob,
        original: SelectedVideo,
        burnWanted: Boolean,
        useServerFallbackOnly: Boolean = false,
        onRenderProgress: (Int) -> Unit = {},
    ): ProxyFinishResult

    /** Starts a subtitles job from a YouTube or TikTok link; the server downloads it. */
    suspend fun submitSubtitleUrl(url: String, settings: SubtitleSettings): SubtitleJob

    suspend fun getSubtitleJob(jobId: String): SubtitleJob

    suspend fun cancelSubtitleJob(jobId: String): SubtitleJob

    /** Downloads the finished .srt file into app-private storage. */
    suspend fun downloadSrt(jobId: String): File

    /** Downloads the video with subtitles burned in into app-private storage. */
    suspend fun downloadSubtitleVideo(jobId: String): File

    /**
     * Uploads the picked video and starts a translate job on the server
     * (translated subtitles only, original audio kept).
     * [onProgress] reports real bytes sent / total bytes during the upload.
     */
    suspend fun submitTranslate(
        video: SelectedVideo,
        settings: TranslateSettings,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): TranslateJob

    /** Starts a translate job from a YouTube or TikTok link; the server downloads it. */
    suspend fun submitTranslateUrl(url: String, settings: TranslateSettings): TranslateJob

    suspend fun getTranslateJob(jobId: String): TranslateJob

    suspend fun cancelTranslateJob(jobId: String): TranslateJob

    /** Downloads the translated .srt file into app-private storage. */
    suspend fun downloadTranslateSrt(jobId: String): File

    /** Downloads the video with translated subtitles burned in into app-private storage. */
    suspend fun downloadTranslateVideo(jobId: String): File

    /** Fetches the translated subtitle text, when the job did not carry it. */
    suspend fun getTranslateTranscript(jobId: String): String

    /** Voices the server offers for voiceover (and recap narration). */
    suspend fun getVoices(): List<VoiceOption>

    /** Sample mp3 for a voice picker preview (device-cached). */
    suspend fun downloadVoicePreview(voiceId: String): File

    /** Own-voice state: sample uploaded / admin configured / ready. */
    suspend fun getVoiceCloneStatus(): VoiceCloneStatus

    /**
     * Uploads the user's own-voice sample at [sampleUri] (consent was
     * collected in Settings). Returns the server's status when it sent
     * one, else null.
     */
    suspend fun uploadVoiceClone(
        sampleUri: String,
        fileName: String,
        mimeType: String,
        fileSizeBytes: Long,
    ): VoiceCloneStatus?

    /** Deletes the user's uploaded voice sample from the server. */
    suspend fun deleteVoiceClone(): VoiceCloneStatus?

    /**
     * Uploads the picked video and starts a voiceover job on the server.
     * [onProgress] reports real bytes sent / total bytes during the upload.
     */
    suspend fun submitVoiceover(
        video: SelectedVideo,
        settings: VoiceoverSettings,
        onCompressProgress: (Int) -> Unit = {},
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): VoiceoverJob

    /** Finishes a completed proxy_local voiceover job on the phone. */
    suspend fun finishVoiceoverProxyLocal(
        job: VoiceoverJob,
        original: SelectedVideo,
        useServerFallbackOnly: Boolean = false,
        onRenderProgress: (Int) -> Unit = {},
    ): ProxyFinishResult

    /** Starts a voiceover job from a YouTube or TikTok link; the server downloads it. */
    suspend fun submitVoiceoverUrl(url: String, settings: VoiceoverSettings): VoiceoverJob

    suspend fun getVoiceoverJob(jobId: String): VoiceoverJob

    suspend fun cancelVoiceoverJob(jobId: String): VoiceoverJob

    /** Downloads the finished voiceover video into app-private storage. */
    suspend fun downloadVoiceoverVideo(jobId: String): File

    /** Fetches the script that was spoken, when the job did not carry it. */
    suspend fun getVoiceoverScript(jobId: String): String

    /**
     * Editable voiceover script (Result/Library edit), in the shared
     * [RecapScript] shape: one segment with the whole script.
     */
    suspend fun getVoiceoverEditScript(jobId: String): RecapScript

    /** Re-render with the edited script; first per original job is free. */
    suspend fun rerenderVoiceover(jobId: String, script: RecapScript): VoiceoverJob

    /**
     * Uploads the picked video and starts a splitter job on the server
     * (cut into parts of settings.partMinutes). [onProgress] reports
     * real bytes sent / total bytes during the upload.
     */
    suspend fun submitSplitter(
        video: SelectedVideo,
        settings: SplitterSettings,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): SplitterJob

    /** Starts a splitter job from a YouTube or TikTok link. */
    suspend fun submitSplitterUrl(url: String, settings: SplitterSettings): SplitterJob

    suspend fun getSplitterJob(jobId: String): SplitterJob

    suspend fun cancelSplitterJob(jobId: String): SplitterJob

    /** Downloads one finished part into app-private storage. */
    suspend fun downloadSplitterPart(jobId: String, index: Int): File

    /**
     * Uploads the picked video and starts a long-to-short job on the
     * server (settings.clipCount short clips, original audio +
     * Myanmar subtitles). [onProgress] reports real upload bytes.
     */
    suspend fun submitLongToShort(
        video: SelectedVideo,
        settings: LongToShortSettings,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): LongToShortJob

    /** Starts a long-to-short job from a YouTube or TikTok link. */
    suspend fun submitLongToShortUrl(
        url: String,
        settings: LongToShortSettings,
    ): LongToShortJob

    suspend fun getLongToShortJob(jobId: String): LongToShortJob

    suspend fun cancelLongToShortJob(jobId: String): LongToShortJob

    /** Downloads one finished short clip into app-private storage. */
    suspend fun downloadLongToShortClip(jobId: String, index: Int): File

    /**
     * Uploads the picked audio/video file and starts a Dhamma Studio
     * job, with the optional custom background / monk images.
     * [onProgress] reports real upload bytes.
     */
    suspend fun submitDhamma(
        media: SelectedVideo,
        settings: DhammaSettings,
        backgroundImage: SelectedImage?,
        monkImage: SelectedImage?,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): DhammaJob

    /** Starts a Dhamma Studio job from a YouTube or TikTok link. */
    suspend fun submitDhammaUrl(url: String, settings: DhammaSettings): DhammaJob

    suspend fun getDhammaJob(jobId: String): DhammaJob

    suspend fun cancelDhammaJob(jobId: String): DhammaJob

    /** Downloads the finished Dhamma video into app-private storage. */
    suspend fun downloadDhammaVideo(jobId: String): File

    /** The signed-in account: plan, expiry and credit balance. */
    suspend fun getMe(): UserAccount

    /** Active Home banners; empty hides the Home slider. */
    suspend fun getBanners(): List<HomeBanner>

    /** Admin-set latest version + APK link; null fields = no prompt. */
    suspend fun getAppUpdate(): AppUpdate

    /** Maintenance state + admin message + update info. */
    suspend fun getAppStatus(): AppStatus

    /** Health-check round trip in milliseconds (Debug screen). */
    suspend fun pingServer(): Long

    /** Sends feedback (bug/feature/other) to the admin via the server. */
    suspend fun submitFeedback(
        category: String,
        message: String,
        appVersion: String?,
    )

    /** Plans, credit pack, tool costs and payment numbers. */
    suspend fun getPlans(): PlansCatalog

    /** The user's submitted payments with their review status. */
    suspend fun getPayments(): List<PaymentRecord>

    /**
     * Submits a manual-payment screenshot for [itemId] (a plan id or the
     * credit pack id). [screenshotUri] is the picked image; the payment
     * stays pending until the admin approves it.
     */
    suspend fun submitPayment(
        itemId: String,
        screenshotUri: String,
        fileName: String,
        mimeType: String,
        fileSizeBytes: Long,
    ): PaymentReceipt

    fun observeLibrary(): Flow<List<SavedClip>>

    suspend fun saveToLibrary(job: LinnClipJob, videoFile: File, transcriptText: String): SavedClip

    /**
     * Saves one finished tool output (e.g. a splitter part or a
     * long-to-short clip) to the on-device library under [tool], so it
     * displays with its tool label. [id] must be unique per output.
     */
    suspend fun saveToolOutputToLibrary(
        id: String,
        title: String,
        videoFile: File,
        tool: String,
        transcriptText: String = "",
        isDemo: Boolean = false,
    ): SavedClip

    suspend fun deleteFromLibrary(id: String)

    suspend fun setFavorite(id: String, favorite: Boolean)
}
