package com.linn.linnclip.presentation.multivideo

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.linn.linnclip.domain.model.JobStatus
import com.linn.linnclip.presentation.common.ActionTile
import com.linn.linnclip.presentation.common.AppIcon
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.ChoicePill
import com.linn.linnclip.presentation.common.CreditEstimateNote
import com.linn.linnclip.presentation.common.DarkCard
import com.linn.linnclip.presentation.common.DashedPickerBox
import com.linn.linnclip.presentation.common.FullscreenVideoDialog
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.GradientRing
import com.linn.linnclip.presentation.common.InsufficientCreditsDialog
import com.linn.linnclip.presentation.common.LinkInputCard
import com.linn.linnclip.presentation.common.OrDivider
import com.linn.linnclip.presentation.common.OutlineButton
import com.linn.linnclip.presentation.common.ProcessingChecklist
import com.linn.linnclip.presentation.common.SectionTitle
import com.linn.linnclip.presentation.common.SelectedVideoCard
import com.linn.linnclip.presentation.common.StatusChip
import com.linn.linnclip.presentation.common.VideoThumb
import com.linn.linnclip.presentation.common.estimatedCredits
import com.linn.linnclip.presentation.common.formatClock
import com.linn.linnclip.presentation.common.formatMegabytes
import com.linn.linnclip.presentation.common.looksLikeSupportedLink
import com.linn.linnclip.presentation.common.shareFile
import com.linn.linnclip.presentation.theme.AppGradient
import com.linn.linnclip.presentation.theme.AppGradientDiagonal
import com.linn.linnclip.presentation.theme.AppText
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.NavyCard
import java.io.File
import java.util.Locale
import kotlinx.coroutines.delay
import com.linn.linnclip.presentation.common.ProcessingServiceEffect
import com.linn.linnclip.presentation.common.rememberProcessingLeaveHandler
import com.linn.linnclip.service.ProcessingServiceController

/** Single-language title for a multi-output tool. */
fun multiVideoTitle(tool: MultiVideoTool): String = when (tool) {
    MultiVideoTool.SPLITTER -> AppStrings.t("ဗီဒီယို ခွဲမယ်", "Splitter")
    MultiVideoTool.LONG_TO_SHORT -> AppStrings.t("အရှည်မှ အတို", "Long to Short")
}

/**
 * Create step shared by Splitter and Long to Short: paste a
 * YouTube / TikTok link OR pick a video file (exactly one source),
 * then the tool's one choice — part length, or clip count with the
 * original-audio + Myanmar-subtitles mode.
 */
@Composable
fun MultiVideoCreateScreen(
    tool: MultiVideoTool,
    viewModel: MultiVideoFlowViewModel,
    onStart: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.onVideoPicked(uri)
    }
    val link = state.url
    val linkLooksWrong = link.isNotBlank() && !looksLikeSupportedLink(link)

    AppScaffold(title = multiVideoTitle(tool), onBack = onBack) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DashedPickerBox(
                title = AppStrings.t("ဗီဒီယို တင်မယ်", "Upload Video"),
                subtitle = AppStrings.t(
                    "ဖုန်းထဲက ဗီဒီယို ရွေးပါ",
                    "Tap to browse from your device",
                ),
                chips = listOf(
                    "MP4", "MOV", "MKV", "WebM",
                    AppStrings.t("20 MB / 120 မိနစ် အထိ", "Up to 20 MB / 120 min"),
                ),
                onClick = { if (!state.isReadingVideo) picker.launch(arrayOf("video/*")) },
            )

            if (state.isReadingVideo) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(color = AppText)
                    Text(
                        text = AppStrings.t("ဗီဒီယို ဖတ်နေပါတယ်…", "Reading video…"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                    )
                }
            }

            state.video?.let { video ->
                SelectedVideoCard(
                    name = video.displayName,
                    meta = AppStrings.t(
                        "ကြာချိန် ${formatClock(video.durationMs / 1000)}, " +
                            "အရွယ် ${formatMegabytes(video.sizeBytes)}",
                        "Length ${formatClock(video.durationMs / 1000)}, " +
                            "Size ${formatMegabytes(video.sizeBytes)}",
                    ),
                    onReplace = {
                        if (!state.isReadingVideo) picker.launch(arrayOf("video/*"))
                    },
                )
            }

            state.videoError?.let { message ->
                Text(
                    text = AppStrings.errorText(message),
                    color = MaterialTheme.colorScheme.error,
                )
            }

            OrDivider()

            LinkInputCard(
                value = link,
                onValueChange = viewModel::onUrlChanged,
                errorText = if (linkLooksWrong) {
                    AppStrings.t(
                        "YouTube သို့မဟုတ် TikTok လင့်ခ် မဟုတ်သလို ဖြစ်နေပါတယ်။ " +
                            "လင့်ခ်ကို စစ်ပြီး ပြန်ကြိုးစားပါ။",
                        "This doesn't look like a YouTube or TikTok link. " +
                            "Check the link and try again.",
                    )
                } else {
                    null
                },
            )

            when (tool) {
                MultiVideoTool.SPLITTER -> {
                    SectionTitle(
                        AppStrings.t("အပိုင်း တစ်ပိုင်း ကြာချိန်", "Length of each part"),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        listOf(1, 2, 3, 5).forEach { minutes ->
                            ChoicePill(
                                label = AppStrings.t("$minutes မိနစ်", "$minutes min"),
                                selected = state.partMinutes == minutes,
                                onSelect = { viewModel.setPartMinutes(minutes) },
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                            )
                        }
                    }
                    Text(
                        text = AppStrings.t(
                            "ဗီဒီယိုအရှည်ကို ရွေးထားတဲ့ ကြာချိန်အတိုင်း " +
                                "အပိုင်းတွေ ခွဲပေးပါမယ်။ နောက်ဆုံး အပိုင်းက " +
                                "ပိုတိုနိုင်ပါတယ်။",
                            "The long video is cut into parts of the chosen " +
                                "length. The last part may be shorter.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                    )
                }
                MultiVideoTool.LONG_TO_SHORT -> {
                    SectionTitle(AppStrings.t("Clip အရေအတွက်", "Number of clips"))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        (1..5).forEach { count ->
                            ChoicePill(
                                label = count.toString(),
                                selected = state.clipCount == count,
                                onSelect = { viewModel.setClipCount(count) },
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                            )
                        }
                    }
                    DarkCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            AppIcon(symbol = "longtoshort", size = 28.dp, tint = AppText)
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = AppStrings.t(
                                        "မူရင်း အသံ + မြန်မာ စာတန်းထိုး",
                                        "Original audio + Myanmar subtitles",
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = AppText,
                                )
                                Text(
                                    text = AppStrings.t(
                                        "အကောင်းဆုံး အပိုင်းတွေကို ရွေးပြီး " +
                                            "မြန်မာ စာတန်းထိုး ထည့်ပေးပါမယ်။ " +
                                            "အသံကို မပြောင်းပါ။",
                                        "The best moments are picked and given " +
                                            "Myanmar subtitles. The audio stays " +
                                            "original.",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedText,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // Base credits tiered by duration (see CreditUi); a link's
            // duration is unknown here, so show "base+" with the note.
            val baseCredits = tool.baseCredits
            val cost = estimatedCredits(baseCredits, state.video?.durationMs)
            val costLabel = cost?.toString() ?: "$baseCredits+"
            CreditEstimateNote(
                baseCredits = baseCredits,
                durationMs = state.video?.durationMs,
                isLink = link.isNotBlank(),
            )
            GradientButton(
                text = when (tool) {
                    MultiVideoTool.SPLITTER -> AppStrings.t(
                        "ခွဲတာ စမယ် — $costLabel credits →",
                        "Start splitting — $costLabel credits →",
                    )
                    MultiVideoTool.LONG_TO_SHORT -> AppStrings.t(
                        "Clip လုပ်တာ စမယ် — $costLabel credits →",
                        "Make clips — $costLabel credits →",
                    )
                },
                onClick = onStart,
                enabled = state.hasSource && !state.isReadingVideo && !linkLooksWrong,
            )
        }
    }
}

private fun processingSteps(tool: MultiVideoTool): List<Pair<String, String>> = when (tool) {
    MultiVideoTool.SPLITTER -> listOf(
        AppStrings.t("ဗီဒီယို ပြင်ဆင်မယ်", "Preparing video") to
            AppStrings.t("ဗီဒီယိုကို စစ်ပြီး ပြင်ဆင်နေပါတယ်", "Checking and preparing the video"),
        AppStrings.t("အပိုင်းတွေ ခွဲမယ်", "Splitting into parts") to
            AppStrings.t("ရွေးထားတဲ့ ကြာချိန်အတိုင်း ခွဲနေပါတယ်", "Cutting at the chosen length"),
        AppStrings.t("ဗီဒီယို ထုတ်မယ်", "Rendering parts") to
            AppStrings.t("အပိုင်းတစ်ခုချင်းကို ဖိုင် ထုတ်နေပါတယ်", "Writing each part as a video file"),
        AppStrings.t("ပြီးပါပြီ", "Done") to
            AppStrings.t("အပိုင်းတွေ အသင့်ဖြစ်ပါမယ်", "Your parts will be ready"),
    )
    MultiVideoTool.LONG_TO_SHORT -> listOf(
        AppStrings.t("ဗီဒီယို ပြင်ဆင်မယ်", "Preparing video") to
            AppStrings.t("ဗီဒီယိုကို စစ်ပြီး ပြင်ဆင်နေပါတယ်", "Checking and preparing the video"),
        AppStrings.t("အကောင်းဆုံး အပိုင်း ရွေးမယ်", "Picking the best moments") to
            AppStrings.t(
                "အသံကို နားထောင်ပြီး clip အပိုင်းတွေ ရွေးနေပါတယ်",
                "Listening and choosing the clip moments",
            ),
        AppStrings.t("စာတန်းထိုး ထည့်မယ်", "Adding subtitles") to
            AppStrings.t(
                "မြန်မာ စာတန်းထိုးကို ဗီဒီယိုထဲ ထည့်နေပါတယ်",
                "Burning Myanmar subtitles into the clips",
            ),
        AppStrings.t("ပြီးပါပြီ", "Done") to
            AppStrings.t("Clip တွေ အသင့်ဖြစ်ပါမယ်", "Your clips will be ready"),
    )
}

/** Index into [processingSteps] for a backend stage; -1 when unknown. */
private fun stepIndexForStage(stage: String?): Int = when (stage?.uppercase()) {
    "VALIDATING", "PREPARING", "DOWNLOADING", "QUEUED" -> 0
    "SPLITTING", "CUTTING", "ANALYZING", "ANALYSING", "TRANSCRIBING",
    "LISTENING", "SELECTING", "PICKING" -> 1
    "RENDERING", "BURNING", "SUBTITLES", "WRITING", "ENCODING", "BLURRING" -> 2
    "FINALIZING" -> 3
    else -> -1
}

/**
 * Processing step shared by Splitter and Long to Short. Leaving while
 * processing auto-cancels the job (credits refunded server-side),
 * same as the other tools.
 */
@Composable
fun MultiVideoProcessingScreen(
    tool: MultiVideoTool,
    viewModel: MultiVideoFlowViewModel,
    onDone: () -> Unit,
    onBack: () -> Unit,
    onOpenPlans: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    // Running = a job is (or is about to be) processing: not cancelled,
    // no error, not finished. Drives the foreground service and the
    // warn-first back guard below.
    val isRunning = !state.isCancelled && state.processingError == null && !state.isFinished
    val leaveProcessing = rememberProcessingLeaveHandler(isRunning = isRunning) {
        if (isRunning) {
            viewModel.cancel()
        }
        onBack()
    }
    BackHandler(onBack = leaveProcessing)

    // Foreground service: keeps processing alive backgrounded/screen-off
    // and shows the stage in a notification; stops on complete/fail/cancel.
    ProcessingServiceEffect(
        isRunning = isRunning,
        title = AppStrings.t("AI လုပ်ဆောင်မှု", "AI Processing"),
        message = processingMessage(tool, state),
        progressPercent = state.uploadProgressPercent,
    )

    var dotCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(450L)
            dotCount = (dotCount + 1) % 4
        }
    }

    LaunchedEffect(Unit) { viewModel.start() }

    LaunchedEffect(state.isFinished) {
        if (state.isFinished) {
            ProcessingServiceController.stop(context)
            onDone()
        }
    }

    val steps = processingSteps(tool)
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
                            onClick = viewModel::start,
                        )
                    }
                    OutlineButton(
                        text = AppStrings.t("နောက်ပြန်သွားမယ်", "Go back"),
                        onClick = onBack,
                    )
                }
                state.isCancelled -> {
                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = when (tool) {
                            MultiVideoTool.SPLITTER -> AppStrings.t(
                                "ခွဲတာ ရပ်လိုက်ပါပြီ။",
                                "Splitting cancelled.",
                            )
                            MultiVideoTool.LONG_TO_SHORT -> AppStrings.t(
                                "Clip လုပ်တာ ရပ်လိုက်ပါပြီ။",
                                "Clip making cancelled.",
                            )
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MutedText,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = AppStrings.t(
                            "ဒီအလုပ်အတွက် credits ကို ပြန်အမ်းပေးပါမယ်။",
                            "Credits for this job will be refunded.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                        textAlign = TextAlign.Center,
                    )
                    GradientButton(
                        text = AppStrings.t("နောက်ပြန်သွားမယ်", "Go back"),
                        onClick = onBack,
                    )
                }
                else -> {
                    StatusChip(text = AppStrings.t("လုပ်ဆောင်နေပါတယ်", "Processing"))
                    GradientRing(size = 200.dp)
                    Text(
                        text = when (tool) {
                            MultiVideoTool.SPLITTER -> AppStrings.t(
                                "ဗီဒီယို ခွဲနေပါတယ်",
                                "Splitting Your Video",
                            )
                            MultiVideoTool.LONG_TO_SHORT -> AppStrings.t(
                                "Clip တွေ လုပ်နေပါတယ်",
                                "Making Your Clips",
                            )
                        } + ".".repeat(dotCount),
                        style = MaterialTheme.typography.headlineSmall,
                        color = AppText,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = processingMessage(tool, state),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                        textAlign = TextAlign.Center,
                    )
                    // Real upload progress only, while bytes are sent.
                    val uploadPercent = state.uploadProgressPercent
                    val uploadFraction by animateFloatAsState(
                        targetValue = (uploadPercent ?: 0) / 100f,
                        animationSpec = tween(durationMillis = 300),
                        label = "uploadProgress",
                    )
                    if (uploadPercent != null) {
                        ProgressBar(fraction = uploadFraction)
                    } else {
                        // Server-reported progress, only when it sent one.
                        val serverProgress = job?.progress
                        if (serverProgress != null && job?.isRunning == true) {
                            ProgressBar(fraction = serverProgress / 100f)
                            Text(
                                text = "$serverProgress%",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedText,
                            )
                        }
                    }
                    val currentIndex = when {
                        uploadPercent != null || job == null -> 0
                        job.status == JobStatus.COMPLETED -> steps.size
                        job.status == JobStatus.QUEUED -> 0
                        else -> stepIndexForStage(job.stage)
                    }
                    ProcessingChecklist(steps = steps, currentIndex = currentIndex)
                    Text(
                        text = AppStrings.t(
                            "မိနစ် အနည်းငယ် ကြာနိုင်ပါတယ်...",
                            "This may take a few minutes...",
                        ),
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
                        onClick = viewModel::cancel,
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

@Composable
private fun ProgressBar(fraction: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(50))
            .background(NavyCard),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(10.dp)
                .clip(RoundedCornerShape(50))
                .background(AppGradient),
        )
    }
}

private fun formatUploadMegabytes(bytes: Long): String =
    "%.1f".format(Locale.US, bytes / (1024.0 * 1024.0))

/** Single-language description of what is really happening now. */
private fun processingMessage(
    tool: MultiVideoTool,
    state: MultiVideoFlowUiState,
): String {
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
        AppStrings.t("လင့်ခ်ကို server သို့ ပို့နေပါတယ်…", "Sending your link to the server…")
    } else {
        AppStrings.t("ဗီဒီယို တင်နေပါတယ်…", "Uploading your video…")
    }
    return when (job.status) {
        JobStatus.QUEUED -> AppStrings.t("အလှည့်စောင့်နေပါတယ်…", "Waiting in queue…")
        JobStatus.COMPLETED -> AppStrings.t(
            "ဗီဒီယိုတွေ ဒေါင်းလုဒ်လုပ်နေပါတယ်…",
            "Downloading your videos…",
        )
        JobStatus.PROCESSING -> when (job.stage?.uppercase()) {
            "VALIDATING" -> AppStrings.t("ဗီဒီယိုကို စစ်ဆေးနေပါတယ်…", "Checking your video…")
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
            "SPLITTING", "CUTTING" -> AppStrings.t(
                "အပိုင်းတွေ ခွဲနေပါတယ်…",
                "Splitting into parts…",
            )
            "ANALYZING", "ANALYSING", "TRANSCRIBING", "LISTENING",
            "SELECTING", "PICKING" -> AppStrings.t(
                "အကောင်းဆုံး အပိုင်းတွေ ရွေးနေပါတယ်…",
                "Picking the best moments…",
            )
            "RENDERING", "ENCODING" -> when (tool) {
                MultiVideoTool.SPLITTER -> AppStrings.t(
                    "အပိုင်း ဗီဒီယိုတွေ ထုတ်နေပါတယ်…",
                    "Rendering the parts…",
                )
                MultiVideoTool.LONG_TO_SHORT -> AppStrings.t(
                    "Clip ဗီဒီယိုတွေ ထုတ်နေပါတယ်…",
                    "Rendering the clips…",
                )
            }
            "BURNING", "SUBTITLES", "WRITING" -> AppStrings.t(
                "မြန်မာ စာတန်းထိုး ထည့်နေပါတယ်…",
                "Adding Myanmar subtitles…",
            )
            "FINALIZING" -> AppStrings.t("အဆုံးသတ် ပြင်ဆင်နေပါတယ်…", "Finishing up…")
            else -> AppStrings.t("လုပ်ဆောင်နေပါတယ်…", "Processing…")
        }
        else -> AppStrings.t("လုပ်ဆောင်နေပါတယ်…", "Processing…")
    }
}

/**
 * Result step shared by Splitter and Long to Short: every part/clip
 * the server reported, with title and duration. Tap to play in the
 * fullscreen player; each item can be saved to the gallery and
 * shared. Missing downloads and empty results are shown honestly.
 */
@Composable
fun MultiVideoResultScreen(
    tool: MultiVideoTool,
    viewModel: MultiVideoFlowViewModel,
    onCreateAnother: () -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val job = state.job
    val items = job?.items.orEmpty()

    var playingIndex by remember { mutableStateOf<Int?>(null) }
    val playingPath = playingIndex?.let { state.itemPaths[it] }
    val player = remember(playingPath) {
        playingPath?.let { path ->
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
                repeatMode = ExoPlayer.REPEAT_MODE_OFF
                prepare()
                playWhenReady = true
            }
        }
    }
    DisposableEffect(player) {
        onDispose { player?.release() }
    }
    if (player != null) {
        FullscreenVideoDialog(player = player) { playingIndex = null }
    }

    AppScaffold(title = multiVideoTitle(tool), onBack = onBack) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(AppGradientDiagonal),
                ) {
                    AppIcon(symbol = "✓", size = 24.dp, tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (tool) {
                            MultiVideoTool.SPLITTER -> AppStrings.t(
                                "ခွဲတာ ရပါပြီ",
                                "Parts ready",
                            )
                            MultiVideoTool.LONG_TO_SHORT -> AppStrings.t(
                                "Clip တွေ ရပါပြီ",
                                "Clips ready",
                            )
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = AppText,
                    )
                    Text(
                        text = when (tool) {
                            MultiVideoTool.SPLITTER -> AppStrings.t(
                                "အပိုင်း ${items.size} ပိုင်း",
                                "${items.size} parts",
                            )
                            MultiVideoTool.LONG_TO_SHORT -> AppStrings.t(
                                "Clip ${items.size} ခု",
                                "${items.size} clips",
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                job?.creditCost?.let { cost ->
                    StatusChip(text = "$cost credits")
                }
            }

            if (state.isDownloadingFiles) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(color = AppText)
                    Text(
                        text = AppStrings.t(
                            "ဗီဒီယိုတွေ ဒေါင်းလုဒ်လုပ်နေပါတယ်…",
                            "Downloading your videos…",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                    )
                }
            }

            state.downloadError?.let { message ->
                DarkCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = AppStrings.errorText(message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        OutlineButton(
                            text = AppStrings.t(
                                "ဒေါင်းလုဒ် ပြန်ကြိုးစားမယ်",
                                "Retry download",
                            ),
                            onClick = viewModel::retryDownloads,
                        )
                    }
                }
            }

            state.exportMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppText,
                )
            }
            state.exportError?.let { message ->
                Text(
                    text = AppStrings.errorText(message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (items.isEmpty() && !state.isDownloadingFiles) {
                DarkCard {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    ) {
                        AppIcon(
                            symbol = tool.id,
                            size = 40.dp,
                            tint = MutedText,
                        )
                        Text(
                            text = when (tool) {
                                MultiVideoTool.SPLITTER -> AppStrings.t(
                                    "အပိုင်း တစ်ပိုင်းမှ မရပါ။",
                                    "No parts were returned.",
                                )
                                MultiVideoTool.LONG_TO_SHORT -> AppStrings.t(
                                    "Clip တစ်ခုမှ မရပါ။",
                                    "No clips were returned.",
                                )
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MutedText,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            items.forEachIndexed { position, item ->
                val path = state.itemPaths[item.index]
                val title = item.title?.takeIf { it.isNotBlank() } ?: when (tool) {
                    MultiVideoTool.SPLITTER -> AppStrings.t(
                        "အပိုင်း ${position + 1}",
                        "Part ${position + 1}",
                    )
                    MultiVideoTool.LONG_TO_SHORT -> AppStrings.t(
                        "Clip ${position + 1}",
                        "Clip ${position + 1}",
                    )
                }
                DarkCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(AppGradientDiagonal)
                                    .then(
                                        if (path != null) {
                                            Modifier.clickable {
                                                playingIndex = item.index
                                            }
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                AppIcon(
                                    symbol = "▶",
                                    size = 26.dp,
                                    tint = Color.White,
                                )
                            }
                            Column(
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = AppText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.durationSeconds?.let { seconds ->
                                        AppStrings.t(
                                            "ကြာချိန် ${formatClock(seconds.toLong())}",
                                            "Length ${formatClock(seconds.toLong())}",
                                        )
                                    } ?: AppStrings.t(
                                        "ကြာချိန် မသိပါ",
                                        "Length unknown",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedText,
                                )
                                if (path == null && !state.isDownloadingFiles) {
                                    Text(
                                        text = AppStrings.t(
                                            "ဒီဖိုင်ကို မဒေါင်းရသေးပါ",
                                            "Not downloaded yet",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            VideoThumb(size = 44.dp)
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            ActionTile(
                                symbol = "▶",
                                label = AppStrings.t("ကြည့်မယ်", "Play"),
                                onClick = { playingIndex = item.index },
                                enabled = path != null,
                                modifier = Modifier.weight(1f),
                            )
                            ActionTile(
                                symbol = "⬇",
                                label = if (state.savingIndex == item.index) {
                                    AppStrings.t("သိမ်းနေပါတယ်…", "Saving…")
                                } else {
                                    AppStrings.t("ဒေါင်းလုဒ်", "Download")
                                },
                                onClick = { viewModel.saveItemToGallery(item.index) },
                                enabled = path != null && state.savingIndex == null,
                                modifier = Modifier.weight(1f),
                            )
                            ActionTile(
                                symbol = "↗",
                                label = AppStrings.t("မျှဝေမယ်", "Share"),
                                onClick = {
                                    if (path != null) {
                                        runCatching {
                                            shareFile(
                                                context,
                                                File(path),
                                                "video/mp4",
                                                title,
                                            )
                                        }
                                    }
                                },
                                enabled = path != null,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            OutlineButton(
                text = AppStrings.t("နောက်တစ်ခု လုပ်မယ်", "Create another"),
                onClick = onCreateAnother,
            )
            GradientButton(
                text = AppStrings.t("ပြီးပါပြီ", "Done"),
                onClick = onDone,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}
