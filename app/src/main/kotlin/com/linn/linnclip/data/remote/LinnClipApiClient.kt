package com.linn.linnclip.data.remote

import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.domain.model.AppStatus
import com.linn.linnclip.domain.model.AppUpdate
import com.linn.linnclip.domain.model.AuthSession
import com.linn.linnclip.domain.model.CreditPack
import com.linn.linnclip.domain.model.DhammaJob
import com.linn.linnclip.domain.model.EditPlan
import com.linn.linnclip.domain.model.EditPlanNarrationSegment
import com.linn.linnclip.domain.model.EditPlanSegment
import com.linn.linnclip.domain.model.EditPlanSubtitleSegment
import com.linn.linnclip.domain.model.RENDER_MODE_PROXY_LOCAL
import com.linn.linnclip.domain.model.DhammaSettings
import com.linn.linnclip.domain.model.HomeBanner
import com.linn.linnclip.domain.model.InsufficientCredits
import com.linn.linnclip.domain.model.PaymentNumbers
import com.linn.linnclip.domain.model.PaymentReceipt
import com.linn.linnclip.domain.model.PaymentRecord
import com.linn.linnclip.domain.model.PlanOption
import com.linn.linnclip.domain.model.PlansCatalog
import com.linn.linnclip.domain.model.ToolCosts
import com.linn.linnclip.domain.model.UserAccount
import com.linn.linnclip.domain.model.JobStatus
import com.linn.linnclip.domain.model.LinnClipJob
import com.linn.linnclip.domain.model.LinnClipSettings
import com.linn.linnclip.domain.model.LongToShortJob
import com.linn.linnclip.domain.model.LongToShortSettings
import com.linn.linnclip.domain.model.MultiVideoJob
import com.linn.linnclip.domain.model.OutputVideoItem
import com.linn.linnclip.domain.model.SplitterJob
import com.linn.linnclip.domain.model.SplitterSettings
import com.linn.linnclip.domain.model.RecapScript
import com.linn.linnclip.domain.model.RecapScriptSegment
import com.linn.linnclip.domain.model.SubtitleJob
import com.linn.linnclip.domain.model.SubtitleSettings
import com.linn.linnclip.domain.model.TranslateJob
import com.linn.linnclip.domain.model.TranslateSettings
import com.linn.linnclip.domain.model.TranscriptResult
import com.linn.linnclip.domain.model.TranscriptSegment
import com.linn.linnclip.domain.model.VoiceCloneStatus
import com.linn.linnclip.domain.model.VoiceOption
import com.linn.linnclip.domain.model.VoiceoverJob
import com.linn.linnclip.domain.model.VoiceoverSettings
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * A LinnClip API failure with a message that is safe to show to the user as-is.
 * [unauthorized] is true when the session token was rejected (HTTP 401) and
 * the user must log in again.
 */
class LinnClipApiException(
    message: String,
    val unauthorized: Boolean = false,
    /** Set on HTTP 409 already_running: the previous job still running. */
    val runningJobId: String? = null,
    /** HTTP status when the server answered; null for network failures. */
    val httpCode: Int? = null,
    /** Set on HTTP 402 insufficient_credits: needed vs balance. */
    val insufficientCredits: InsufficientCredits? = null,
) : Exception(message)

/**
 * One extra file part of a multipart upload (e.g. a Dhamma job's
 * optional background/monk image). The caller keeps ownership of
 * [input] and closes it after the upload returns.
 */
class MultipartFilePart(
    val fieldName: String,
    val input: InputStream,
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long = 0L,
    val defaultFileName: String = "image.jpg",
    val defaultMimeType: String = "image/jpeg",
)

/**
 * Original-file facts sent with a proxy_local upload: the uploaded
 * file is a small proxy (or the original itself when already small),
 * and the server analyses it while the phone keeps the original for
 * the final render. Null = classic server-render upload.
 */
class ProxyUploadMeta(
    val originalWidth: Int,
    val originalHeight: Int,
    val originalDurationMs: Long,
    val originalSizeBytes: Long,
)

/**
 * Client for Linn's LinnClip API (job-based: upload, poll, transcript, download).
 * Plain HttpURLConnection + org.json, matching the rest of the app — no extra
 * dependencies. Server error details are passed through unchanged.
 *
 * Auth is the Telegram code login: [token] is the bearer token issued by
 * [verifyCode]; pass null only for the login call itself and [health].
 * The base URL is a code constant — users never type a server address,
 * API key, or Telegram ID.
 */
class LinnClipApiClient(private val token: String?) {

    private val baseUrl: String = BASE_URL

    /**
     * Exchanges the 6-digit code from @Linncliploginbot for a session.
     * The code itself is the credential, so no auth header is sent.
     */
    suspend fun verifyCode(code: String): AuthSession = withContext(Dispatchers.IO) {
        val body = JSONObject().put("code", code.trim()).toString()
        val json = JSONObject(postJson("api/v1/auth/verify", body))
        val sessionToken = json.optString("token")
        val telegramId = json.optLong("telegram_id", 0L)
        if (sessionToken.isBlank() || telegramId == 0L) {
            throw LinnClipApiException("Login failed. Please get a new code and try again.")
        }
        AuthSession(token = sessionToken, telegramId = telegramId)
    }

    /** Public health check (no auth). Returns the server status string. */
    suspend fun health(): String = withContext(Dispatchers.IO) {
        val body = request("GET", "api/v1/health", auth = false)
        JSONObject(body).optString("status").ifBlank { "ok" }
    }

    /** Health-check round trip in milliseconds (Debug screen). */
    suspend fun pingMillis(): Long {
        val started = System.currentTimeMillis()
        health()
        return System.currentTimeMillis() - started
    }

    /** Sends user feedback; the admin gets it as a bot DM. */
    suspend fun submitFeedback(
        category: String,
        message: String,
        appVersion: String?,
    ) = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("category", category)
            .put("message", message)
            .put("app_version", appVersion ?: JSONObject.NULL)
            .toString()
        postJson("api/v1/feedback", body, auth = true)
        Unit
    }

    /**
     * Checks the session token against an authenticated, read-only
     * endpoint. Health alone cannot do this: it needs no auth, so an
     * expired token would still look "connected" until the first upload.
     */
    suspend fun verifySession() = withContext(Dispatchers.IO) {
        request("GET", "api/v1/voices")
        Unit
    }

    /**
     * Uploads [input] as a new clip job. The caller keeps ownership of [input].
     *
     * [onProgress] reports real bytes sent / total request bytes, throttled
     * to whole-percent changes. When [fileSizeBytes] is known (MediaStore
     * metadata for a picked file) the request uses fixed-length streaming
     * so the total is exact; otherwise it falls back to chunked streaming
     * and [onProgress] is called per chunk with a total of 0. Cancelling
     * the coroutine disconnects the request and propagates
     * [CancellationException] — it is never turned into a network error.
     */
    suspend fun uploadClip(
        input: InputStream,
        fileName: String,
        mimeType: String,
        clip: LinnClipSettings,
        fileSizeBytes: Long = 0L,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
        proxy: ProxyUploadMeta? = null,
    ): LinnClipJob = parseJob(
        uploadMultipart(
            path = "api/v1/recaps/upload",
            fields = listOf(
                "narration_language" to clip.language.code,
                "recap_length" to clip.length.code,
                "aspect_ratio" to ASPECT_RATIO,
                "subtitles_enabled" to clip.subtitles.toString(),
                "blur_original_subtitles" to clip.blurOriginalSubtitles.toString(),
                "keep_original" to clip.keepOriginal.toString(),
                "character_voices" to clip.characterVoices.toString(),
                "voice" to clip.voiceCode,
            ) + proxyFields(proxy),
            input = input,
            fileName = fileName,
            mimeType = mimeType,
            fileSizeBytes = fileSizeBytes,
            onProgress = onProgress,
        ),
    )

    /**
     * Uploads [input] as a new subtitles job. Same upload mechanics and
     * progress reporting as [uploadClip]; only the form fields differ.
     */
    suspend fun uploadSubtitles(
        input: InputStream,
        fileName: String,
        mimeType: String,
        settings: SubtitleSettings,
        fileSizeBytes: Long = 0L,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
        proxy: ProxyUploadMeta? = null,
    ): SubtitleJob = parseSubtitleJob(
        uploadMultipart(
            path = "api/v1/subtitles/upload",
            fields = listOf(
                "language" to settings.language.code,
                "burn" to settings.burn.toString(),
            ) + proxyFields(proxy),
            input = input,
            fileName = fileName,
            mimeType = mimeType,
            fileSizeBytes = fileSizeBytes,
            onProgress = onProgress,
        ),
    )

    /**
     * POSTs [input] as the "file" part of a multipart form with [fields]
     * and returns the response body. The caller keeps ownership of [input].
     */
    private suspend fun uploadMultipart(
        path: String,
        fields: List<Pair<String, String>>,
        input: InputStream,
        fileName: String,
        mimeType: String,
        fileSizeBytes: Long,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit,
        fileFieldName: String = "file",
        defaultFileName: String = "video.mp4",
        defaultMimeType: String = "video/mp4",
        extraFiles: List<MultipartFilePart> = emptyList(),
    ): String = withContext(Dispatchers.IO) {
        val boundary = "----LinnClipBoundary" + System.currentTimeMillis()
        fun field(name: String, value: String): String =
            "--$boundary\r\n" +
                "Content-Disposition: form-data; name=\"$name\"\r\n\r\n" +
                "$value\r\n"
        fun fileHeader(partName: String, partFileName: String, partMimeType: String): String =
            "--$boundary\r\n" +
                "Content-Disposition: form-data; name=\"$partName\"; " +
                "filename=\"${partFileName.replace("\"", "")}\"\r\n" +
                "Content-Type: $partMimeType\r\n\r\n"
        val safeName = fileName.replace("\"", "").ifBlank { defaultFileName }
        val prefix = (
            fields.joinToString(separator = "") { (name, value) -> field(name, value) } +
                fileHeader(fileFieldName, safeName, mimeType.ifBlank { defaultMimeType })
            ).toByteArray(Charsets.UTF_8)
        // Extra file parts follow the main file, each preceded by CRLF.
        val extraHeaders = extraFiles.map { part ->
            ("\r\n" + fileHeader(
                part.fieldName,
                part.fileName.ifBlank { part.defaultFileName },
                part.mimeType.ifBlank { part.defaultMimeType },
            )).toByteArray(Charsets.UTF_8)
        }
        val suffix = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        // Fixed-length mode requires the declared total to match exactly,
        // so it is used only when every file size is known; else chunked.
        val extraBytes = extraFiles.sumOf { it.fileSizeBytes }
        val extraHeaderBytes = extraHeaders.sumOf { it.size }
        val totalBytes = if (fileSizeBytes > 0L &&
            extraFiles.all { it.fileSizeBytes > 0L }
        ) {
            prefix.size + fileSizeBytes + extraHeaderBytes + extraBytes + suffix.size
        } else {
            0L
        }

        val connection = open(path, auth = true)
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.readTimeout = TRANSFER_TIMEOUT_MS
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        if (totalBytes > 0L) {
            connection.setFixedLengthStreamingMode(totalBytes)
        } else {
            connection.setChunkedStreamingMode(0)
        }
        // A blocked socket write cannot see coroutine cancellation, so
        // disconnecting on cancel is what actually stops the upload.
        // A plain watcher thread polling Job.isCancelled is used instead
        // of Job.invokeOnCancellation, which Code Assist's coroutines
        // stubs do not resolve (build error 2026-12-21).
        val uploadJob = currentCoroutineContext()[Job]
        val uploadDone = java.util.concurrent.atomic.AtomicBoolean(false)
        val cancelWatcher = Thread {
            while (!uploadDone.get()) {
                if (uploadJob?.isCancelled == true) {
                    connection.disconnect()
                    break
                }
                try {
                    Thread.sleep(200L)
                } catch (ignored: InterruptedException) {
                    break
                }
            }
        }
        cancelWatcher.isDaemon = true
        cancelWatcher.start()
        try {
            connection.outputStream.use { out ->
                out.write(prefix)
                var sentBytes = prefix.size.toLong()
                var fileBytesSent = 0L
                var lastPercent = -1
                if (totalBytes > 0L) onProgress(sentBytes, totalBytes)
                val buffer = ByteArray(UPLOAD_BUFFER_SIZE)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    fileBytesSent += read
                    sentBytes += read
                    if (totalBytes > 0L) {
                        val percent = (sentBytes * 100L / totalBytes).toInt()
                        if (percent != lastPercent) {
                            lastPercent = percent
                            onProgress(sentBytes, totalBytes)
                        }
                    } else {
                        onProgress(sentBytes, 0L)
                    }
                }
                if (fileSizeBytes > 0L && fileBytesSent != fileSizeBytes) {
                    // The stream disagreed with the declared size; the
                    // fixed-length request cannot be completed honestly.
                    throw LinnClipApiException(
                        "The file changed while uploading. " +
                            "Please choose it again and retry.",
                    )
                }
                extraFiles.forEachIndexed { index, part ->
                    val header = extraHeaders[index]
                    out.write(header)
                    sentBytes += header.size
                    var partBytesSent = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = part.input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        partBytesSent += read
                        sentBytes += read
                        if (totalBytes > 0L) {
                            val percent = (sentBytes * 100L / totalBytes).toInt()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(sentBytes, totalBytes)
                            }
                        } else {
                            onProgress(sentBytes, 0L)
                        }
                    }
                    if (part.fileSizeBytes > 0L && partBytesSent != part.fileSizeBytes) {
                        throw LinnClipApiException(
                            "The file changed while uploading. " +
                                "Please choose it again and retry.",
                        )
                    }
                }
                out.write(suffix)
                out.flush()
                if (totalBytes > 0L) onProgress(totalBytes, totalBytes)
            }
            readBody(connection)
        } catch (error: CancellationException) {
            throw error
        } catch (error: IOException) {
            // If the IOException came from the cancel-disconnect above,
            // this rethrows CancellationException instead of masking it.
            currentCoroutineContext().ensureActive()
            throw LinnClipApiException(NETWORK_MESSAGE)
        } finally {
            uploadDone.set(true)
            cancelWatcher.interrupt()
            connection.disconnect()
        }
    }

    /**
     * Starts a clip from a YouTube or TikTok [url]. The server validates
     * the link and downloads the video itself, so no upload is needed.
     */
    suspend fun submitYoutube(url: String, clip: LinnClipSettings): LinnClipJob =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("url", url.trim())
                .put("narration_language", clip.language.code)
                .put("recap_length", clip.length.code)
                .put("aspect_ratio", ASPECT_RATIO)
                .put("subtitles_enabled", clip.subtitles)
                .put("blur_original_subtitles", clip.blurOriginalSubtitles)
                .put("keep_original", clip.keepOriginal)
                .put("character_voices", clip.characterVoices)
                .put("voice", clip.voiceCode)
                .toString()
            parseJob(postJson("api/v1/recaps/youtube", body, auth = true))
        }

    suspend fun getJob(jobId: String): LinnClipJob = withContext(Dispatchers.IO) {
        parseJob(request("GET", "api/v1/recaps/${encode(jobId)}"))
    }

    suspend fun cancelJob(jobId: String): LinnClipJob = withContext(Dispatchers.IO) {
        parseJob(request("POST", "api/v1/recaps/${encode(jobId)}/cancel"))
    }

    suspend fun getTranscript(jobId: String): TranscriptResult = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", "api/v1/recaps/${encode(jobId)}/transcript"))
        val array = json.optJSONArray("segments")
        val segments = buildList {
            if (array != null) {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    add(
                        TranscriptSegment(
                            startSeconds = item.optDouble("start", 0.0),
                            endSeconds = item.optDouble("end", 0.0),
                            text = item.optString("text"),
                            speaker = item.stringOrNull("speaker"),
                        ),
                    )
                }
            }
        }
        TranscriptResult(
            segments = segments,
            isDemo = json.optBoolean("is_demo", false),
            blurOriginalSubtitles = json.booleanOrNull("blur_original_subtitles"),
            blurApplied = json.booleanOrNull("blur_applied"),
            blurNote = json.stringOrNull("blur_note")?.trim()?.ifBlank { null },
            originalAudioRequested = json.booleanOrNull("original_audio_requested"),
            originalAudioApplied = json.booleanOrNull("original_audio_applied"),
            originalAudioNote = json.stringOrNull("original_audio_note")?.trim()?.ifBlank { null },
            keyPoints = json.keyPointsOrEmpty(),
            keyPointsSource = json.stringOrNull("key_points_source")?.lowercase(),
        )
    }

    /** Editable script (summary/key points/segments) for re-render. */
    suspend fun getRecapScript(jobId: String): RecapScript =
        withContext(Dispatchers.IO) {
            val json = JSONObject(
                request("GET", "api/v1/recaps/${encode(jobId)}/script"))
            val array = json.optJSONArray("segments")
            val segments = buildList {
                if (array != null) {
                    for (index in 0 until array.length()) {
                        val item = array.getJSONObject(index)
                        add(
                            RecapScriptSegment(
                                narrationText = item.optString("narration_text"),
                                sourceStart = item.optDouble("source_start", 0.0),
                                sourceEnd = item.optDouble("source_end", 0.0),
                                language = item.stringOrNull("language"),
                            ),
                        )
                    }
                }
            }
            RecapScript(
                summary = json.optString("summary"),
                keyPoints = json.keyPointsOrEmpty(),
                segments = segments,
                freeRerenderAvailable =
                    json.optBoolean("free_rerender_available", false),
                rerenderCost = json.optInt("rerender_cost", 10),
            )
        }

    /** Submits edited text; server re-renders as a new job. */
    suspend fun rerenderRecap(jobId: String, script: RecapScript): LinnClipJob =
        withContext(Dispatchers.IO) {
            val segments = JSONArray()
            script.segments.forEach { segment ->
                segments.put(
                    JSONObject().put("narration_text", segment.narrationText))
            }
            val keyPoints = JSONArray()
            script.keyPoints.forEach { keyPoints.put(it) }
            val body = JSONObject()
                .put("summary", script.summary)
                .put("key_points", keyPoints)
                .put("segments", segments)
                .toString()
            parseJob(postJson(
                "api/v1/recaps/${encode(jobId)}/rerender", body, auth = true))
        }

    /** Downloads the finished clip mp4 into [target] and returns it. */
    suspend fun downloadVideo(jobId: String, target: File): File =
        downloadToFile("api/v1/recaps/${encode(jobId)}/video", target)

    /**
     * Fetches the edit plan JSON for a proxy_local job. [editPlanUrl]
     * may be relative to the API base or absolute; both are accepted.
     */
    suspend fun getEditPlan(editPlanUrl: String): EditPlan =
        withContext(Dispatchers.IO) {
            parseEditPlan(requestResolved(editPlanUrl))
        }

    /**
     * Downloads a server-given location (narration audio, fallback
     * video) that may be relative or absolute into [target]. The
     * session token is only sent when the resolved host is our own
     * server, never to a third-party/CDN host.
     */
    suspend fun downloadResolvedUrl(rawUrl: String, target: File): File =
        withContext(Dispatchers.IO) {
            val connection = openResolved(rawUrl)
            connection.requestMethod = "GET"
            connection.readTimeout = TRANSFER_TIMEOUT_MS
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw httpError(connection, code)
                target.parentFile?.mkdirs()
                connection.inputStream.use { input ->
                    target.outputStream().use { output ->
                        input.copyTo(output, BUFFER_SIZE)
                    }
                }
                target
            } catch (error: IOException) {
                target.delete()
                throw LinnClipApiException(NETWORK_MESSAGE)
            } finally {
                connection.disconnect()
            }
        }

    /**
     * Starts a subtitles job from a YouTube or TikTok [url]. The server
     * validates the link and downloads the video itself.
     */
    suspend fun submitSubtitleUrl(url: String, settings: SubtitleSettings): SubtitleJob =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("url", url.trim())
                .put("language", settings.language.code)
                .put("burn", settings.burn)
                .toString()
            parseSubtitleJob(postJson("api/v1/subtitles/url", body, auth = true))
        }

    suspend fun getSubtitleJob(jobId: String): SubtitleJob = withContext(Dispatchers.IO) {
        parseSubtitleJob(request("GET", "api/v1/subtitles/${encode(jobId)}"))
    }

    suspend fun cancelSubtitleJob(jobId: String): SubtitleJob = withContext(Dispatchers.IO) {
        parseSubtitleJob(request("POST", "api/v1/subtitles/${encode(jobId)}/cancel"))
    }

    /** Downloads the finished .srt subtitle file into [target] and returns it. */
    suspend fun downloadSrt(jobId: String, target: File): File =
        downloadToFile("api/v1/subtitles/${encode(jobId)}/subtitles.srt", target)

    /** Downloads the video with subtitles burned in into [target] and returns it. */
    suspend fun downloadSubtitleVideo(jobId: String, target: File): File =
        downloadToFile("api/v1/subtitles/${encode(jobId)}/video", target)

    /**
     * Uploads [input] as a new translate job (translated subtitles only,
     * original audio kept). Same upload mechanics and progress reporting
     * as [uploadClip]; only the form fields differ.
     */
    suspend fun uploadTranslate(
        input: InputStream,
        fileName: String,
        mimeType: String,
        settings: TranslateSettings,
        fileSizeBytes: Long = 0L,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): TranslateJob = parseTranslateJob(
        uploadMultipart(
            path = "api/v1/translate/upload",
            fields = listOf(
                "target_language" to settings.targetLanguage.code,
                "mode" to settings.mode.code,
                "burn_in" to settings.burnIn.toString(),
                "blur_original_subtitles" to settings.blurOriginalSubtitles.toString(),
                "subtitle_size" to settings.subtitleSize.code,
                "subtitle_color" to settings.subtitleColor.code,
            ),
            input = input,
            fileName = fileName,
            mimeType = mimeType,
            fileSizeBytes = fileSizeBytes,
            onProgress = onProgress,
        ),
    )

    /**
     * Starts a translate job from a YouTube or TikTok [url]. The server
     * validates the link and downloads the video itself.
     */
    suspend fun submitTranslateUrl(url: String, settings: TranslateSettings): TranslateJob =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("url", url.trim())
                .put("target_language", settings.targetLanguage.code)
                .put("mode", settings.mode.code)
                .put("burn_in", settings.burnIn)
                .put("blur_original_subtitles", settings.blurOriginalSubtitles)
                .put("subtitle_size", settings.subtitleSize.code)
                .put("subtitle_color", settings.subtitleColor.code)
                .toString()
            parseTranslateJob(postJson("api/v1/translate/url", body, auth = true))
        }

    suspend fun getTranslateJob(jobId: String): TranslateJob = withContext(Dispatchers.IO) {
        parseTranslateJob(request("GET", "api/v1/translate/${encode(jobId)}"))
    }

    suspend fun cancelTranslateJob(jobId: String): TranslateJob = withContext(Dispatchers.IO) {
        parseTranslateJob(request("POST", "api/v1/translate/${encode(jobId)}/cancel"))
    }

    /** Downloads the translated .srt subtitle file into [target] and returns it. */
    suspend fun downloadTranslateSrt(jobId: String, target: File): File =
        downloadToFile("api/v1/translate/${encode(jobId)}/subtitles.srt", target)

    /** Downloads the video with translated subtitles burned in into [target]. */
    suspend fun downloadTranslateVideo(jobId: String, target: File): File =
        downloadToFile("api/v1/translate/${encode(jobId)}/video", target)

    /**
     * Fetches the translated subtitle text, when the job did not carry
     * it. The endpoint may answer with JSON ({"transcript": ...}) or the
     * plain text; both are accepted and returned as plain text.
     */
    suspend fun getTranslateTranscript(jobId: String): String = withContext(Dispatchers.IO) {
        val body = request("GET", "api/v1/translate/${encode(jobId)}/transcript")
        val json = runCatching { JSONObject(body) }.getOrNull()
        if (json == null) {
            body.trim()
        } else {
            json.transcriptOrNull()
                ?: json.stringOrNull("text")
                ?: ""
        }
    }

    /**
     * Uploads [input] as a new splitter job (cut into parts of
     * settings.partMinutes). Same upload mechanics as [uploadClip].
     */
    suspend fun uploadSplitter(
        input: InputStream,
        fileName: String,
        mimeType: String,
        settings: SplitterSettings,
        fileSizeBytes: Long = 0L,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): SplitterJob = parseMultiVideoJob(
        uploadMultipart(
            path = "api/v1/splitter/upload",
            fields = listOf("part_minutes" to settings.partMinutes.toString()),
            input = input,
            fileName = fileName,
            mimeType = mimeType,
            fileSizeBytes = fileSizeBytes,
            onProgress = onProgress,
        ),
        itemsKey = "parts",
    )

    /** Starts a splitter job from a YouTube or TikTok [url]. */
    suspend fun submitSplitterUrl(url: String, settings: SplitterSettings): SplitterJob =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("url", url.trim())
                .put("part_minutes", settings.partMinutes)
                .toString()
            parseMultiVideoJob(postJson("api/v1/splitter/url", body, auth = true), "parts")
        }

    suspend fun getSplitterJob(jobId: String): SplitterJob = withContext(Dispatchers.IO) {
        parseMultiVideoJob(request("GET", "api/v1/splitter/${encode(jobId)}"), "parts")
    }

    suspend fun cancelSplitterJob(jobId: String): SplitterJob = withContext(Dispatchers.IO) {
        parseMultiVideoJob(request("POST", "api/v1/splitter/${encode(jobId)}/cancel"), "parts")
    }

    /** Downloads finished part [index] into [target] and returns it. */
    suspend fun downloadSplitterPart(jobId: String, index: Int, target: File): File =
        downloadToFile("api/v1/splitter/${encode(jobId)}/parts/$index/video", target)

    /**
     * Uploads [input] as a new long-to-short job (settings.clipCount
     * short clips, original audio + Myanmar subtitles).
     */
    suspend fun uploadLongToShort(
        input: InputStream,
        fileName: String,
        mimeType: String,
        settings: LongToShortSettings,
        fileSizeBytes: Long = 0L,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): LongToShortJob = parseMultiVideoJob(
        uploadMultipart(
            path = "api/v1/longtoshort/upload",
            fields = listOf(
                "clip_count" to settings.clipCount.toString(),
                "mode" to settings.mode,
            ),
            input = input,
            fileName = fileName,
            mimeType = mimeType,
            fileSizeBytes = fileSizeBytes,
            onProgress = onProgress,
        ),
        itemsKey = "clips",
    )

    /** Starts a long-to-short job from a YouTube or TikTok [url]. */
    suspend fun submitLongToShortUrl(
        url: String,
        settings: LongToShortSettings,
    ): LongToShortJob = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("url", url.trim())
            .put("clip_count", settings.clipCount)
            .put("mode", settings.mode)
            .toString()
        parseMultiVideoJob(postJson("api/v1/longtoshort/url", body, auth = true), "clips")
    }

    suspend fun getLongToShortJob(jobId: String): LongToShortJob =
        withContext(Dispatchers.IO) {
            parseMultiVideoJob(
                request("GET", "api/v1/longtoshort/${encode(jobId)}"),
                "clips",
            )
        }

    suspend fun cancelLongToShortJob(jobId: String): LongToShortJob =
        withContext(Dispatchers.IO) {
            parseMultiVideoJob(
                request("POST", "api/v1/longtoshort/${encode(jobId)}/cancel"),
                "clips",
            )
        }

    /** Downloads finished clip [index] into [target] and returns it. */
    suspend fun downloadLongToShortClip(jobId: String, index: Int, target: File): File =
        downloadToFile("api/v1/longtoshort/${encode(jobId)}/clips/$index/video", target)

    /**
     * Uploads [input] (audio or video) as a new Dhamma Studio job, with
     * the optional [backgroundImage] / [monkImage] file parts when the
     * user picked them. Same upload mechanics as [uploadClip].
     */
    suspend fun uploadDhamma(
        input: InputStream,
        fileName: String,
        mimeType: String,
        settings: DhammaSettings,
        backgroundImage: MultipartFilePart? = null,
        monkImage: MultipartFilePart? = null,
        fileSizeBytes: Long = 0L,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): DhammaJob = parseDhammaJob(
        uploadMultipart(
            path = "api/v1/dhamma/upload",
            fields = listOf(
                "title" to settings.title.trim(),
                "pitch_semitones" to settings.pitchSemitones.coerceIn(-6, 6).toString(),
                "background" to settings.background.code,
                "aspect" to settings.aspect.code,
                "subtitles" to settings.subtitles.toString(),
            ),
            input = input,
            fileName = fileName,
            mimeType = mimeType,
            fileSizeBytes = fileSizeBytes,
            onProgress = onProgress,
            defaultFileName = "dhamma.mp3",
            defaultMimeType = "audio/mpeg",
            extraFiles = listOfNotNull(backgroundImage, monkImage),
        ),
    )

    /**
     * Starts a Dhamma Studio job from a YouTube or TikTok [url]. The
     * server downloads it; custom images are upload-only, so a link job
     * uses the chosen background scene.
     */
    suspend fun submitDhammaUrl(url: String, settings: DhammaSettings): DhammaJob =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("url", url.trim())
                .put("title", settings.title.trim())
                .put("pitch_semitones", settings.pitchSemitones.coerceIn(-6, 6))
                .put("background", settings.background.code)
                .put("aspect", settings.aspect.code)
                .put("subtitles", settings.subtitles)
                .toString()
            parseDhammaJob(postJson("api/v1/dhamma/url", body, auth = true))
        }

    suspend fun getDhammaJob(jobId: String): DhammaJob = withContext(Dispatchers.IO) {
        parseDhammaJob(request("GET", "api/v1/dhamma/${encode(jobId)}"))
    }

    suspend fun cancelDhammaJob(jobId: String): DhammaJob = withContext(Dispatchers.IO) {
        parseDhammaJob(request("POST", "api/v1/dhamma/${encode(jobId)}/cancel"))
    }

    /** Downloads the finished Dhamma video into [target] and returns it. */
    suspend fun downloadDhammaVideo(jobId: String, target: File): File =
        downloadToFile("api/v1/dhamma/${encode(jobId)}/video", target)

    /**
     * Voices the server offers. The response shape is read tolerantly
     * (a bare list, or an object holding one) and an empty list is
     * returned when nothing usable arrives, so the caller can fall back
     * to [VoiceOption.defaults] instead of blocking the tool.
     */
    suspend fun getVoices(): List<VoiceOption> = withContext(Dispatchers.IO) {
        parseVoices(request("GET", "api/v1/voices"))
    }

    /** Downloads the short sample mp3 for [voiceId] into [target]. */
    suspend fun downloadVoicePreview(voiceId: String, target: File): File =
        downloadToFile("api/v1/voices/preview?voice=${encode(voiceId)}", target)

    /** Own-voice state: {has_sample, clone_configured, ready}. */
    suspend fun getVoiceCloneStatus(): VoiceCloneStatus = withContext(Dispatchers.IO) {
        parseVoiceCloneStatus(request("GET", "api/v1/voice-clone/status"))
    }

    /**
     * Uploads the user's own-voice sample (multipart "file" part, with
     * the consent flag the Settings checkbox collected). The caller
     * keeps ownership of [input]. Returns the status the server sent
     * back, or null when it sent none — callers re-read the status.
     */
    suspend fun uploadVoiceClone(
        input: InputStream,
        fileName: String,
        mimeType: String,
        fileSizeBytes: Long = 0L,
    ): VoiceCloneStatus? = parseVoiceCloneStatusOrNull(
        uploadMultipart(
            path = "api/v1/voice-clone",
            fields = listOf("consent" to "true"),
            input = input,
            fileName = fileName,
            mimeType = mimeType,
            fileSizeBytes = fileSizeBytes,
            onProgress = { _, _ -> },
            defaultFileName = "voice-sample.mp3",
            defaultMimeType = "audio/mpeg",
        ),
    )

    /** Deletes the user's uploaded voice sample from the server. */
    suspend fun deleteVoiceClone(): VoiceCloneStatus? = withContext(Dispatchers.IO) {
        parseVoiceCloneStatusOrNull(request("DELETE", "api/v1/voice-clone"))
    }

    private fun parseVoiceCloneStatus(body: String): VoiceCloneStatus =
        parseVoiceCloneStatusOrNull(body) ?: VoiceCloneStatus()

    private fun parseVoiceCloneStatusOrNull(body: String): VoiceCloneStatus? {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (!json.has("has_sample") && !json.has("clone_configured") &&
            !json.has("ready")
        ) {
            return null
        }
        return VoiceCloneStatus(
            hasSample = json.optBoolean("has_sample", false),
            cloneConfigured = json.optBoolean("clone_configured", false),
            ready = json.optBoolean("ready", false),
        )
    }

    /**
     * Uploads [input] as a new voiceover job. Same upload mechanics and
     * progress reporting as [uploadClip]; only the form fields differ.
     */
    suspend fun uploadVoiceover(
        input: InputStream,
        fileName: String,
        mimeType: String,
        settings: VoiceoverSettings,
        fileSizeBytes: Long = 0L,
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
        proxy: ProxyUploadMeta? = null,
    ): VoiceoverJob = parseVoiceoverJob(
        uploadMultipart(
            path = "api/v1/voiceover/upload",
            fields = listOf(
                "script_text" to settings.scriptText.trim(),
                "auto_script" to settings.autoScript.toString(),
                "language" to settings.language.code,
                "voice" to settings.voice,
                "keep_original" to settings.keepOriginal.toString(),
                "character_voices" to settings.characterVoices.toString(),
                "blur_original_subtitles" to
                    settings.blurOriginalSubtitles.toString(),
            ) + proxyFields(proxy),
            input = input,
            fileName = fileName,
            mimeType = mimeType,
            fileSizeBytes = fileSizeBytes,
            onProgress = onProgress,
        ),
    )

    /**
     * Starts a voiceover job from a YouTube or TikTok [url]. The server
     * validates the link and downloads the video itself.
     */
    suspend fun submitVoiceoverUrl(url: String, settings: VoiceoverSettings): VoiceoverJob =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("url", url.trim())
                .put("script_text", settings.scriptText.trim())
                .put("auto_script", settings.autoScript)
                .put("language", settings.language.code)
                .put("voice", settings.voice)
                .put("keep_original", settings.keepOriginal)
                .put("character_voices", settings.characterVoices)
                .put("blur_original_subtitles", settings.blurOriginalSubtitles)
                .toString()
            parseVoiceoverJob(postJson("api/v1/voiceover/url", body, auth = true))
        }

    suspend fun getVoiceoverJob(jobId: String): VoiceoverJob = withContext(Dispatchers.IO) {
        parseVoiceoverJob(request("GET", "api/v1/voiceover/${encode(jobId)}"))
    }

    suspend fun cancelVoiceoverJob(jobId: String): VoiceoverJob = withContext(Dispatchers.IO) {
        parseVoiceoverJob(request("POST", "api/v1/voiceover/${encode(jobId)}/cancel"))
    }

    /** Downloads the finished voiceover mp4 into [target] and returns it. */
    suspend fun downloadVoiceoverVideo(jobId: String, target: File): File =
        downloadToFile("api/v1/voiceover/${encode(jobId)}/video", target)

    /**
     * Fetches the script that was spoken. The endpoint may answer with
     * JSON ({"script_text": ...}) or the plain script text; both are
     * accepted and returned as plain text.
     */
    suspend fun getVoiceoverScript(jobId: String): String = withContext(Dispatchers.IO) {
        val body = request("GET", "api/v1/voiceover/${encode(jobId)}/script")
        val json = runCatching { JSONObject(body) }.getOrNull()
        if (json == null) {
            body.trim()
        } else {
            json.stringOrNull("script_text")
                ?: json.stringOrNull("script")
                ?: json.stringOrNull("text")
                ?: ""
        }
    }

    /**
     * Editable voiceover script for re-render, in the same
     * [RecapScript] shape the shared edit dialog uses: one segment
     * holding the whole script (speaker labels included, exactly as
     * spoken), no summary/key points. Free/cost come from the server
     * (first re-render free, then the Recap price).
     */
    suspend fun getVoiceoverEditScript(jobId: String): RecapScript =
        withContext(Dispatchers.IO) {
            val json = JSONObject(
                request("GET", "api/v1/voiceover/${encode(jobId)}/script"))
            RecapScript(
                summary = "",
                keyPoints = emptyList(),
                segments = listOf(
                    RecapScriptSegment(
                        narrationText = json.stringOrNull("script_text")
                            ?: json.stringOrNull("script") ?: "",
                        sourceStart = 0.0,
                        sourceEnd = json.optDouble("duration_seconds", 0.0)
                            .takeIf { it > 0.0 } ?: 0.0,
                        language = json.stringOrNull("language"),
                    ),
                ),
                freeRerenderAvailable =
                    json.optBoolean("free_rerender_available", false),
                rerenderCost = json.optInt("rerender_cost", 10),
            )
        }

    /** Submits the edited script; server re-renders as a new job. */
    suspend fun rerenderVoiceover(
        jobId: String,
        script: RecapScript,
    ): VoiceoverJob = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put(
                "script_text",
                script.segments.joinToString("\n") { it.narrationText },
            )
            .toString()
        parseVoiceoverJob(postJson(
            "api/v1/voiceover/${encode(jobId)}/rerender", body, auth = true))
    }

    /** The signed-in account: plan, expiry and credit balance. */
    suspend fun getMe(): UserAccount = withContext(Dispatchers.IO) {
        val json = JSONObject(getBilling("me"))
        UserAccount(
            telegramId = json.optLong("telegram_id", 0L),
            linnclipId = json.stringOrNull("linnclip_id"),
            name = json.stringOrNull("name"),
            username = json.stringOrNull("username")?.removePrefix("@"),
            plan = json.stringOrNull("plan") ?: "free",
            planExpiry = json.stringOrNull("plan_expiry"),
            credits = json.optInt("credits", 0),
        )
    }

    /** Plans, credit pack, tool costs and payment numbers. */
    suspend fun getPlans(): PlansCatalog = withContext(Dispatchers.IO) {
        val json = JSONObject(getBilling("plans"))
        val plans = mutableListOf<PlanOption>()
        val planArray = json.optJSONArray("plans")
        if (planArray != null) {
            for (index in 0 until planArray.length()) {
                val item = planArray.optJSONObject(index) ?: continue
                val id = item.stringOrNull("id") ?: continue
                plans.add(
                    PlanOption(
                        id = id,
                        name = item.stringOrNull("name") ?: id,
                        priceMmk = item.optInt("price_mmk", 0),
                        credits = item.optInt("credits", 0),
                        popular = item.optBoolean("popular", false),
                    ),
                )
            }
        }
        val packJson = json.optJSONObject("pack")
        val pack = packJson?.let { packItem ->
            val packId = packItem.stringOrNull("id")
            if (packId == null) {
                null
            } else {
                CreditPack(
                    id = packId,
                    credits = packItem.optInt("credits", 0),
                    priceMmk = packItem.optInt("price_mmk", 0),
                )
            }
        }
        val costsJson = json.optJSONObject("tool_costs")
        val toolCosts = costsJson?.let { costs ->
            ToolCosts(
                recap = costs.optInt("recap", 0),
                subtitles = costs.optInt("subtitles", 0),
                voiceover = costs.optInt("voiceover", 0),
                // Older servers do not send the translate cost yet; the
                // tool costs 5 credits, so that is the honest fallback.
                translate = costs.optInt("translate", 5).takeIf { it > 0 } ?: 5,
                splitter = costs.optInt("splitter", 5).takeIf { it > 0 } ?: 5,
                longToShort = costs.optInt(
                    "longtoshort",
                    costs.optInt("long_to_short", 10),
                ).takeIf { it > 0 } ?: 10,
                dhamma = costs.optInt("dhamma", 5).takeIf { it > 0 } ?: 5,
                longVideoSeconds = costs.optInt("long_video_seconds", 0),
                longVideoMultiplier = costs.optInt("long_video_multiplier", 1),
            )
        }
        val paymentJson = json.optJSONObject("payment")
        PlansCatalog(
            plans = plans,
            pack = pack,
            toolCosts = toolCosts,
            payment = PaymentNumbers(
                kpayNumber = paymentJson?.stringOrNull("kpay_number"),
                wavepayNumber = paymentJson?.stringOrNull("wavepay_number"),
            ),
        )
    }

    /** Active Home banners; empty list hides the Home slider. */
    suspend fun getBanners(): List<HomeBanner> = withContext(Dispatchers.IO) {
        val json = JSONObject(getBilling("banners"))
        val banners = mutableListOf<HomeBanner>()
        val array = json.optJSONArray("banners")
        if (array != null) {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.stringOrNull("id") ?: continue
                val imageUrl = item.stringOrNull("image_url") ?: continue
                banners.add(
                    HomeBanner(
                        id = id,
                        title = item.stringOrNull("title") ?: "",
                        subtitle = item.stringOrNull("subtitle") ?: "",
                        linkUrl = item.stringOrNull("link_url"),
                        imageUrl = imageUrl,
                    ),
                )
            }
        }
        banners
    }

    /** Admin-set latest version + APK link; nulls mean no update prompt. */
    suspend fun getAppUpdate(): AppUpdate = withContext(Dispatchers.IO) {
        val json = JSONObject(getBilling("app-update"))
        AppUpdate(
            latestVersionName = json.stringOrNull("latest_version_name"),
            apkUrl = json.stringOrNull("apk_url"),
            note = json.stringOrNull("note"),
        )
    }

    /**
     * Maintenance on/off + admin message + update info. An old server
     * without app-status throws — callers treat that as "no maintenance".
     */
    suspend fun getAppStatus(): AppStatus = withContext(Dispatchers.IO) {
        val json = JSONObject(getBilling("app-status"))
        AppStatus(
            maintenance = json.booleanOrNull("maintenance") ?: false,
            maintenanceMessage = json.stringOrNull("maintenance_message")
                ?.trim()?.ifBlank { null },
            update = AppUpdate(
                latestVersionName = json.stringOrNull("latest_version_name"),
                apkUrl = json.stringOrNull("apk_url"),
                note = json.stringOrNull("note"),
            ),
        )
    }

    /** The user's submitted payments, newest first as the server sends them. */
    suspend fun getPayments(): List<PaymentRecord> = withContext(Dispatchers.IO) {
        val json = JSONObject(getBilling("payments"))
        val records = mutableListOf<PaymentRecord>()
        val array = json.optJSONArray("payments")
        if (array != null) {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                records.add(
                    PaymentRecord(
                        id = item.stringOrNull("id")
                            ?: item.stringOrNull("payment_id")
                            ?: "",
                        itemId = item.stringOrNull("item_id") ?: "",
                        amountMmk = item.optInt("amount_mmk", 0),
                        credits = item.optInt("credits", 0),
                        status = item.stringOrNull("status") ?: "pending",
                        createdAt = item.stringOrNull("created_at"),
                    ),
                )
            }
        }
        records
    }

    /**
     * Submits a payment screenshot for [itemId] (a plan id or the pack id).
     * [openInput] is called once per attempt so the stream can be reopened
     * if the first path answers 404 (see [getBilling]); the caller keeps
     * ownership of each opened stream, which is closed here after use.
     */
    suspend fun submitPayment(
        itemId: String,
        openInput: () -> InputStream?,
        fileName: String,
        mimeType: String,
        fileSizeBytes: Long = 0L,
    ): PaymentReceipt {
        suspend fun attempt(path: String): String {
            val input = openInput()
                ?: throw LinnClipApiException(
                    AppStrings.t(
                        "Screenshot ကို ဖွင့်မရပါ။ နောက်တစ်ပုံ ရွေးပြီး ပြန်စမ်းပါ။",
                        "Could not open that screenshot. Choose it again and retry.",
                    ),
                )
            return input.use { stream ->
                uploadMultipart(
                    path = path,
                    fields = listOf("item_id" to itemId),
                    input = stream,
                    fileName = fileName,
                    mimeType = mimeType,
                    fileSizeBytes = fileSizeBytes,
                    onProgress = { _, _ -> },
                    fileFieldName = "screenshot",
                    defaultFileName = "screenshot.jpg",
                    defaultMimeType = "image/jpeg",
                )
            }
        }
        val body = try {
            attempt("api/v1/payments")
        } catch (error: LinnClipApiException) {
            if (error.httpCode != 404) throw error
            attempt("payments")
        }
        val json = JSONObject(body)
        return PaymentReceipt(
            paymentId = json.stringOrNull("payment_id")
                ?: json.stringOrNull("id")
                ?: "",
            status = json.stringOrNull("status") ?: "pending",
            itemId = json.stringOrNull("item_id") ?: itemId,
            amountMmk = json.optInt("amount_mmk", 0),
            credits = json.optInt("credits", 0),
        )
    }

    /**
     * GETs a billing endpoint. The contract names them /me, /plans and
     * /payments while every older endpoint lives under api/v1/, so the
     * api/v1/ path is tried first and the bare path only on a 404 —
     * either server layout answers, and no other error is retried.
     */
    private fun getBilling(name: String): String = try {
        request("GET", "api/v1/$name")
    } catch (error: LinnClipApiException) {
        if (error.httpCode != 404) throw error
        request("GET", name)
    }

    /** GETs [path] into [target] (auth attached) and returns it. */
    private suspend fun downloadToFile(path: String, target: File): File =
        withContext(Dispatchers.IO) {
            val connection = open(path, auth = true)
            connection.requestMethod = "GET"
            connection.readTimeout = TRANSFER_TIMEOUT_MS
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw httpError(connection, code)
                target.parentFile?.mkdirs()
                connection.inputStream.use { input ->
                    target.outputStream().use { output -> input.copyTo(output, BUFFER_SIZE) }
                }
                target
            } catch (error: IOException) {
                target.delete()
                throw LinnClipApiException(NETWORK_MESSAGE)
            } finally {
                connection.disconnect()
            }
        }

    private fun request(method: String, path: String, auth: Boolean = true): String {
        val connection = open(path, auth)
        connection.requestMethod = method
        if (method == "POST") connection.setRequestProperty("Content-Length", "0")
        try {
            return readBody(connection)
        } catch (error: IOException) {
            throw LinnClipApiException(NETWORK_MESSAGE)
        } finally {
            connection.disconnect()
        }
    }

    /** POSTs a JSON body; [auth] is false only for the login code exchange. */
    private fun postJson(path: String, jsonBody: String, auth: Boolean = false): String {
        val connection = open(path, auth)
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        try {
            connection.outputStream.use { out ->
                out.write(jsonBody.toByteArray(Charsets.UTF_8))
            }
            return readBody(connection)
        } catch (error: IOException) {
            throw LinnClipApiException(NETWORK_MESSAGE)
        } finally {
            connection.disconnect()
        }
    }

    private fun open(path: String, auth: Boolean): HttpURLConnection {
        val connection = try {
            URL(baseUrl + path).openConnection() as HttpURLConnection
        } catch (error: IOException) {
            throw LinnClipApiException(NETWORK_MESSAGE)
        }
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        if (auth && !token.isNullOrBlank()) {
            connection.setRequestProperty("Authorization", "Bearer $token")
        }
        return connection
    }

    private fun readBody(connection: HttpURLConnection): String {
        val code = connection.responseCode
        if (code !in 200..299) throw httpError(connection, code)
        return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun httpError(connection: HttpURLConnection, code: Int): LinnClipApiException {
        val body = runCatching {
            connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull().orEmpty()
        // The server sends {"detail": "..."}, or for 409 already_running
        // {"detail": {"code": "already_running", "job_id": "..."}} so the
        // app can offer "Cancel previous & retry". Known machine codes
        // become a clear sentence; anything else (e.g. a Burmese pipeline
        // message) is shown exactly as sent.
        val root = runCatching { JSONObject(body) }.getOrNull()
        val detailObject = root?.optJSONObject("detail")
        // Some endpoints send the machine code at the top level instead:
        // {"code": "already_running", "job_id": "..."}.
        val detail = detailObject?.stringOrNull("code")
            ?: root?.stringOrNull("code")
            ?: root?.stringOrNull("detail")
                ?.takeIf { !it.startsWith("[") && !it.startsWith("{") }
            // Some endpoints report the reason as {"message": "..."}.
            ?: root?.stringOrNull("message")
                ?.takeIf { !it.startsWith("[") && !it.startsWith("{") }
        val runningJobId = detailObject?.stringOrNull("job_id")
            ?: root?.stringOrNull("job_id")
        // HTTP 402: {"error":"insufficient_credits","needed":n,"balance":n,
        // "message_my":...,"message_en":...}, possibly nested under
        // "detail" — both shapes are read.
        val creditObject = when {
            detailObject?.stringOrNull("error") == "insufficient_credits" ||
                detailObject?.stringOrNull("code") == "insufficient_credits" ->
                detailObject
            root?.stringOrNull("error") == "insufficient_credits" ||
                root?.stringOrNull("code") == "insufficient_credits" -> root
            code == 402 -> detailObject ?: root
            else -> null
        }
        val insufficient = creditObject?.let { credits ->
            InsufficientCredits(
                needed = credits.optInt("needed", 0),
                balance = credits.optInt("balance", 0),
                messageMy = credits.stringOrNull("message_my"),
                messageEn = credits.stringOrNull("message_en"),
            )
        }
        return LinnClipApiException(
            message = when {
                insufficient != null ->
                    AppStrings.t(
                        "Credits မလုံလောက်ပါ။ ${insufficient.needed} credits လိုပါတယ်၊ လက်ကျန် ${insufficient.balance} credits ပါ။",
                        "Not enough credits. This needs ${insufficient.needed} credits; your balance is ${insufficient.balance}.",
                    )
                detail == "invalid_or_expired_code" ->
                    AppStrings.t(
                        "Code မှားနေတယ် ဒါမှမဟုတ် သက်တမ်းကုန်သွားပြီ။ @Linncliploginbot ကနေ code အသစ် ယူပြီး ပြန်စမ်းပါ။",
                        "That code is wrong or expired. Get a new code from @Linncliploginbot and try again.",
                    )
                detail == "too_many_attempts" ->
                    AppStrings.t(
                        "အကြိမ်များများ မှားထည့်မိတယ်။ တစ်မိနစ် စောင့်ပြီး ပြန်စမ်းပါ။",
                        "Too many attempts. Wait a minute, then try again.",
                    )
                code == 401 ->
                    AppStrings.t(
                        "Session သက်တမ်းကုန်သွားပြီ။ ပြန်ဝင်ပါ။",
                        "Session expired. Please log in again.",
                    )
                detail == "maintenance" ->
                    detailObject?.stringOrNull("message")
                        ?.takeIf { it.isNotBlank() }
                        ?: AppStrings.t(
                            "LinnClip ကို ခဏတာ ပြင်ဆင်နေပါတယ်။ ခဏနေ ပြန်စမ်းပါ။",
                            "LinnClip is under maintenance. Please try again soon.",
                        )
                detail == "feedback_rate_limited" ->
                    AppStrings.t(
                        "Feedback အများကြီး ပို့ပြီးပါပြီ။ တစ်နာရီကြာမှ ပြန်ပို့ပါ။",
                        "Too much feedback sent. Please try again in an hour.",
                    )
                detail == "already_running" ->
                    AppStrings.t(
                        "ယခင် အလုပ်တစ်ခု run နေတုန်းပါ။ အဲဒါကို ရပ်ပြီး အသစ် စလို့ရပါတယ်။",
                        "A previous job is still running. Cancel it to start this one.",
                    )
                detail == "file_too_large" -> AppStrings.t("Video က 20 MB ထက် မကြီးရပါ။", "Videos must be 20 MB or smaller.")
                detail == "file_empty" -> AppStrings.t("Video ဖိုင် အလွတ်ဖြစ်နေပါတယ်။ နောက်တစ်ခု ရွေးပါ။", "That video file is empty. Choose another video.")
                detail == "invalid_video_type" ->
                    AppStrings.t("Video အမျိုးအစား မထောက်ပံ့ပါ။ MP4, MOV, MKV, WebM သုံးပါ။", "Unsupported video type. Use MP4, MOV, MKV, or WebM.")
                detail == "script_required" || detail == "invalid_script" ->
                    AppStrings.t("Script ရေးပေးပါ၊ ဒါမှမဟုတ် Auto script ကို ရွေးပါ။", "Write a script, or choose Auto script.")
                detail == "transcript_not_ready" || detail == "subtitles_not_ready" ||
                    detail == "srt_not_ready" || detail == "translate_not_ready" ||
                    detail == "translation_not_ready" ->
                    AppStrings.t("Subtitles အဆင်မသင့်သေးပါ။ ခဏနေ ပြန်စမ်းပါ။", "The subtitles are not ready yet. Please try again in a moment.")
                detail == "script_not_ready" || detail == "voiceover_not_ready" ->
                    AppStrings.t("Voiceover အဆင်မသင့်သေးပါ။ ခဏနေ ပြန်စမ်းပါ။", "The voiceover is not ready yet. Please try again in a moment.")
                detail == "video_not_ready" ->
                    AppStrings.t("Video အဆင်မသင့်သေးပါ။ ခဏနေ ပြန်စမ်းပါ။", "The video is not ready yet. Please try again in a moment.")
                detail == "source_unavailable" ->
                    AppStrings.t(
                        "မူရင်း video က server မှာ မရှိတော့လို့ ပြန် render လုပ်လို့ မရပါ — video ကို အသစ် ပြန်တင်ပါ။",
                        "The original video is no longer on the server, so it cannot be re-rendered. Please upload it again.",
                    )
                detail == "job_not_completed" ->
                    AppStrings.t(
                        "ဒီအလုပ် မပြီးသေးလို့ စာသား ပြင်လို့ မရသေးပါ။",
                        "This job has not finished yet, so its text cannot be edited yet.",
                    )
                detail == "script_too_long" ->
                    AppStrings.t(
                        "စာသား ရှည်လွန်းပါတယ်။ တိုအောင် ပြင်ပြီး ပြန်စမ်းပါ။",
                        "The script is too long. Please shorten it and try again.",
                    )
                detail == "already_finished" -> AppStrings.t("ဒီအလုပ် ပြီးသွားပါပြီ။", "This job has already finished.")
                detail == "job_running" -> AppStrings.t("ဒီအလုပ် လုပ်ဆောင်နေဆဲပါ။", "This job is still running.")
                detail == "not_found" -> AppStrings.t("Server မှာ ဒီအလုပ် မတွေ့ပါ။", "This job was not found on the server.")
                detail != null && detail.startsWith("invalid_") ->
                    AppStrings.t("Setting တစ်ခုကို server က လက်မခံပါ။ စစ်ပြီး ပြန်စမ်းပါ။", "The server rejected one of the settings. Please check them and try again.")
                !detail.isNullOrBlank() -> detail
                else -> AppStrings.t("Server error (HTTP $code) ဖြစ်သွားပါတယ်။ ပြန်စမ်းပါ။", "Server error (HTTP $code). Please try again.")
            },
            // A rejected session token (not a wrong login code) means the
            // stored session must be cleared and the user sent to Login.
            unauthorized = code == 401 && detail != "invalid_or_expired_code",
            runningJobId = runningJobId,
            httpCode = code,
            insufficientCredits = insufficient,
        )
    }

    private fun parseJob(body: String): LinnClipJob {
        val json = JSONObject(body)
        return LinnClipJob(
            jobId = json.optString("job_id"),
            status = JobStatus.fromApi(json.stringOrNull("status")),
            stage = json.stringOrNull("stage"),
            isDemo = json.optBoolean("is_demo", false),
            error = json.stringOrNull("error"),
            title = json.stringOrNull("title"),
            blurOriginalSubtitles = json.booleanOrNull("blur_original_subtitles"),
            blurApplied = json.booleanOrNull("blur_applied"),
            blurNote = json.stringOrNull("blur_note")?.trim()?.ifBlank { null },
            originalAudioRequested = json.booleanOrNull("original_audio_requested"),
            originalAudioApplied = json.booleanOrNull("original_audio_applied"),
            originalAudioNote = json.stringOrNull("original_audio_note")?.trim()?.ifBlank { null },
            keyPoints = json.keyPointsOrEmpty(),
            keyPointsSource = json.stringOrNull("key_points_source")?.lowercase(),
            renderMode = json.stringOrNull("render_mode")?.lowercase(),
            editPlanUrl = json.stringOrNull("edit_plan_url"),
            narrationAudioUrl = json.stringOrNull("narration_audio_url"),
        )
    }

    private fun parseSubtitleJob(body: String): SubtitleJob {
        val json = JSONObject(body)
        return SubtitleJob(
            jobId = json.optString("job_id"),
            status = JobStatus.fromApi(json.stringOrNull("status")),
            stage = json.stringOrNull("stage"),
            isDemo = json.optBoolean("is_demo", false),
            error = json.stringOrNull("error"),
            title = json.stringOrNull("title"),
            transcript = json.transcriptOrNull(),
            language = json.stringOrNull("language"),
            translated = json.optBoolean("translated", false),
            srtAvailable = json.optBoolean("srt_available", false),
            videoAvailable = json.optBoolean("video_available", false),
            renderMode = json.stringOrNull("render_mode")?.lowercase(),
            editPlanUrl = json.stringOrNull("edit_plan_url"),
            narrationAudioUrl = json.stringOrNull("narration_audio_url"),
        )
    }

    private fun parseTranslateJob(body: String): TranslateJob {
        val json = JSONObject(body)
        val status = JobStatus.fromApi(json.stringOrNull("status"))
        return TranslateJob(
            jobId = json.optString("job_id"),
            status = status,
            stage = json.stringOrNull("stage"),
            // "message" is only an error when the job actually failed;
            // while running it may just describe progress.
            error = json.stringOrNull("error")
                ?: if (status == JobStatus.FAILED) json.stringOrNull("message") else null,
            targetLanguage = json.stringOrNull("target_language")?.lowercase(),
            mode = json.stringOrNull("mode")?.lowercase(),
            sourceLanguage = json.stringOrNull("source_language")?.lowercase(),
            translated = json.booleanOrNull("translated") ?: false,
            translationUnavailable =
                json.booleanOrNull("translation_unavailable") ?: false,
            burnInRequested = json.booleanOrNull("burn_in_requested"),
            burned = json.booleanOrNull("burned") ?: false,
            burnNote = json.stringOrNull("burn_note")?.trim()?.ifBlank { null },
            blurOriginalSubtitles = json.booleanOrNull("blur_original_subtitles"),
            blurApplied = json.booleanOrNull("blur_applied"),
            subtitleSize = json.stringOrNull("subtitle_size")?.lowercase(),
            subtitleColor = json.stringOrNull("subtitle_color")?.lowercase(),
            srtUrl = json.stringOrNull("srt_url"),
            videoUrl = json.stringOrNull("video_url"),
            transcript = json.transcriptOrNull(),
        )
    }

    /**
     * Splitter / long-to-short job: same fields as a translate job
     * (id or job_id, status, progress, stage, message, error, credit
     * fields) plus [itemsKey] ("parts" / "clips"), a list of
     * {index, title, duration_seconds, video_url, download_url}.
     * Parsed tolerantly: a missing index falls back to list position,
     * and the other list key is accepted if the expected one is absent.
     */
    private fun parseMultiVideoJob(body: String, itemsKey: String): MultiVideoJob {
        val json = JSONObject(body)
        val status = JobStatus.fromApi(json.stringOrNull("status"))
        val array = json.optJSONArray(itemsKey)
            ?: json.optJSONArray(if (itemsKey == "parts") "clips" else "parts")
        val items = mutableListOf<OutputVideoItem>()
        if (array != null) {
            for (position in 0 until array.length()) {
                val item = array.optJSONObject(position) ?: continue
                val duration = item.optDouble("duration_seconds", Double.NaN)
                items.add(
                    OutputVideoItem(
                        index = if (item.has("index")) item.optInt("index", position) else position,
                        title = item.stringOrNull("title")?.trim()?.ifBlank { null },
                        durationSeconds = if (duration.isNaN() || duration < 0.0) {
                            null
                        } else {
                            duration
                        },
                        videoUrl = item.stringOrNull("video_url"),
                        downloadUrl = item.stringOrNull("download_url"),
                    ),
                )
            }
        }
        val progressRaw = if (json.has("progress") && !json.isNull("progress")) {
            json.optDouble("progress", Double.NaN)
        } else {
            Double.NaN
        }
        return MultiVideoJob(
            jobId = json.optString("job_id").ifBlank { json.optString("id") },
            status = status,
            stage = json.stringOrNull("stage"),
            // Progress may arrive as 0-100 or a 0.0-1.0 fraction
            // (a bare 1 is read as 1%, not 100%); normalise to %.
            progress = if (progressRaw.isNaN()) {
                null
            } else if (progressRaw > 0.0 && progressRaw < 1.0) {
                (progressRaw * 100.0).toInt().coerceIn(0, 100)
            } else {
                progressRaw.toInt().coerceIn(0, 100)
            },
            message = json.stringOrNull("message")?.trim()?.ifBlank { null },
            // "message" is only an error when the job actually failed.
            error = json.stringOrNull("error")
                ?: if (status == JobStatus.FAILED) json.stringOrNull("message") else null,
            creditCost = json.intOrNull("credits_charged")
                ?: json.intOrNull("credit_cost")
                ?: json.intOrNull("cost_credits")
                ?: json.intOrNull("credits")
                ?: json.intOrNull("cost"),
            title = json.stringOrNull("title"),
            items = items.sortedBy { it.index },
        )
    }

    /**
     * Dhamma Studio job: same fields as a translate job (id or job_id,
     * status, progress, stage, message, error, credit fields) plus the
     * settings the server used and the finished video location.
     */
    private fun parseDhammaJob(body: String): DhammaJob {
        val json = JSONObject(body)
        val status = JobStatus.fromApi(json.stringOrNull("status"))
        val progressRaw = if (json.has("progress") && !json.isNull("progress")) {
            json.optDouble("progress", Double.NaN)
        } else {
            Double.NaN
        }
        return DhammaJob(
            jobId = json.optString("job_id").ifBlank { json.optString("id") },
            status = status,
            stage = json.stringOrNull("stage"),
            progress = if (progressRaw.isNaN()) {
                null
            } else if (progressRaw > 0.0 && progressRaw < 1.0) {
                (progressRaw * 100.0).toInt().coerceIn(0, 100)
            } else {
                progressRaw.toInt().coerceIn(0, 100)
            },
            message = json.stringOrNull("message")?.trim()?.ifBlank { null },
            // "message" is only an error when the job actually failed.
            error = json.stringOrNull("error")
                ?: if (status == JobStatus.FAILED) json.stringOrNull("message") else null,
            title = json.stringOrNull("title")?.trim()?.ifBlank { null },
            pitchSemitones = json.intOrNull("pitch_semitones"),
            background = json.stringOrNull("background")?.lowercase(),
            aspect = json.stringOrNull("aspect"),
            subtitles = json.booleanOrNull("subtitles"),
            creditCost = json.intOrNull("credits_charged")
                ?: json.intOrNull("credit_cost")
                ?: json.intOrNull("cost_credits")
                ?: json.intOrNull("credits")
                ?: json.intOrNull("cost"),
            videoUrl = json.stringOrNull("video_url")
                ?: json.stringOrNull("download_url"),
        )
    }

    private fun parseVoiceoverJob(body: String): VoiceoverJob {
        val json = JSONObject(body)
        val status = JobStatus.fromApi(json.stringOrNull("status"))
        return VoiceoverJob(
            jobId = json.optString("job_id"),
            status = status,
            stage = json.stringOrNull("stage"),
            isDemo = json.optBoolean("is_demo", false),
            // "message" is only an error when the job actually failed;
            // while running it may just describe progress.
            error = json.stringOrNull("error")
                ?: if (status == JobStatus.FAILED) json.stringOrNull("message") else null,
            title = json.stringOrNull("title"),
            scriptText = json.stringOrNull("script_text")
                ?: json.stringOrNull("script"),
            language = json.stringOrNull("language"),
            voice = json.stringOrNull("voice"),
            videoUrl = json.stringOrNull("video_url"),
            blurOriginalSubtitles =
                json.booleanOrNull("blur_original_subtitles"),
            blurApplied = json.booleanOrNull("blur_applied"),
            blurNote = json.stringOrNull("blur_note")?.trim()?.ifBlank { null },
            renderMode = json.stringOrNull("render_mode")?.lowercase(),
            editPlanUrl = json.stringOrNull("edit_plan_url"),
            narrationAudioUrl = json.stringOrNull("narration_audio_url"),
        )
    }

    /**
     * Reads the voice list tolerantly: a bare JSON array, an object
     * holding one under "voices"/"items"/"data", or a code→label map.
     * Each entry may be a plain id string or an object with id/code/
     * voice plus label/name and language. Unusable entries are skipped;
     * an empty result tells the caller to use the built-in defaults.
     */
    private fun parseVoices(body: String): List<VoiceOption> {
        val trimmed = body.trim()
        val array = when {
            trimmed.startsWith("[") ->
                runCatching { org.json.JSONArray(trimmed) }.getOrNull()
            trimmed.startsWith("{") -> {
                val root = runCatching { JSONObject(trimmed) }.getOrNull()
                root?.optJSONArray("voices")
                    ?: root?.optJSONArray("items")
                    ?: root?.optJSONArray("data")
                    ?: root?.let { map ->
                        // {"my-f": "Myanmar Female", ...} code → label map.
                        val voices = mutableListOf<VoiceOption>()
                        val keys = map.keys()
                        while (keys.hasNext()) {
                            val id = keys.next()
                            val label = map.stringOrNull(id) ?: id
                            voices.add(
                                VoiceOption(id, label, label, languageCodeOf(id, null)),
                            )
                        }
                        return voices.distinctBy { it.id }
                    }
            }
            else -> null
        } ?: return emptyList()

        val voices = mutableListOf<VoiceOption>()
        for (index in 0 until array.length()) {
            val item = array.opt(index)
            when (item) {
                is String -> if (item.isNotBlank()) {
                    voices.add(VoiceOption(item, item, item, languageCodeOf(item, null)))
                }
                is JSONObject -> {
                    val id = item.stringOrNull("id")
                        ?: item.stringOrNull("code")
                        ?: item.stringOrNull("voice")
                        ?: item.stringOrNull("value")
                    if (!id.isNullOrBlank()) {
                        val label = item.stringOrNull("label")
                            ?: item.stringOrNull("name")
                            ?: item.stringOrNull("title")
                            ?: item.stringOrNull("display_name")
                            ?: id
                        val language = item.stringOrNull("language")
                            ?: item.stringOrNull("lang")
                            ?: item.stringOrNull("locale")
                        voices.add(VoiceOption(id, label, label, languageCodeOf(id, language)))
                    }
                }
            }
        }
        return voices.distinctBy { it.id }
    }

    /** Normalises a voice's language to "my"/"en"/"th"/"ja" when it can be known. */
    private fun languageCodeOf(voiceId: String, language: String?): String? {
        val fromField = language?.lowercase()
        return when {
            fromField != null && (fromField.startsWith("my") || fromField == "burmese" ||
                fromField == "myanmar") -> "my"
            fromField != null && fromField.startsWith("en") -> "en"
            fromField != null && (fromField.startsWith("th") || fromField == "thai") -> "th"
            fromField != null && (fromField.startsWith("ja") || fromField == "japanese") -> "ja"
            voiceId.lowercase().startsWith("my") -> "my"
            voiceId.lowercase().startsWith("en") -> "en"
            voiceId.lowercase().startsWith("th") -> "th"
            voiceId.lowercase().startsWith("ja") -> "ja"
            else -> null
        }
    }

    /**
     * The finished subtitles job carries the transcript as plain text.
     * If the server ever sends timed segments instead, their texts are
     * joined so the result screen still shows the real words.
     */
    private fun JSONObject.transcriptOrNull(): String? {
        val raw = opt("transcript")
        if (raw is String) return raw.takeIf { it.isNotBlank() }
        val segments = optJSONArray("transcript") ?: optJSONArray("segments") ?: return null
        val texts = buildList {
            for (index in 0 until segments.length()) {
                val text = segments.optJSONObject(index)?.optString("text").orEmpty()
                if (text.isNotBlank()) add(text)
            }
        }
        return texts.joinToString("\n").ifBlank { null }
    }

    private fun JSONObject.stringOrNull(name: String): String? =
        if (isNull(name)) null else optString(name).takeIf { it.isNotEmpty() && it != "null" }

    /**
     * Optional boolean that an older server may not send at all: missing
     * or JSON null stays null instead of pretending to be false. A
     * string/number form is accepted defensively.
     */
    /** Optional int that may be missing, JSON null, or sent as a string. */
    private fun JSONObject.intOrNull(name: String): Int? =
        when (val raw = if (isNull(name)) null else opt(name)) {
            is Number -> raw.toInt()
            is String -> raw.trim().toIntOrNull()
            else -> null
        }

    private fun JSONObject.booleanOrNull(name: String): Boolean? =
        when (val raw = if (isNull(name)) null else opt(name)) {
            is Boolean -> raw
            is String -> when (raw.trim().lowercase()) {
                "true" -> true
                "false" -> false
                else -> null
            }
            is Number -> raw.toInt() != 0
            else -> null
        }

    /** Key points as clean non-blank strings; missing/wrong type = empty. */
    private fun JSONObject.keyPointsOrEmpty(): List<String> {
        val array = optJSONArray("key_points") ?: return emptyList()
        val points = mutableListOf<String>()
        for (index in 0 until array.length()) {
            val item = array.opt(index)
            if (item is String && item.isNotBlank()) points.add(item.trim())
        }
        return points
    }

    /** Form fields for a proxy_local upload; empty for server render. */
    private fun proxyFields(proxy: ProxyUploadMeta?): List<Pair<String, String>> =
        if (proxy == null) {
            emptyList()
        } else {
            listOf(
                "render_mode" to RENDER_MODE_PROXY_LOCAL,
                "original_width" to proxy.originalWidth.toString(),
                "original_height" to proxy.originalHeight.toString(),
                "original_duration_ms" to proxy.originalDurationMs.toString(),
                "original_size_bytes" to proxy.originalSizeBytes.toString(),
            )
        }

    /**
     * Resolves a server-given location: absolute URLs pass through,
     * "/..." is taken from the server origin, anything else is
     * relative to the API base (which ends with "/").
     */
    private fun resolveServerUrl(rawUrl: String): String {
        val raw = rawUrl.trim()
        return when {
            raw.startsWith("http://") || raw.startsWith("https://") -> raw
            raw.startsWith("//") -> "https:$raw"
            raw.startsWith("/") -> {
                val base = URL(baseUrl)
                val port = if (base.port > 0) ":${base.port}" else ""
                "${base.protocol}://${base.host}$port$raw"
            }
            else -> baseUrl + raw.removePrefix("./")
        }
    }

    /** Opens a resolved server URL; auth only for our own host. */
    private fun openResolved(rawUrl: String): HttpURLConnection {
        val resolved = resolveServerUrl(rawUrl)
        val connection = try {
            URL(resolved).openConnection() as HttpURLConnection
        } catch (error: IOException) {
            throw LinnClipApiException(NETWORK_MESSAGE)
        }
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        val sameHost = runCatching {
            URL(resolved).host.equals(URL(baseUrl).host, ignoreCase = true)
        }.getOrDefault(false)
        if (sameHost && !token.isNullOrBlank()) {
            connection.setRequestProperty("Authorization", "Bearer $token")
        }
        return connection
    }

    private fun requestResolved(rawUrl: String): String {
        val connection = openResolved(rawUrl)
        connection.requestMethod = "GET"
        try {
            return readBody(connection)
        } catch (error: IOException) {
            throw LinnClipApiException(NETWORK_MESSAGE)
        } finally {
            connection.disconnect()
        }
    }

    /** Parses the edit-plan JSON tolerantly (missing lists = empty). */
    private fun parseEditPlan(body: String): EditPlan {
        val json = JSONObject(body)
        val segments = mutableListOf<EditPlanSegment>()
        val segmentArray = json.optJSONArray("segments")
        if (segmentArray != null) {
            for (position in 0 until segmentArray.length()) {
                val item = segmentArray.optJSONObject(position) ?: continue
                segments.add(
                    EditPlanSegment(
                        index = item.optInt("index", position),
                        sourceStart = item.doubleOrZero("source_start"),
                        sourceEnd = item.doubleOrZero("source_end"),
                        outputStart = item.doubleOrZero("output_start"),
                        outputEnd = item.doubleOrZero("output_end"),
                        text = item.optString("text"),
                        speakerType = item.stringOrNull("speaker_type"),
                    ),
                )
            }
        }
        val subtitles = mutableListOf<EditPlanSubtitleSegment>()
        val subtitleArray = json.optJSONArray("subtitle_segments")
        if (subtitleArray != null) {
            for (position in 0 until subtitleArray.length()) {
                val item = subtitleArray.optJSONObject(position) ?: continue
                subtitles.add(
                    EditPlanSubtitleSegment(
                        start = item.doubleOrZero("start"),
                        end = item.doubleOrZero("end"),
                        text = item.optString("text"),
                    ),
                )
            }
        }
        val narration = mutableListOf<EditPlanNarrationSegment>()
        val narrationArray = json.optJSONArray("narration_segments")
        if (narrationArray != null) {
            for (position in 0 until narrationArray.length()) {
                val item = narrationArray.optJSONObject(position) ?: continue
                narration.add(
                    EditPlanNarrationSegment(
                        index = item.optInt("index", position),
                        outputStart = item.doubleOrZero("output_start"),
                        duration = item.doubleOrZero("duration"),
                        text = item.optString("text"),
                        speakerType = item.stringOrNull("speaker_type"),
                        audioUrl = item.stringOrNull("audio_url"),
                    ),
                )
            }
        }
        return EditPlan(
            version = json.optInt("version", 1),
            tool = json.optString("tool"),
            jobId = json.optString("job_id"),
            segments = segments,
            subtitleSegments = subtitles,
            narrationSegments = narration,
            keepOriginal = json.booleanOrNull("keep_original") ?: false,
            blurOriginalSubtitles =
                json.booleanOrNull("blur_original_subtitles") ?: false,
            subtitlesEnabled = json.booleanOrNull("subtitles_enabled") ?: false,
            fallbackVideoUrl = json.stringOrNull("fallback_video_url"),
        )
    }

    private fun JSONObject.doubleOrZero(name: String): Double {
        val value = optDouble(name, 0.0)
        return if (value.isNaN() || value < 0.0) 0.0 else value
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    companion object {
        /** Server address — fixed in code, never typed by the user. */
        const val BASE_URL = "https://linntechnology.ooguy.com/recap/"

        private const val ASPECT_RATIO = "9:16"
        private const val BUFFER_SIZE = 64 * 1024
        private const val UPLOAD_BUFFER_SIZE = 256 * 1024
        private const val CONNECT_TIMEOUT_MS = 30_000
        private const val READ_TIMEOUT_MS = 60_000
        private const val TRANSFER_TIMEOUT_MS = 300_000
        private const val NETWORK_MESSAGE =
            "Cannot reach the server. Check your internet connection and try again."
    }
}

