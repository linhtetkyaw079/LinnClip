package com.linn.linnclip.domain.validation

import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.domain.model.SelectedImage
import com.linn.linnclip.domain.model.SelectedVideo

sealed interface VideoValidation {
    object Valid : VideoValidation
    data class Invalid(val reason: String) : VideoValidation
}

/** Checks a picked video against the LinnClip API upload limits before uploading. */
object VideoValidator {

    /** Largest upload the LinnClip API accepts (20 MB). */
    const val MAX_SIZE_BYTES: Long = 20L * 1024 * 1024

    /** Longest video the LinnClip API accepts (120 minutes). */
    const val MAX_DURATION_MS: Long = 120L * 60 * 1000

    private val SUPPORTED_EXTENSIONS = setOf("mp4", "mov", "mkv", "webm")
    private val SUPPORTED_MIME_TYPES = setOf(
        "video/mp4",
        "video/quicktime",
        "video/x-matroska",
        "video/webm",
    )

    /**
     * [proxyLocal] true (Recap/Subtitles/Voiceover default) lifts the
     * 20 MB cap: only a small proxy is uploaded and the final video is
     * rendered on the phone from the original, however large it is.
     * The duration cap still applies (server analysis + phone render).
     */
    fun validate(video: SelectedVideo, proxyLocal: Boolean = false): VideoValidation {
        val extension = video.displayName.substringAfterLast('.', "").lowercase()
        return when {
            extension !in SUPPORTED_EXTENSIONS &&
                video.mimeType.lowercase() !in SUPPORTED_MIME_TYPES ->
                VideoValidation.Invalid(AppStrings.t("MP4, MOV, MKV, WebM video များသာ ထောက်ပံ့ပါတယ်။", "Only MP4, MOV, MKV or WebM videos are supported."))
            video.sizeBytes <= 0L ->
                VideoValidation.Invalid(AppStrings.t("ရွေးထားတဲ့ video အလွတ်ဖြစ်နေပါတယ်။", "The selected video is empty."))
            !proxyLocal && video.sizeBytes > MAX_SIZE_BYTES ->
                VideoValidation.Invalid(
                    AppStrings.t(
                        "Video က 20 MB ထက် မကြီးရပါ။ ဖိုင်ကြီးရင် proxy တင်ပြီး " +
                            "ဖုန်းမှာ original quality ထုတ်တဲ့ ရွေးချယ်မှုကို ဖွင့်ပါ။",
                        "Videos must be 20 MB or smaller. For a larger file, " +
                            "turn on the small-proxy upload option.",
                    ),
                )
            video.durationMs <= 0L ->
                VideoValidation.Invalid(AppStrings.t("Video အရှည်ကို ဖတ်မရပါ။", "Could not read the video length."))
            video.durationMs > MAX_DURATION_MS ->
                VideoValidation.Invalid(AppStrings.t("Video က 120 မိနစ်ထက် မရှည်ရပါ။", "Videos must be 120 minutes or shorter."))
            else -> VideoValidation.Valid
        }
    }
}

/**
 * Checks Dhamma Studio picks: the source may be audio OR video, and the
 * optional background/monk picks must be images. Same 20 MB / 120 min
 * upload limits as the other tools. A source whose length cannot be
 * read on-device is still accepted (the server measures it); only a
 * known over-long source is rejected here.
 */
object DhammaValidator {

    private val MEDIA_EXTENSIONS = setOf(
        "mp3", "m4a", "wav", "ogg", "aac", "flac",
        "mp4", "mov", "mkv", "webm",
    )
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    fun validateMedia(video: SelectedVideo): VideoValidation {
        val extension = video.displayName.substringAfterLast('.', "").lowercase()
        val mime = video.mimeType.lowercase()
        val typeOk = extension in MEDIA_EXTENSIONS ||
            mime.startsWith("audio/") || mime.startsWith("video/")
        return when {
            !typeOk -> VideoValidation.Invalid(
                AppStrings.t(
                    "အသံဖိုင် (MP3, M4A, WAV) သို့မဟုတ် ဗီဒီယို (MP4, MOV, MKV, WebM) သာ ထောက်ပံ့ပါတယ်။",
                    "Only audio (MP3, M4A, WAV) or video (MP4, MOV, MKV, WebM) is supported.",
                ),
            )
            video.sizeBytes <= 0L -> VideoValidation.Invalid(
                AppStrings.t("ရွေးထားတဲ့ ဖိုင် အလွတ်ဖြစ်နေပါတယ်။", "The selected file is empty."),
            )
            video.sizeBytes > VideoValidator.MAX_SIZE_BYTES -> VideoValidation.Invalid(
                AppStrings.t("ဖိုင်က 20 MB ထက် မကြီးရပါ။", "Files must be 20 MB or smaller."),
            )
            video.durationMs > VideoValidator.MAX_DURATION_MS -> VideoValidation.Invalid(
                AppStrings.t(
                    "120 မိနစ်ထက် မရှည်ရပါ။",
                    "Must be 120 minutes or shorter.",
                ),
            )
            else -> VideoValidation.Valid
        }
    }

    fun validateImage(image: SelectedImage): VideoValidation {
        val extension = image.displayName.substringAfterLast('.', "").lowercase()
        val mime = image.mimeType.lowercase()
        val typeOk = extension in IMAGE_EXTENSIONS || mime.startsWith("image/")
        return when {
            !typeOk -> VideoValidation.Invalid(
                AppStrings.t(
                    "ပုံ (JPG, PNG, WebP) သာ ရွေးပါ။",
                    "Choose an image (JPG, PNG, or WebP).",
                ),
            )
            image.sizeBytes <= 0L -> VideoValidation.Invalid(
                AppStrings.t("ရွေးထားတဲ့ ပုံ အလွတ်ဖြစ်နေပါတယ်။", "The selected image is empty."),
            )
            image.sizeBytes > VideoValidator.MAX_SIZE_BYTES -> VideoValidation.Invalid(
                AppStrings.t("ပုံက 20 MB ထက် မကြီးရပါ။", "Images must be 20 MB or smaller."),
            )
            else -> VideoValidation.Valid
        }
    }
}
