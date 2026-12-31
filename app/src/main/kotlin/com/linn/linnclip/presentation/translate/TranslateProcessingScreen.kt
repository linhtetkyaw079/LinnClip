package com.linn.linnclip.presentation.translate

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linn.linnclip.domain.model.JobStatus
import com.linn.linnclip.domain.model.TranslateMode
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.DarkCard
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.GradientRing
import com.linn.linnclip.presentation.common.InsufficientCreditsDialog
import com.linn.linnclip.presentation.common.OutlineButton
import com.linn.linnclip.presentation.common.ProcessingChecklist
import com.linn.linnclip.presentation.common.StatusChip
import com.linn.linnclip.presentation.common.VideoThumb
import com.linn.linnclip.presentation.theme.AppGradient
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.NavyCard
import com.linn.linnclip.presentation.theme.AppText
import java.util.Locale
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import com.linn.linnclip.presentation.common.ProcessingServiceEffect
import com.linn.linnclip.presentation.common.rememberProcessingLeaveHandler
import com.linn.linnclip.service.ProcessingServiceController

/**
 * Checklist steps for a translate job. The Rendering step only exists
 * when the user asked to burn the subtitles into the video, and the
 * listening step is worded for lyrics in music mode. The API reports
 * stages, never a percentage, so the checklist only ever reflects the
 * stage the server actually reported — the only real percentage is the
 * file upload.
 */
private fun processingSteps(burnIn: Boolean, mode: TranslateMode): List<Pair<String, String>> =
    buildList {
        add(
            AppStrings.t("ဗီဒီယို ပြင်ဆင်မယ်", "Preparing video") to
                AppStrings.t("ဗီဒီယိုကို စစ်ပြီး ပြင်ဆင်နေပါတယ်", "Checking and preparing the video"),
        )
        if (mode == TranslateMode.MUSIC) {
            add(
                AppStrings.t("သီချင်း နားထောင်မယ်", "Listening to the song") to
                    AppStrings.t(
                        "သီဆိုသံကနေ သီချင်းစာသား ထုတ်နေပါတယ်",
                        "Turning the singing into lyrics",
                    ),
            )
        } else {
            add(
                AppStrings.t("အသံ နားထောင်မယ်", "Transcribing speech") to
                    AppStrings.t("ပြောသမျှကို စာသားထုတ်နေပါတယ်", "Turning speech into text"),
            )
        }
        add(
            AppStrings.t("ဘာသာပြန်မယ်", "Translating") to
                AppStrings.t(
                    "စာတန်းထိုးကို ဘာသာပြန်ပြီး အချိန်နဲ့ ကိုက်အောင် စီစဉ်နေပါတယ်",
                    "Translating the subtitles and timing them to the video",
                ),
        )
        if (burnIn) {
            add(
                AppStrings.t("ဗီဒီယိုထဲ ထည့်မယ်", "Rendering video") to
                    AppStrings.t(
                        "ဘာသာပြန်စာတန်းထိုးကို ဗီဒီယိုထဲ ထည့်နေပါတယ်",
                        "Burning translated subtitles into the video",
                    ),
            )
        }
        add(
            AppStrings.t("ပြီးပါပြီ", "Done") to
                AppStrings.t(
                    "ဘာသာပြန်စာတန်းထိုး အသင့်ဖြစ်ပါမယ်",
                    "Your translated subtitles will be ready",
                ),
        )
    }

/** Index into [processingSteps] for a backend stage; -1 for an unknown stage. */
private fun stepIndexForStage(stage: String?, burnIn: Boolean, mode: TranslateMode): Int =
    when (stage) {
        "VALIDATING", "PREPARING", "DOWNLOADING" -> 0
        "TRANSCRIPT", "TRANSCRIBING", "LISTENING" -> 1
        "TRANSLATING", "SUBTITLES", "WRITING" -> 2
        "RENDERING", "BURNING", "BLURRING" -> if (burnIn) 3 else 2
        "FINALIZING" -> processingSteps(burnIn, mode).lastIndex
        else -> -1
    }

@Composable
fun TranslateProcessingScreen(
    viewModel: TranslateFlowViewModel,
    onDone: () -> Unit,
    onBack: () -> Unit,
    onOpenPlans: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Leaving while processing auto-cancels the job (Linn, 2026-12-22):
    // system back and the top back button both stop polling/upload and
    // ask the server to cancel (credits refunded server-side). On an
    // error/cancelled screen there is nothing running, so just leave.
    val context = LocalContext.current
    // Running = a job is (or is about to be) processing: not cancelled,
    // no error, not finished. Drives the foreground service and the
    // warn-first back guard below.
    val isRunning = !state.isCancelled && state.processingError == null && !state.isFinished
    val leaveProcessing = rememberProcessingLeaveHandler(isRunning = isRunning) {
        if (isRunning) {
            viewModel.cancelTranslate()
        }
        onBack()
    }
    BackHandler(onBack = leaveProcessing)

    // Foreground service: keeps processing alive backgrounded/screen-off
    // and shows the stage in a notification; stops on complete/fail/cancel.
    ProcessingServiceEffect(
        isRunning = isRunning,
        title = AppStrings.t("AI လုပ်ဆောင်မှု", "AI Processing"),
        message = processingMessage(state),
        progressPercent = state.uploadProgressPercent,
    )

    // Animated dots on the heading: 0–3 dots, cycling about every 450 ms.
    var dotCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(450L)
            dotCount = (dotCount + 1) % 4
        }
    }

    LaunchedEffect(Unit) { viewModel.startTranslate() }

    // Move on when the job finished and the result files were fetched.
    LaunchedEffect(state.isFinished) {
        if (state.isFinished) {
            ProcessingServiceController.stop(context)
            onDone()
        }
    }

    val submitted = state.submittedSettings ?: state.settings
    val burnIn = submitted.burnIn
    val mode = submitted.mode
    val steps = processingSteps(burnIn, mode)
    val job = state.job

    // HTTP 402 on submit: needed vs balance, with a way to Plans.
    state.insufficientCredits?.let { info ->
        InsufficientCreditsDialog(
            info = info,
            onDismiss = viewModel::dismissInsufficientCredits,
            onOpenPlans = {
                viewModel.dismissInsufficientCredits()
                onOpenPlans()
            },
        )
    }

    AppScaffold(
        title = AppStrings.t("AI လုပ်ဆောင်မှု", "AI Processing"),
        onBack = leaveProcessing,
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val error = state.processingError
            when {
                error != null -> {
                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = AppStrings.t("အမှားတစ်ခု ဖြစ်သွားပါတယ်", "Something went wrong"),
                        style = MaterialTheme.typography.headlineSmall,
                        color = AppText,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = AppStrings.errorText(error),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                    if (state.blockingJobId != null) {
                        GradientButton(
                            text = AppStrings.t("ယခင်ဟာ ရပ်ပြီး ပြန်စမယ်", "Cancel & retry"),
                            onClick = viewModel::cancelPreviousAndRetry,
                        )
                    } else {
                        GradientButton(
                            text = AppStrings.t("ပြန်ကြိုးစားမယ်", "Try again"),
                            onClick = viewModel::startTranslate,
                        )
                    }
                    OutlineButton(text = AppStrings.t("နောက်ပြန်သွားမယ်", "Go back"), onClick = onBack)
                }
                state.isCancelled -> {
                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = AppStrings.t("ဘာသာပြန်တာ ရပ်လိုက်ပါပြီ။", "Translate cancelled."),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MutedText,
                    )
                    GradientButton(text = AppStrings.t("နောက်ပြန်သွားမယ်", "Go back"), onClick = onBack)
                }
                else -> {
                    StatusChip(text = AppStrings.t("လုပ်ဆောင်နေပါတယ်", "Processing"))
                    GradientRing(size = 200.dp)
                    Text(
                        text = AppStrings.t("ဘာသာပြန်နေပါတယ်", "Translating Your Video") +
                            ".".repeat(dotCount),
                        style = MaterialTheme.typography.headlineSmall,
                        color = AppText,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = if (mode == TranslateMode.MUSIC) {
                            AppStrings.t(
                                "AI က သီချင်းကို နားထောင်ပြီး စာသားကို " +
                                    "ဘာသာပြန်ပေးနေပါတယ်။",
                                "Our AI is listening to the song and " +
                                    "translating the lyrics for you.",
                            )
                        } else {
                            AppStrings.t(
                                "AI က ဗီဒီယိုကို နားထောင်ပြီး စာတန်းထိုးကို " +
                                    "ဘာသာပြန်ပေးနေပါတယ်။",
                                "Our AI is listening to the video and " +
                                    "translating the subtitles for you.",
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = processingMessage(state),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                        textAlign = TextAlign.Center,
                    )
                    // Real upload progress only — shown while bytes are
                    // actually being sent, never invented for later stages.
                    val uploadPercent = state.uploadProgressPercent
                    val uploadFraction by animateFloatAsState(
                        targetValue = (uploadPercent ?: 0) / 100f,
                        animationSpec = tween(durationMillis = 300),
                        label = "uploadProgress",
                    )
                    if (uploadPercent != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(NavyCard),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(uploadFraction.coerceIn(0f, 1f))
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(AppGradient),
                            )
                        }
                    }
                    val currentIndex = when {
                        // Uploading / sending the link: step 0 is running.
                        uploadPercent != null || job == null -> 0
                        job.status == JobStatus.COMPLETED -> steps.size
                        job.status == JobStatus.QUEUED -> 0
                        else -> stepIndexForStage(job.stage, burnIn, mode)
                    }
                    ProcessingChecklist(
                        steps = steps,
                        currentIndex = currentIndex,
                    )
                    state.submittedSource?.let { source ->
                        DarkCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                VideoThumb(size = 48.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = source,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = AppText,
                                        maxLines = 2,
                                    )
                                    Text(
                                        text = AppStrings.t(
                                            "မူရင်း ဗီဒီယို",
                                            "Original video",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = AppStrings.t("မိနစ် အနည်းငယ် ကြာနိုင်ပါတယ်...", "This may take a few minutes..."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(NavyCard)
                            .padding(vertical = 14.dp, horizontal = 16.dp),
                    )
                    OutlineButton(
                        text = AppStrings.t("ရပ်မယ်", "Cancel"),
                        onClick = viewModel::cancelTranslate,
                    )
                }
            }
        }
    }
}

private fun formatUploadMegabytes(bytes: Long): String =
    "%.1f".format(Locale.US, bytes / (1024.0 * 1024.0))

/**
 * Single-language description of what is really happening
 * right now. The API reports stages, not a percentage, so no progress
 * number is ever invented — except the upload, where the percent and
 * megabytes come from real bytes sent.
 */
private fun processingMessage(state: TranslateFlowUiState): String {
    val uploadPercent = state.uploadProgressPercent
    if (uploadPercent != null) {
        val sizes = "(${formatUploadMegabytes(state.uploadSentBytes)} / " +
            "${formatUploadMegabytes(state.uploadTotalBytes)} MB)"
        return AppStrings.t(
            "ဗီဒီယို တင်နေပါတယ်… $uploadPercent% $sizes",
            "Uploading your video… $uploadPercent% $sizes",
        )
    }
    val isLink = state.url.isNotBlank()
    val job = state.job ?: return if (isLink) {
        AppStrings.t(
            "လင့်ခ်ကို server သို့ ပို့နေပါတယ်…",
            "Sending your link to the server…",
        )
    } else {
        AppStrings.t("ဗီဒီယို တင်နေပါတယ်…", "Uploading your video…")
    }
    return when (job.status) {
        JobStatus.QUEUED ->
            AppStrings.t("အလှည့်စောင့်နေပါတယ်…", "Waiting in queue…")
        JobStatus.COMPLETED ->
            AppStrings.t(
                "ဘာသာပြန်ဖိုင်တွေ ဒေါင်းလုဒ်လုပ်နေပါတယ်…",
                "Downloading your translated files…",
            )
        JobStatus.PROCESSING -> when (job.stage) {
            "VALIDATING" ->
                AppStrings.t("ဗီဒီယိုကို စစ်ဆေးနေပါတယ်…", "Checking your video…")
            "PREPARING", "DOWNLOADING" -> if (isLink) {
                AppStrings.t(
                    "YouTube/TikTok ကနေ ဗီဒီယို ဒေါင်းလုဒ်လုပ်နေပါတယ်…",
                    "Downloading the video from the link…",
                )
            } else {
                AppStrings.t(
                    "တင်ထားတဲ့ ဗီဒီယိုကို ပြင်ဆင်နေပါတယ်…",
                    "Preparing your uploaded video…",
                )
            }
            "TRANSCRIPT", "TRANSCRIBING", "LISTENING" ->
                AppStrings.t(
                    "အသံကို နားထောင်ပြီး စာသားထုတ်နေပါတယ်…",
                    "Listening and transcribing…",
                )
            "TRANSLATING" ->
                AppStrings.t("ဘာသာပြန်နေပါတယ်…", "Translating the subtitles…")
            "SUBTITLES", "WRITING" ->
                AppStrings.t("စာတန်းထိုး ရေးနေပါတယ်…", "Writing the subtitles…")
            "BLURRING" ->
                AppStrings.t(
                    "မူရင်း စာတန်းထိုးကို ဖုံးနေပါတယ်…",
                    "Blurring the original subtitles…",
                )
            "RENDERING", "BURNING" ->
                AppStrings.t(
                    "ဗီဒီယိုထဲ စာတန်း ထည့်နေပါတယ်…",
                    "Burning subtitles into the video…",
                )
            "FINALIZING" ->
                AppStrings.t("အဆုံးသတ် ပြင်ဆင်နေပါတယ်…", "Finishing up…")
            else -> AppStrings.t("လုပ်ဆောင်နေပါတယ်…", "Processing…")
        }
        else -> AppStrings.t("လုပ်ဆောင်နေပါတယ်…", "Processing…")
    }
}
