package com.linn.linnclip.presentation.dhamma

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
import com.linn.linnclip.presentation.theme.AppText
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.NavyCard
import java.util.Locale
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import com.linn.linnclip.presentation.common.ProcessingServiceEffect
import com.linn.linnclip.presentation.common.rememberProcessingLeaveHandler
import com.linn.linnclip.service.ProcessingServiceController

/**
 * Checklist steps for a Dhamma job. The subtitles step only exists when
 * the user asked for subtitles. The checklist only reflects the stage
 * the server actually reported; the only real percentage is the upload
 * (and a server-reported progress value, when it sends one).
 */
private fun processingSteps(subtitles: Boolean): List<Pair<String, String>> =
    buildList {
        add(
            AppStrings.t("ဖိုင် ပြင်ဆင်မယ်", "Preparing") to
                AppStrings.t(
                    "တရားတော် ဖိုင်ကို စစ်ပြီး ပြင်ဆင်နေပါတယ်",
                    "Checking and preparing the Dhamma audio",
                ),
        )
        add(
            AppStrings.t("အသံ ပြင်မယ်", "Adjusting pitch") to
                AppStrings.t(
                    "ရွေးထားတဲ့ အနိမ့်အမြင့်အတိုင်း အသံကို ပြင်နေပါတယ်",
                    "Adjusting the voice to the chosen pitch",
                ),
        )
        if (subtitles) {
            add(
                AppStrings.t("စာတန်းထိုး လုပ်မယ်", "Making subtitles") to
                    AppStrings.t(
                        "အသံကို နားထောင်ပြီး စာတန်းထိုး ထုတ်နေပါတယ်",
                        "Listening and writing the subtitles",
                    ),
            )
        }
        add(
            AppStrings.t("ဗီဒီယို ထုတ်မယ်", "Rendering video") to
                AppStrings.t(
                    "နောက်ခံ၊ ပုံနဲ့ ခေါင်းစဉ်နဲ့ ဗီဒီယို ထုတ်နေပါတယ်",
                    "Rendering with the background, images and title",
                ),
        )
        add(
            AppStrings.t("ပြီးပါပြီ", "Done") to
                AppStrings.t(
                    "တရားတော် ဗီဒီယို အသင့်ဖြစ်ပါမယ်",
                    "Your Dhamma video will be ready",
                ),
        )
    }

/** Index into [processingSteps] for a backend stage; -1 when unknown. */
private fun stepIndexForStage(stage: String?, subtitles: Boolean): Int =
    when (stage?.uppercase()) {
        "VALIDATING", "PREPARING", "DOWNLOADING" -> 0
        "PITCH", "AUDIO", "PITCHING" -> 1
        "TRANSCRIPT", "TRANSCRIBING", "LISTENING", "SUBTITLES", "WRITING" ->
            if (subtitles) 2 else 1
        "RENDERING", "ENCODING", "BACKGROUND", "BURNING" ->
            if (subtitles) 3 else 2
        "FINALIZING" -> processingSteps(subtitles).lastIndex
        else -> -1
    }

@Composable
fun DhammaProcessingScreen(
    viewModel: DhammaFlowViewModel,
    onDone: () -> Unit,
    onBack: () -> Unit,
    onOpenPlans: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Leaving while processing auto-cancels the job: system back and the
    // top back button both stop polling/upload and ask the server to
    // cancel (credits refunded server-side).
    val context = LocalContext.current
    // Running = a job is (or is about to be) processing: not cancelled,
    // no error, not finished. Drives the foreground service and the
    // warn-first back guard below.
    val isRunning = !state.isCancelled && state.processingError == null && !state.isFinished
    val leaveProcessing = rememberProcessingLeaveHandler(isRunning = isRunning) {
        if (isRunning) {
            viewModel.cancelDhamma()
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

    var dotCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(450L)
            dotCount = (dotCount + 1) % 4
        }
    }

    LaunchedEffect(Unit) { viewModel.startDhamma() }

    LaunchedEffect(state.isFinished) {
        if (state.isFinished) {
            ProcessingServiceController.stop(context)
            onDone()
        }
    }

    val submitted = state.submittedSettings ?: state.settings
    val steps = processingSteps(submitted.subtitles)
    val job = state.job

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
                            onClick = viewModel::startDhamma,
                        )
                    }
                    OutlineButton(text = AppStrings.t("နောက်ပြန်သွားမယ်", "Go back"), onClick = onBack)
                }
                state.isCancelled -> {
                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = AppStrings.t(
                            "လုပ်ဆောင်တာ ရပ်လိုက်ပါပြီ။ credits ပြန်အမ်းပေးပါမယ်။",
                            "Cancelled. Your credits will be refunded.",
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MutedText,
                        textAlign = TextAlign.Center,
                    )
                    GradientButton(text = AppStrings.t("နောက်ပြန်သွားမယ်", "Go back"), onClick = onBack)
                }
                else -> {
                    StatusChip(text = AppStrings.t("လုပ်ဆောင်နေပါတယ်", "Processing"))
                    GradientRing(size = 200.dp)
                    Text(
                        text = AppStrings.t("တရားတော် ဗီဒီယို လုပ်နေပါတယ်", "Making Your Dhamma Video") +
                            ".".repeat(dotCount),
                        style = MaterialTheme.typography.headlineSmall,
                        color = AppText,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = processingMessage(state),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                        textAlign = TextAlign.Center,
                    )
                    val progressValue = job?.progress
                    if (progressValue != null &&
                        state.uploadProgressPercent == null &&
                        job?.isRunning == true
                    ) {
                        StatusChip(text = "$progressValue%")
                    }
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
                        uploadPercent != null || job == null -> 0
                        job.status == JobStatus.COMPLETED -> steps.size
                        job.status == JobStatus.QUEUED -> 0
                        else -> stepIndexForStage(job.stage, submitted.subtitles)
                    }
                    ProcessingChecklist(
                        steps = steps,
                        currentIndex = currentIndex,
                    )
                    state.submittedSourceLabel?.let { sourceLabel ->
                        DarkCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                VideoThumb(size = 48.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sourceLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = AppText,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = AppStrings.t("မူရင်း ဖိုင်", "Original source"),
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
                        onClick = viewModel::cancelDhamma,
                    )
                    Text(
                        text = AppStrings.t(
                            "နောက်ပြန်သွားရင်လည်း အလုပ်ကို ရပ်ပြီး " +
                                "credits ပြန်အမ်းပေးပါမယ်။",
                            "Going back also stops the job and refunds " +
                                "the credits.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private fun formatUploadMegabytes(bytes: Long): String =
    "%.1f".format(Locale.US, bytes / (1024.0 * 1024.0))

/** Single-language description of what is really happening now. */
private fun processingMessage(state: DhammaFlowUiState): String {
    val uploadPercent = state.uploadProgressPercent
    if (uploadPercent != null) {
        val sizes = "(${formatUploadMegabytes(state.uploadSentBytes)} / " +
            "${formatUploadMegabytes(state.uploadTotalBytes)} MB)"
        return AppStrings.t(
            "ဖိုင် တင်နေပါတယ်… $uploadPercent% $sizes",
            "Uploading your file… $uploadPercent% $sizes",
        )
    }
    val isLink = state.url.isNotBlank()
    val job = state.job ?: return if (isLink) {
        AppStrings.t(
            "လင့်ခ်ကို server သို့ ပို့နေပါတယ်…",
            "Sending your link to the server…",
        )
    } else {
        AppStrings.t("ဖိုင် တင်နေပါတယ်…", "Uploading your file…")
    }
    return when (job.status) {
        JobStatus.QUEUED ->
            AppStrings.t("အလှည့်စောင့်နေပါတယ်…", "Waiting in queue…")
        JobStatus.COMPLETED ->
            AppStrings.t(
                "တရားတော် ဗီဒီယို ဒေါင်းလုဒ်လုပ်နေပါတယ်…",
                "Downloading your Dhamma video…",
            )
        JobStatus.PROCESSING -> when (job.stage?.uppercase()) {
            "VALIDATING" ->
                AppStrings.t("ဖိုင်ကို စစ်ဆေးနေပါတယ်…", "Checking your file…")
            "PREPARING", "DOWNLOADING" -> if (isLink) {
                AppStrings.t(
                    "YouTube/TikTok ကနေ ဒေါင်းလုဒ်လုပ်နေပါတယ်…",
                    "Downloading from the link…",
                )
            } else {
                AppStrings.t(
                    "တင်ထားတဲ့ ဖိုင်ကို ပြင်ဆင်နေပါတယ်…",
                    "Preparing your uploaded file…",
                )
            }
            "PITCH", "AUDIO", "PITCHING" ->
                AppStrings.t("အသံ အနိမ့်အမြင့် ပြင်နေပါတယ်…", "Adjusting the voice pitch…")
            "TRANSCRIPT", "TRANSCRIBING", "LISTENING", "SUBTITLES", "WRITING" ->
                AppStrings.t("စာတန်းထိုး လုပ်နေပါတယ်…", "Making the subtitles…")
            "RENDERING", "ENCODING", "BACKGROUND", "BURNING" ->
                AppStrings.t("ဗီဒီယို ထုတ်နေပါတယ်…", "Rendering the video…")
            "FINALIZING" ->
                AppStrings.t("အဆုံးသတ် ပြင်ဆင်နေပါတယ်…", "Finishing up…")
            else -> job.message?.takeIf { it.isNotBlank() }
                ?: AppStrings.t("လုပ်ဆောင်နေပါတယ်…", "Processing…")
        }
        else -> AppStrings.t("လုပ်ဆောင်နေပါတယ်…", "Processing…")
    }
}
