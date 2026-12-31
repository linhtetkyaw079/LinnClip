package com.linn.linnclip.data.repository

import com.linn.linnclip.presentation.common.AppStrings
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.linn.linnclip.data.media.GlVideoTranscoder
import com.linn.linnclip.data.media.LocalAudioMode
import com.linn.linnclip.data.media.LocalRenderEngine
import com.linn.linnclip.data.local.AppErrorLog
import com.linn.linnclip.data.local.LinnClipLibraryStore
import com.linn.linnclip.data.remote.LinnClipApiClient
import com.linn.linnclip.data.remote.LinnClipApiException
import com.linn.linnclip.data.remote.MultipartFilePart
import com.linn.linnclip.data.remote.ProxyUploadMeta
import com.linn.linnclip.domain.model.AppStatus
import com.linn.linnclip.domain.model.DhammaJob
import com.linn.linnclip.domain.model.DhammaSettings
import com.linn.linnclip.domain.model.SelectedImage
import com.linn.linnclip.domain.model.AppUpdate
import com.linn.linnclip.domain.model.EditPlan
import com.linn.linnclip.domain.model.LocalRenderOutcome
import com.linn.linnclip.domain.model.HomeBanner
import com.linn.linnclip.domain.model.LinnClipJob
import com.linn.linnclip.domain.model.RecapScript
import com.linn.linnclip.domain.model.PaymentReceipt
import com.linn.linnclip.domain.model.PaymentRecord
import com.linn.linnclip.domain.model.PlansCatalog
import com.linn.linnclip.domain.model.UserAccount
import com.linn.linnclip.domain.model.LinnClipSettings
import com.linn.linnclip.domain.model.LongToShortJob
import com.linn.linnclip.domain.model.LongToShortSettings
import com.linn.linnclip.domain.model.SplitterJob
import com.linn.linnclip.domain.model.SplitterSettings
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
import com.linn.linnclip.domain.repository.AuthStore
import com.linn.linnclip.domain.repository.LinnClipRepository
import com.linn.linnclip.domain.repository.ProxyFinishResult
import com.linn.linnclip.domain.validation.DhammaValidator
import com.linn.linnclip.domain.validation.VideoValidation
import com.linn.linnclip.domain.validation.VideoValidator
import java.io.File
import java.io.FileInputStream
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

class LinnClipRepositoryImpl(
    private val appContext: Context,
    private val cacheDir: File,
    private val authStore: AuthStore,
    private val libraryStore: LinnClipLibraryStore,
    private val contentResolver: ContentResolver,
    private val videoDir: File,
    private val subtitleDir: File,
    private val voiceoverDir: File,
    private val translateDir: File,
    private val splitterDir: File,
    private val longToShortDir: File,
    private val dhammaDir: File,
    private val onSessionExpired: () -> Unit = {},
) : LinnClipRepository {

    /** Proxy compression + on-phone original-quality rendering. */
    private val localEngine = LocalRenderEngine(appContext, cacheDir)

    override suspend fun submitClip(
        video: SelectedVideo,
        settings: LinnClipSettings,
        onCompressProgress: (Int) -> Unit,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit,
    ): LinnClipJob {
        val validation = VideoValidator.validate(video, settings.proxyLocal)
        if (validation is VideoValidation.Invalid) {
            throw IllegalArgumentException(validation.reason)
        }
        val prepared = if (settings.proxyLocal) {
            prepareProxyUpload(video, onCompressProgress)
        } else {
            PreparedUpload(proxyFile = null, meta = null)
        }
        try {
            val input = openUploadStream(video, prepared)
            return api { client ->
                input.use { stream ->
                    client.uploadClip(
                        input = stream,
                        fileName = uploadFileName(video, prepared),
                        mimeType = uploadMimeType(video, prepared),
                        clip = settings,
                        fileSizeBytes = uploadSizeBytes(video, prepared),
                        onProgress = onProgress,
                        proxy = prepared.meta,
                    )
                }
            }
        } finally {
            prepared.proxyFile?.delete()
        }
    }

    override suspend fun finishRecapProxyLocal(
        job: LinnClipJob,
        original: SelectedVideo,
        useServerFallbackOnly: Boolean,
        onRenderProgress: (Int) -> Unit,
    ): ProxyFinishResult {
        val safeId = safeJobId(job.jobId)
        return finishProxyLocal(
            jobId = job.jobId,
            editPlanUrl = job.editPlanUrl,
            narrationAudioUrl = job.narrationAudioUrl,
            original = original,
            outputFile = File(videoDir, "recap_$safeId.mp4"),
            srtFile = File(videoDir, "recap_$safeId.srt"),
            burnWanted = false,
            copyWhenNoBurn = false,
            audioModeFor = { plan -> narrationAudioMode(plan) },
            useServerFallbackOnly = useServerFallbackOnly,
            onRenderProgress = onRenderProgress,
            fallbackDownload = { client, target ->
                client.downloadVideo(job.jobId, target)
            },
        )
    }

    override suspend fun submitYoutubeClip(url: String, settings: LinnClipSettings): LinnClipJob {
        val trimmed = url.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException(AppStrings.t("YouTube သို့မဟုတ် TikTok link အရင် ထည့်ပါ။", "Paste a YouTube or TikTok link first."))
        }
        return api { client -> client.submitYoutube(trimmed, settings) }
    }

    override suspend fun getJob(jobId: String): LinnClipJob = api { it.getJob(jobId) }

    override suspend fun cancelJob(jobId: String): LinnClipJob = api { it.cancelJob(jobId) }

    override suspend fun getTranscript(jobId: String): TranscriptResult =
        api { it.getTranscript(jobId) }

    override suspend fun getRecapScript(jobId: String): RecapScript =
        api { it.getRecapScript(jobId) }

    override suspend fun rerenderRecap(
        jobId: String,
        script: RecapScript,
    ): LinnClipJob = api { it.rerenderRecap(jobId, script) }

    override suspend fun downloadVideo(jobId: String): File {
        val safeId = jobId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return api { it.downloadVideo(jobId, File(videoDir, "recap_$safeId.mp4")) }
    }

    override suspend fun submitSubtitles(
        video: SelectedVideo,
        settings: SubtitleSettings,
        onCompressProgress: (Int) -> Unit,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit,
    ): SubtitleJob {
        val validation = VideoValidator.validate(video, settings.proxyLocal)
        if (validation is VideoValidation.Invalid) {
            throw IllegalArgumentException(validation.reason)
        }
        val prepared = if (settings.proxyLocal) {
            prepareProxyUpload(video, onCompressProgress)
        } else {
            PreparedUpload(proxyFile = null, meta = null)
        }
        try {
            val input = openUploadStream(video, prepared)
            return api { client ->
                input.use { stream ->
                    client.uploadSubtitles(
                        input = stream,
                        fileName = uploadFileName(video, prepared),
                        mimeType = uploadMimeType(video, prepared),
                        settings = settings,
                        fileSizeBytes = uploadSizeBytes(video, prepared),
                        onProgress = onProgress,
                        proxy = prepared.meta,
                    )
                }
            }
        } finally {
            prepared.proxyFile?.delete()
        }
    }

    override suspend fun finishSubtitlesProxyLocal(
        job: SubtitleJob,
        original: SelectedVideo,
        burnWanted: Boolean,
        useServerFallbackOnly: Boolean,
        onRenderProgress: (Int) -> Unit,
    ): ProxyFinishResult {
        val safeId = safeJobId(job.jobId)
        return finishProxyLocal(
            jobId = job.jobId,
            editPlanUrl = job.editPlanUrl,
            narrationAudioUrl = job.narrationAudioUrl,
            original = original,
            outputFile = File(subtitleDir, "subtitled_$safeId.mp4"),
            srtFile = File(subtitleDir, "subtitles_$safeId.srt"),
            burnWanted = burnWanted,
            copyWhenNoBurn = true,
            audioModeFor = { LocalAudioMode.ORIGINAL_ONLY },
            useServerFallbackOnly = useServerFallbackOnly,
            onRenderProgress = onRenderProgress,
            fallbackDownload = { client, target ->
                client.downloadSubtitleVideo(job.jobId, target)
            },
        )
    }

    override suspend fun submitSubtitleUrl(url: String, settings: SubtitleSettings): SubtitleJob {
        val trimmed = url.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException(AppStrings.t("YouTube သို့မဟုတ် TikTok link အရင် ထည့်ပါ။", "Paste a YouTube or TikTok link first."))
        }
        return api { client -> client.submitSubtitleUrl(trimmed, settings) }
    }

    override suspend fun getSubtitleJob(jobId: String): SubtitleJob =
        api { it.getSubtitleJob(jobId) }

    override suspend fun cancelSubtitleJob(jobId: String): SubtitleJob =
        api { it.cancelSubtitleJob(jobId) }

    override suspend fun downloadSrt(jobId: String): File {
        val safeId = jobId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return api { it.downloadSrt(jobId, File(subtitleDir, "subtitles_$safeId.srt")) }
    }

    override suspend fun downloadSubtitleVideo(jobId: String): File {
        val safeId = jobId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return api { it.downloadSubtitleVideo(jobId, File(subtitleDir, "subtitled_$safeId.mp4")) }
    }

    override suspend fun submitTranslate(
        video: SelectedVideo,
        settings: TranslateSettings,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit,
    ): TranslateJob {
        val validation = VideoValidator.validate(video)
        if (validation is VideoValidation.Invalid) {
            throw IllegalArgumentException(validation.reason)
        }
        val input = contentResolver.openInputStream(Uri.parse(video.uri))
            ?: throw IllegalStateException(AppStrings.t("ရွေးထားတဲ့ video ကို ဖွင့်မရပါ။", "Could not open the selected video."))
        return api { client ->
            input.use { stream ->
                client.uploadTranslate(
                    input = stream,
                    fileName = video.displayName,
                    mimeType = video.mimeType,
                    settings = settings,
                    fileSizeBytes = video.sizeBytes,
                    onProgress = onProgress,
                )
            }
        }
    }

    override suspend fun submitTranslateUrl(
        url: String,
        settings: TranslateSettings,
    ): TranslateJob {
        val trimmed = url.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException(AppStrings.t("YouTube သို့မဟုတ် TikTok link အရင် ထည့်ပါ။", "Paste a YouTube or TikTok link first."))
        }
        return api { client -> client.submitTranslateUrl(trimmed, settings) }
    }

    override suspend fun getTranslateJob(jobId: String): TranslateJob =
        api { it.getTranslateJob(jobId) }

    override suspend fun cancelTranslateJob(jobId: String): TranslateJob =
        api { it.cancelTranslateJob(jobId) }

    override suspend fun downloadTranslateSrt(jobId: String): File {
        val safeId = jobId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return api { it.downloadTranslateSrt(jobId, File(translateDir, "translated_$safeId.srt")) }
    }

    override suspend fun downloadTranslateVideo(jobId: String): File {
        val safeId = jobId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return api {
            it.downloadTranslateVideo(jobId, File(translateDir, "translated_$safeId.mp4"))
        }
    }

    override suspend fun getTranslateTranscript(jobId: String): String =
        api { it.getTranslateTranscript(jobId) }

    override suspend fun submitSplitter(
        video: SelectedVideo,
        settings: SplitterSettings,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit,
    ): SplitterJob {
        val validation = VideoValidator.validate(video)
        if (validation is VideoValidation.Invalid) {
            throw IllegalArgumentException(validation.reason)
        }
        val input = contentResolver.openInputStream(Uri.parse(video.uri))
            ?: throw IllegalStateException(AppStrings.t("ရွေးထားတဲ့ video ကို ဖွင့်မရပါ။", "Could not open the selected video."))
        return api { client ->
            input.use { stream ->
                client.uploadSplitter(
                    input = stream,
                    fileName = video.displayName,
                    mimeType = video.mimeType,
                    settings = settings,
                    fileSizeBytes = video.sizeBytes,
                    onProgress = onProgress,
                )
            }
        }
    }

    override suspend fun submitSplitterUrl(
        url: String,
        settings: SplitterSettings,
    ): SplitterJob {
        val trimmed = url.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException(AppStrings.t("YouTube သို့မဟုတ် TikTok link အရင် ထည့်ပါ။", "Paste a YouTube or TikTok link first."))
        }
        return api { client -> client.submitSplitterUrl(trimmed, settings) }
    }

    override suspend fun getSplitterJob(jobId: String): SplitterJob =
        api { it.getSplitterJob(jobId) }

    override suspend fun cancelSplitterJob(jobId: String): SplitterJob =
        api { it.cancelSplitterJob(jobId) }

    override suspend fun downloadSplitterPart(jobId: String, index: Int): File {
        val safeId = jobId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return api {
            it.downloadSplitterPart(jobId, index, File(splitterDir, "splitter_${safeId}_$index.mp4"))
        }
    }

    override suspend fun submitLongToShort(
        video: SelectedVideo,
        settings: LongToShortSettings,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit,
    ): LongToShortJob {
        val validation = VideoValidator.validate(video)
        if (validation is VideoValidation.Invalid) {
            throw IllegalArgumentException(validation.reason)
        }
        val input = contentResolver.openInputStream(Uri.parse(video.uri))
            ?: throw IllegalStateException(AppStrings.t("ရွေးထားတဲ့ video ကို ဖွင့်မရပါ။", "Could not open the selected video."))
        return api { client ->
            input.use { stream ->
                client.uploadLongToShort(
                    input = stream,
                    fileName = video.displayName,
                    mimeType = video.mimeType,
                    settings = settings,
                    fileSizeBytes = video.sizeBytes,
                    onProgress = onProgress,
                )
            }
        }
    }

    override suspend fun submitLongToShortUrl(
        url: String,
        settings: LongToShortSettings,
    ): LongToShortJob {
        val trimmed = url.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException(AppStrings.t("YouTube သို့မဟုတ် TikTok link အရင် ထည့်ပါ။", "Paste a YouTube or TikTok link first."))
        }
        return api { client -> client.submitLongToShortUrl(trimmed, settings) }
    }

    override suspend fun getLongToShortJob(jobId: String): LongToShortJob =
        api { it.getLongToShortJob(jobId) }

    override suspend fun cancelLongToShortJob(jobId: String): LongToShortJob =
        api { it.cancelLongToShortJob(jobId) }

    override suspend fun downloadLongToShortClip(jobId: String, index: Int): File {
        val safeId = jobId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return api {
            it.downloadLongToShortClip(
                jobId,
                index,
                File(longToShortDir, "longtoshort_${safeId}_$index.mp4"),
            )
        }
    }

    override suspend fun submitDhamma(
        media: SelectedVideo,
        settings: DhammaSettings,
        backgroundImage: SelectedImage?,
        monkImage: SelectedImage?,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit,
    ): DhammaJob {
        val mediaValidation = DhammaValidator.validateMedia(media)
        if (mediaValidation is VideoValidation.Invalid) {
            throw IllegalArgumentException(mediaValidation.reason)
        }
        listOfNotNull(backgroundImage, monkImage).forEach { image ->
            val imageValidation = DhammaValidator.validateImage(image)
            if (imageValidation is VideoValidation.Invalid) {
                throw IllegalArgumentException(imageValidation.reason)
            }
        }
        val input = contentResolver.openInputStream(Uri.parse(media.uri))
            ?: throw IllegalStateException(
                AppStrings.t(
                    "ရွေးထားတဲ့ ဖိုင်ကို ဖွင့်မရပါ။",
                    "Could not open the selected file.",
                ),
            )
        // Optional image streams; closed here after the upload returns.
        val openedImages = mutableListOf<java.io.InputStream>()
        fun imagePart(fieldName: String, image: SelectedImage?): MultipartFilePart? {
            if (image == null) return null
            val stream = contentResolver.openInputStream(Uri.parse(image.uri))
                ?: throw IllegalStateException(
                    AppStrings.t(
                        "ရွေးထားတဲ့ ပုံကို ဖွင့်မရပါ။",
                        "Could not open the selected image.",
                    ),
                )
            openedImages.add(stream)
            return MultipartFilePart(
                fieldName = fieldName,
                input = stream,
                fileName = image.displayName,
                mimeType = image.mimeType,
                fileSizeBytes = image.sizeBytes,
            )
        }
        return try {
            val backgroundPart = imagePart("background_image", backgroundImage)
            val monkPart = imagePart("monk_image", monkImage)
            api { client ->
                input.use { stream ->
                    client.uploadDhamma(
                        input = stream,
                        fileName = media.displayName,
                        mimeType = media.mimeType,
                        settings = settings,
                        backgroundImage = backgroundPart,
                        monkImage = monkPart,
                        fileSizeBytes = media.sizeBytes,
                        onProgress = onProgress,
                    )
                }
            }
        } finally {
            openedImages.forEach { stream -> runCatching { stream.close() } }
            runCatching { input.close() }
        }
    }

    override suspend fun submitDhammaUrl(
        url: String,
        settings: DhammaSettings,
    ): DhammaJob {
        val trimmed = url.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException(AppStrings.t("YouTube သို့မဟုတ် TikTok link အရင် ထည့်ပါ။", "Paste a YouTube or TikTok link first."))
        }
        return api { client -> client.submitDhammaUrl(trimmed, settings) }
    }

    override suspend fun getDhammaJob(jobId: String): DhammaJob =
        api { it.getDhammaJob(jobId) }

    override suspend fun cancelDhammaJob(jobId: String): DhammaJob =
        api { it.cancelDhammaJob(jobId) }

    override suspend fun downloadDhammaVideo(jobId: String): File {
        val safeId = jobId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return api { it.downloadDhammaVideo(jobId, File(dhammaDir, "dhamma_$safeId.mp4")) }
    }

    override suspend fun getVoices(): List<VoiceOption> = api { it.getVoices() }

    override suspend fun downloadVoicePreview(voiceId: String): File {
        val safeId = voiceId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val target = File(voiceoverDir, "preview_$safeId.mp3")
        if (target.isFile && target.length() > 1000) return target
        return api { it.downloadVoicePreview(voiceId, target) }
    }

    override suspend fun getVoiceCloneStatus(): VoiceCloneStatus =
        api { it.getVoiceCloneStatus() }

    override suspend fun uploadVoiceClone(
        sampleUri: String,
        fileName: String,
        mimeType: String,
        fileSizeBytes: Long,
    ): VoiceCloneStatus? {
        val input = contentResolver.openInputStream(Uri.parse(sampleUri))
            ?: throw IllegalStateException(
                AppStrings.t(
                    "ရွေးထားတဲ့ အသံဖိုင်ကို ဖွင့်မရပါ။",
                    "Could not open the selected audio file.",
                ),
            )
        return api { client ->
            input.use { stream ->
                client.uploadVoiceClone(
                    input = stream,
                    fileName = fileName,
                    mimeType = mimeType,
                    fileSizeBytes = fileSizeBytes,
                )
            }
        }
    }

    override suspend fun deleteVoiceClone(): VoiceCloneStatus? =
        api { it.deleteVoiceClone() }

    override suspend fun submitVoiceover(
        video: SelectedVideo,
        settings: VoiceoverSettings,
        onCompressProgress: (Int) -> Unit,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit,
    ): VoiceoverJob {
        val validation = VideoValidator.validate(video, settings.proxyLocal)
        if (validation is VideoValidation.Invalid) {
            throw IllegalArgumentException(validation.reason)
        }
        requireScript(settings)
        val prepared = if (settings.proxyLocal) {
            prepareProxyUpload(video, onCompressProgress)
        } else {
            PreparedUpload(proxyFile = null, meta = null)
        }
        try {
            val input = openUploadStream(video, prepared)
            return api { client ->
                input.use { stream ->
                    client.uploadVoiceover(
                        input = stream,
                        fileName = uploadFileName(video, prepared),
                        mimeType = uploadMimeType(video, prepared),
                        settings = settings,
                        fileSizeBytes = uploadSizeBytes(video, prepared),
                        onProgress = onProgress,
                        proxy = prepared.meta,
                    )
                }
            }
        } finally {
            prepared.proxyFile?.delete()
        }
    }

    override suspend fun finishVoiceoverProxyLocal(
        job: VoiceoverJob,
        original: SelectedVideo,
        useServerFallbackOnly: Boolean,
        onRenderProgress: (Int) -> Unit,
    ): ProxyFinishResult {
        val safeId = safeJobId(job.jobId)
        return finishProxyLocal(
            jobId = job.jobId,
            editPlanUrl = job.editPlanUrl,
            narrationAudioUrl = job.narrationAudioUrl,
            original = original,
            outputFile = File(voiceoverDir, "voiceover_$safeId.mp4"),
            srtFile = File(voiceoverDir, "voiceover_$safeId.srt"),
            burnWanted = false,
            copyWhenNoBurn = false,
            audioModeFor = { plan -> narrationAudioMode(plan) },
            useServerFallbackOnly = useServerFallbackOnly,
            onRenderProgress = onRenderProgress,
            fallbackDownload = { client, target ->
                client.downloadVoiceoverVideo(job.jobId, target)
            },
        )
    }

    override suspend fun submitVoiceoverUrl(
        url: String,
        settings: VoiceoverSettings,
    ): VoiceoverJob {
        val trimmed = url.trim()
        if (trimmed.isBlank()) {
            throw IllegalArgumentException(AppStrings.t("YouTube သို့မဟုတ် TikTok link အရင် ထည့်ပါ။", "Paste a YouTube or TikTok link first."))
        }
        requireScript(settings)
        return api { client -> client.submitVoiceoverUrl(trimmed, settings) }
    }

    override suspend fun getVoiceoverJob(jobId: String): VoiceoverJob =
        api { it.getVoiceoverJob(jobId) }

    override suspend fun cancelVoiceoverJob(jobId: String): VoiceoverJob =
        api { it.cancelVoiceoverJob(jobId) }

    override suspend fun downloadVoiceoverVideo(jobId: String): File {
        val safeId = jobId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return api { it.downloadVoiceoverVideo(jobId, File(voiceoverDir, "voiceover_$safeId.mp4")) }
    }

    override suspend fun getVoiceoverScript(jobId: String): String =
        api { it.getVoiceoverScript(jobId) }

    override suspend fun getVoiceoverEditScript(jobId: String): RecapScript =
        api { it.getVoiceoverEditScript(jobId) }

    override suspend fun rerenderVoiceover(
        jobId: String,
        script: RecapScript,
    ): VoiceoverJob = api { it.rerenderVoiceover(jobId, script) }

    /** A manual voiceover needs script words; auto script needs none. */
    private fun requireScript(settings: VoiceoverSettings) {
        if (!settings.scriptReady) {
            throw IllegalArgumentException(
                AppStrings.t("Script ရေးပေးပါ၊ ဒါမှမဟုတ် Auto script ကို ရွေးပါ။", "Write a script, or choose Auto script."),
            )
        }
    }

    override suspend fun getMe(): UserAccount = api { it.getMe() }

    override suspend fun getBanners(): List<HomeBanner> = api { it.getBanners() }

    override suspend fun getAppUpdate(): AppUpdate = api { it.getAppUpdate() }

    override suspend fun getAppStatus(): AppStatus = api { it.getAppStatus() }

    override suspend fun pingServer(): Long = api { it.pingMillis() }

    override suspend fun submitFeedback(
        category: String,
        message: String,
        appVersion: String?,
    ) {
        api { it.submitFeedback(category, message, appVersion) }
    }

    override suspend fun getPlans(): PlansCatalog = api { it.getPlans() }

    override suspend fun getPayments(): List<PaymentRecord> = api { it.getPayments() }

    override suspend fun submitPayment(
        itemId: String,
        screenshotUri: String,
        fileName: String,
        mimeType: String,
        fileSizeBytes: Long,
    ): PaymentReceipt = api { client ->
        client.submitPayment(
            itemId = itemId,
            // Reopened per attempt inside the client (404 path fallback).
            openInput = { contentResolver.openInputStream(Uri.parse(screenshotUri)) },
            fileName = fileName,
            mimeType = mimeType,
            fileSizeBytes = fileSizeBytes,
        )
    }

    override fun observeLibrary(): Flow<List<SavedClip>> = libraryStore.observe()

    override suspend fun saveToLibrary(
        job: LinnClipJob,
        videoFile: File,
        transcriptText: String,
    ): SavedClip {
        val saved = SavedClip(
            id = job.jobId,
            title = job.title?.ifBlank { DEFAULT_TITLE } ?: DEFAULT_TITLE,
            createdAtMillis = System.currentTimeMillis(),
            videoPath = videoFile.absolutePath,
            transcriptText = transcriptText,
            isDemo = job.isDemo,
        )
        libraryStore.add(saved)
        return saved
    }

    override suspend fun saveToolOutputToLibrary(
        id: String,
        title: String,
        videoFile: File,
        tool: String,
        transcriptText: String,
        isDemo: Boolean,
    ): SavedClip {
        val saved = SavedClip(
            id = id,
            title = title.ifBlank { DEFAULT_TITLE },
            createdAtMillis = System.currentTimeMillis(),
            videoPath = videoFile.absolutePath,
            transcriptText = transcriptText,
            isDemo = isDemo,
            tool = tool,
        )
        libraryStore.add(saved)
        return saved
    }

    override suspend fun deleteFromLibrary(id: String) {
        val entry = libraryStore.observe().first().firstOrNull { it.id == id }
        libraryStore.delete(id)
        entry?.videoPath?.let { path -> File(path).delete() }
    }

    override suspend fun setFavorite(id: String, favorite: Boolean) {
        libraryStore.setFavorite(id, favorite)
    }

    /** A prepared proxy_local upload: proxy file (null = upload the
     * original itself, already small or compression failed small) plus
     * the original-file facts for the form fields. */
    private class PreparedUpload(
        val proxyFile: File?,
        val meta: ProxyUploadMeta?,
    )

    /**
     * Probes the original and, unless it is already small
     * (<=20 MB and <=720p), compresses a <=480p proxy for upload.
     * Compression failure falls back to uploading the original when it
     * is within the server limit; a larger original that cannot be
     * compressed is an honest single-language error, never a silent
     * oversized upload.
     */
    private suspend fun prepareProxyUpload(
        video: SelectedVideo,
        onCompressProgress: (Int) -> Unit,
    ): PreparedUpload {
        val job = currentCoroutineContext()
        val uri = Uri.parse(video.uri)
        val probe = try {
            withContext(Dispatchers.Default) { localEngine.probe(uri) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            null
        }
        val meta = ProxyUploadMeta(
            originalWidth = probe?.width ?: video.width,
            originalHeight = probe?.height ?: video.height,
            originalDurationMs = probe?.durationUs?.div(1000L)
                ?.takeIf { it > 0L } ?: video.durationMs,
            originalSizeBytes = video.sizeBytes,
        )
        if (probe == null) {
            if (video.sizeBytes <= VideoValidator.MAX_SIZE_BYTES) {
                return PreparedUpload(proxyFile = null, meta = meta)
            }
            throw IllegalStateException(compressFailedMessage())
        }
        if (GlVideoTranscoder.isAlreadySmall(
                video.sizeBytes,
                probe.width,
                probe.height,
            )
        ) {
            return PreparedUpload(proxyFile = null, meta = meta)
        }
        onCompressProgress(0)
        val proxyFile = try {
            withContext(Dispatchers.Default) {
                localEngine.compressProxy(
                    sourceUri = uri,
                    probe = probe,
                    isCancelled = { !job.isActive },
                    onProgress = onCompressProgress,
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppErrorLog.record(error.message)
            null
        }
        if (proxyFile != null) {
            return PreparedUpload(proxyFile = proxyFile, meta = meta)
        }
        if (video.sizeBytes <= VideoValidator.MAX_SIZE_BYTES) {
            // Honest fallback: upload the original, still proxy_local
            // so the final render happens on the phone.
            return PreparedUpload(proxyFile = null, meta = meta)
        }
        throw IllegalStateException(compressFailedMessage())
    }

    private fun compressFailedMessage(): String = AppStrings.t(
        "ဒီ video ကို ဖုန်းမှာ proxy အဖြစ် ချုံ့မရပါ၊ မူရင်းဖိုင်ကလည်း " +
            "20 MB ထက် ကြီးနေပါတယ်။ တခြား video ရွေးပါ သို့မဟုတ် " +
            "တိုတဲ့ video သုံးပါ။",
        "This video could not be compressed to a proxy on the phone, " +
            "and the original is over 20 MB. Choose another or a " +
            "shorter video.",
    )

    private fun openUploadStream(
        video: SelectedVideo,
        prepared: PreparedUpload,
    ): java.io.InputStream {
        val proxyFile = prepared.proxyFile
        if (proxyFile != null) return FileInputStream(proxyFile)
        return contentResolver.openInputStream(Uri.parse(video.uri))
            ?: throw IllegalStateException(
                AppStrings.t(
                    "ရွေးထားတဲ့ video ကို ဖွင့်မရပါ။",
                    "Could not open the selected video.",
                ),
            )
    }

    private fun uploadFileName(video: SelectedVideo, prepared: PreparedUpload): String =
        if (prepared.proxyFile != null) "proxy.mp4" else video.displayName

    private fun uploadMimeType(video: SelectedVideo, prepared: PreparedUpload): String =
        if (prepared.proxyFile != null) "video/mp4" else video.mimeType

    private fun uploadSizeBytes(video: SelectedVideo, prepared: PreparedUpload): Long =
        prepared.proxyFile?.length() ?: video.sizeBytes

    private fun safeJobId(jobId: String): String =
        jobId.replace(Regex("[^A-Za-z0-9_-]"), "_")

    /** Narration over low original, narration only, or original only. */
    private fun narrationAudioMode(plan: EditPlan): LocalAudioMode = when {
        plan.narrationSegments.isEmpty() && plan.keepOriginal ->
            LocalAudioMode.ORIGINAL_ONLY
        plan.keepOriginal -> LocalAudioMode.NARRATION_OVER_ORIGINAL
        else -> LocalAudioMode.NARRATION_ONLY
    }

    /**
     * Shared proxy_local finish: edit plan -> narration downloads ->
     * on-phone render from the original (or stream-copy for subtitles
     * without burn). Any failure before/during the local render falls
     * back to the server fallback video with an honest outcome flag;
     * cancellation propagates (the caller keeps the fallback for a
     * later retry and never claims a refund for a completed job).
     */
    private suspend fun finishProxyLocal(
        jobId: String,
        editPlanUrl: String?,
        narrationAudioUrl: String?,
        original: SelectedVideo,
        outputFile: File,
        srtFile: File,
        burnWanted: Boolean,
        copyWhenNoBurn: Boolean,
        audioModeFor: (EditPlan) -> LocalAudioMode,
        useServerFallbackOnly: Boolean,
        onRenderProgress: (Int) -> Unit,
        fallbackDownload: suspend (LinnClipApiClient, File) -> File,
    ): ProxyFinishResult {
        val job = currentCoroutineContext()
        var plan: EditPlan? = null
        val narrationTemps = mutableListOf<File>()
        try {
            if (useServerFallbackOnly) {
                val file = api { client -> fallbackDownload(client, outputFile) }
                return ProxyFinishResult(
                    videoFile = file,
                    srtFile = null,
                    outcome = LocalRenderOutcome(usedServerFallback = true),
                )
            }
            val fetchedPlan = if (editPlanUrl.isNullOrBlank()) {
                null
            } else {
                try {
                    api { client -> client.getEditPlan(editPlanUrl) }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    AppErrorLog.record(error.message)
                    null
                }
            }
            plan = fetchedPlan
            if (fetchedPlan == null) {
                val file = api { client -> fallbackDownload(client, outputFile) }
                return ProxyFinishResult(
                    videoFile = file,
                    srtFile = null,
                    outcome = LocalRenderOutcome(usedServerFallback = true),
                )
            }
            // Narration clips: one file per segment. A single combined
            // narration file (job-level URL) covers the all-missing
            // case; a partially missing set is a failure, because
            // rendering with silent gaps would be wrong output.
            val narrationFiles = HashMap<Int, File>()
            val segments = fetchedPlan.narrationSegments
            if (segments.isNotEmpty()) {
                val allMissing = segments.all { it.audioUrl.isNullOrBlank() }
                if (allMissing && !narrationAudioUrl.isNullOrBlank()) {
                    val target = File(
                        cacheDir,
                        "narration_${safeJobId(jobId)}_combined.audio",
                    )
                    narrationTemps.add(target)
                    api { client ->
                        client.downloadResolvedUrl(narrationAudioUrl, target)
                    }
                    narrationFiles[segments.first().index] = target
                } else {
                    for (segment in segments) {
                        val audioUrl = segment.audioUrl
                        if (audioUrl.isNullOrBlank()) {
                            throw IllegalStateException(
                                "Narration audio missing for a segment",
                            )
                        }
                        val target = File(
                            cacheDir,
                            "narration_${safeJobId(jobId)}_${segment.index}.audio",
                        )
                        narrationTemps.add(target)
                        api { client ->
                            client.downloadResolvedUrl(audioUrl, target)
                        }
                        narrationFiles[segment.index] = target
                    }
                }
            }
            onRenderProgress(0)
            val uri = Uri.parse(original.uri)
            withContext(Dispatchers.Default) {
                val probe = localEngine.probe(uri)
                if (copyWhenNoBurn && !burnWanted) {
                    localEngine.copyOriginal(
                        sourceUri = uri,
                        probe = probe,
                        plan = fetchedPlan,
                        outputFile = outputFile,
                        isCancelled = { !job.isActive },
                        onProgress = onRenderProgress,
                    )
                } else {
                    localEngine.renderLocal(
                        sourceUri = uri,
                        probe = probe,
                        plan = fetchedPlan,
                        audioMode = audioModeFor(fetchedPlan),
                        narrationFiles = narrationFiles,
                        outputFile = outputFile,
                        isCancelled = { !job.isActive },
                        onProgress = onRenderProgress,
                    )
                }
            }
            val srtWritten = runCatching {
                localEngine.writeSrt(fetchedPlan, srtFile)
            }.getOrDefault(false)
            return ProxyFinishResult(
                videoFile = outputFile,
                srtFile = if (srtWritten) srtFile else null,
                outcome = LocalRenderOutcome(
                    renderedLocally = true,
                    subtitleBurnSkipped = burnWanted ||
                        (fetchedPlan.subtitlesEnabled &&
                            fetchedPlan.subtitleSegments.isNotEmpty()),
                    blurSkipped = fetchedPlan.blurOriginalSubtitles,
                ),
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppErrorLog.record(error.message)
            // Honest fallback: the server-rendered video (plan URL when
            // known, else the tool's normal video endpoint).
            val fallbackUrl = plan?.fallbackVideoUrl
            val file = if (!fallbackUrl.isNullOrBlank()) {
                api { client -> client.downloadResolvedUrl(fallbackUrl, outputFile) }
            } else {
                api { client -> fallbackDownload(client, outputFile) }
            }
            val srtWritten = plan?.let { fetched ->
                runCatching { localEngine.writeSrt(fetched, srtFile) }
                    .getOrDefault(false)
            } ?: false
            return ProxyFinishResult(
                videoFile = file,
                srtFile = if (srtWritten) srtFile else null,
                outcome = LocalRenderOutcome(usedServerFallback = true),
            )
        } finally {
            narrationTemps.forEach { file -> runCatching { file.delete() } }
        }
    }

    /**
     * Runs an API call with the stored session token. When the server
     * rejects the token (401), the session is cleared and
     * [onSessionExpired] fires so the UI returns to the Login screen.
     */
    private suspend fun <T> api(block: suspend (LinnClipApiClient) -> T): T {
        val session = authStore.observeSession().first()
            ?: throw LinnClipApiException(
                "Session expired. Please log in again.",
                unauthorized = true,
            )
        return try {
            block(LinnClipApiClient(token = session.token))
        } catch (error: LinnClipApiException) {
            AppErrorLog.record(error.message)
            if (error.unauthorized) {
                authStore.clearSession()
                onSessionExpired()
            }
            throw error
        }
    }

    private companion object {
        const val DEFAULT_TITLE = "Untitled recap"
    }
}
