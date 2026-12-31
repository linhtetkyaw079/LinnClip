package com.linn.linnclip.presentation.voiceover

import com.linn.linnclip.domain.model.VoiceOption
import com.linn.linnclip.presentation.common.AppIcon

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.linn.linnclip.presentation.common.ActionTile
import com.linn.linnclip.presentation.common.formatClock
import com.linn.linnclip.presentation.common.WaveformBars
import com.linn.linnclip.presentation.common.DarkCard
import com.linn.linnclip.presentation.common.EditScriptDialog
import com.linn.linnclip.presentation.common.FullscreenVideoDialog
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.LocalRenderNote
import com.linn.linnclip.presentation.common.OutlineButton
import com.linn.linnclip.presentation.common.SectionTitle
import com.linn.linnclip.presentation.common.StatusChip
import com.linn.linnclip.presentation.common.shareFile
import com.linn.linnclip.presentation.common.shareText
import com.linn.linnclip.presentation.theme.AppGradientDiagonal
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.NavyCard
import com.linn.linnclip.presentation.theme.NavyOutline
import com.linn.linnclip.presentation.theme.AppText
import java.io.File

/**
 * Result of a finished voiceover job: the video with the AI voice
 * mixed in (played in-app, downloadable, shareable) and the script
 * that was actually spoken. Everything shown came from the server job.
 */
@Composable
fun VoiceoverResultScreen(
    viewModel: VoiceoverFlowViewModel,
    onCreateAnother: () -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val job = state.job
    val path = state.videoPath
    val script = state.resultScript
    var copied by remember { mutableStateOf(false) }
    var showFullscreen by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }

    // Close the edit dialog once a re-render finishes successfully
    // (script cleared, no error). Load/submit failures keep it open.
    LaunchedEffect(state.editScript, state.isRerendering, state.isEditLoading) {
        if (showEdit && state.editScript == null && state.editError == null &&
            !state.isRerendering && !state.isEditLoading
        ) {
            showEdit = false
        }
    }
    if (showEdit) {
        EditScriptDialog(
            script = state.editScript,
            isLoading = state.isEditLoading,
            error = state.editError?.let { AppStrings.errorText(it) },
            isSubmitting = state.isRerendering,
            onDismiss = {
                showEdit = false
                viewModel.dismissEditScript()
            },
            onSubmit = viewModel::submitRerender,
            showSummaryAndKeyPoints = false,
        )
    }

    val player = remember(path) {
        path?.let { videoPath ->
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(File(videoPath))))
                repeatMode = ExoPlayer.REPEAT_MODE_OFF
                prepare()
                playWhenReady = true
            }
        }
    }
    DisposableEffect(player) {
        onDispose { player?.release() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        player?.pause()
    }

    if (showFullscreen) {
        FullscreenVideoDialog(player = player) { showFullscreen = false }
    }

    var playProgress by remember(path) { mutableStateOf(0f) }
    var playPositionMs by remember(path) { mutableStateOf(0L) }
    var playDurationMs by remember(path) { mutableStateOf(0L) }
    LaunchedEffect(player) {
        while (player != null) {
            val duration = player.duration
            if (duration > 0) {
                playDurationMs = duration
                playPositionMs = player.currentPosition
                playProgress = (player.currentPosition.toFloat() / duration)
                    .coerceIn(0f, 1f)
            }
            kotlinx.coroutines.delay(500L)
        }
    }

    AppScaffold(
        title = AppStrings.t("အသံထည့်", "AI Voiceover"),
        onBack = onBack,
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(AppGradientDiagonal),
                ) {
                    AppIcon(symbol = "✓", size = 24.dp, tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = AppStrings.t("အသံ ရပါပြီ!", "Your voiceover is ready!"),
                        style = MaterialTheme.typography.titleMedium,
                        color = AppText,
                    )
                    Text(
                        text = AppStrings.t("AI အသံ ထည့်ထားတဲ့ ဗီဒီယို", "AI voiceover video"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                    )
                }
                StatusChip(text = "AI")
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusChip(
                    text = when (job?.language?.lowercase()) {
                        "my" -> AppStrings.t("မြန်မာ", "Myanmar")
                        "en" -> AppStrings.t("အင်္ဂလိပ်", "English")
                        "th" -> AppStrings.t("ထိုင်း", "Thai")
                        "ja" -> AppStrings.t("ဂျပန်", "Japanese")
                        else -> state.settings.language.label
                    },
                )
                val voiceId = job?.voice?.takeIf { it.isNotBlank() }
                    ?: state.settings.voice
                StatusChip(
                    text = if (voiceId == VoiceOption.CLONE_ID) {
                        VoiceOption.clone.label
                    } else {
                        state.voices.firstOrNull { it.id == voiceId }?.label
                            ?: voiceId
                    },
                )
                if (state.isDemo) {
                    StatusChip(text = "DEMO")
                }
            }

            if (state.isDemo) {
                Text(
                    text = AppStrings.t(
                        "ဒီအသံကို server ပေါ်က demo AI နဲ့ လုပ်ထားတာမို့ " +
                            "အသံက စာသားနဲ့ မကိုက်နိုင်ပါ။",
                        "This voiceover was made with demo AI on the server, " +
                            "so the voice may not match the script.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            }

            if (path != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(NavyCard)
                        .border(1.dp, NavyOutline, RoundedCornerShape(20.dp)),
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = true
                                this.player = player
                            }
                        },
                        update = { view -> view.player = player },
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable { showFullscreen = true },
                    ) {
                        AppIcon(symbol = "⛶", size = 24.dp, tint = Color.White)
                    }
                }
            } else if (!state.isDownloadingFiles && state.downloadError == null) {
                Text(
                    text = AppStrings.t("ဗီဒီယို မရသေးပါ။", "No voiceover video yet."),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MutedText,
                )
            }

            if (path != null) {
                DarkCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            AppIcon(symbol = "🎙", size = 24.dp, tint = BrandLavender)
                            Text(
                                text = formatClock(playPositionMs / 1000) + " / " +
                                    formatClock(playDurationMs / 1000),
                                style = MaterialTheme.typography.labelLarge,
                                color = AppText,
                                modifier = Modifier.weight(1f),
                            )
                            StatusChip(
                                text = when (job?.language?.lowercase()) {
                                    "my" -> AppStrings.t("မြန်မာ", "Myanmar")
                                    "en" -> AppStrings.t("အင်္ဂလိပ်", "English")
                                    "th" -> AppStrings.t("ထိုင်း", "Thai")
                                    "ja" -> AppStrings.t("ဂျပန်", "Japanese")
                                    else -> state.settings.language.label
                                },
                            )
                        }
                        WaveformBars(
                            progress = playProgress,
                            barCount = 44,
                            height = 56.dp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            LocalRenderNote(outcome = state.localOutcome)

            if (job?.blurOriginalSubtitles == true) {
                val blurNote = job.blurNote?.takeIf { it.isNotBlank() }
                when {
                    blurNote != null -> Text(
                        text = AppStrings.t(
                            "မူရင်း စာတန်းထိုး မှုန်အောင်လုပ်ခြင်း: $blurNote",
                            "Original subtitle blur: $blurNote",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                    )
                    // Server blur only describes this video when it is
                    // the server render; a phone-rendered video is
                    // covered by the honest local note above.
                    job.blurApplied == true &&
                        state.localOutcome?.renderedLocally != true -> Text(
                        text = AppStrings.t(
                            "မူရင်း စာတန်းထိုးအဟောင်းကို မှုန်အောင် လုပ်ထားပါတယ်။",
                            "The original subtitles were blurred.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                    )
                    else -> Unit
                }
            }

            if (path != null) {
                OutlineButton(
                    text = if (state.isRerendering) {
                        AppStrings.t(
                            "ပြင်ထားတဲ့ အတိုင်း ပြန်လုပ်နေပါတယ်…",
                            "Re-rendering with your edits…",
                        )
                    } else {
                        AppStrings.t(
                            "စာသား ပြင်ပြီး ပြန်လုပ်မယ်",
                            "Edit text & re-render",
                        )
                    },
                    onClick = {
                        if (!state.isRerendering) {
                            showEdit = true
                            viewModel.loadEditScript()
                        }
                    },
                )
            }

            if (state.isDownloadingFiles) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(color = AppText)
                    Text(
                        text = AppStrings.t(
                            "ဗီဒီယို ဒေါင်းလုဒ်လုပ်နေပါတယ်…",
                            "Downloading voiceover video…",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                    )
                }
            }

            state.downloadError?.let { message ->
                Text(
                    text = AppStrings.errorText(message),
                    color = MaterialTheme.colorScheme.error,
                )
                OutlineButton(
                    text = AppStrings.t("↻ ပြန်ဒေါင်းမယ်", "↻ Retry download"),
                    onClick = viewModel::retryDownloads,
                )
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

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ActionTile(
                    symbol = "⬇",
                    label = AppStrings.t("ဒေါင်းလုဒ်", "Download"),
                    onClick = viewModel::saveVideoToGallery,
                    enabled = path != null,
                    modifier = Modifier.weight(1f),
                )
                ActionTile(
                    symbol = "↗",
                    label = AppStrings.t("မျှဝေ", "Share"),
                    onClick = {
                        if (path != null) {
                            shareFile(
                                context = context,
                                file = File(path),
                                mimeType = "video/mp4",
                                title = AppStrings.t(
                                    "အသံထည့်ဗီဒီယို မျှဝေမယ်",
                                    "Share voiceover video",
                                ),
                            )
                        }
                    },
                    enabled = path != null,
                    modifier = Modifier.weight(1f),
                )
                ActionTile(
                    symbol = "⧉",
                    label = if (copied) {
                        AppStrings.t("ကူးပြီးပါပြီ", "Copied")
                    } else {
                        AppStrings.t("စာသား ကူးမယ်", "Copy Script")
                    },
                    onClick = {
                        if (script.isNotBlank()) {
                            copyToClipboard(context, script)
                            copied = true
                        }
                    },
                    enabled = script.isNotBlank(),
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SectionTitle(
                    AppStrings.t("အသုံးပြုတဲ့ စာသား", "Script used"),
                    modifier = Modifier.weight(1f),
                )
                if (script.isNotBlank()) {
                    Text(
                        text = AppStrings.t(
                            "စကားလုံး " +
                                script.trim().split(Regex("\\s+")).size,
                            script.trim().split(Regex("\\s+")).size
                                .toString() + " words",
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MutedText,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                    Text(
                        text = if (copied) {
                            AppStrings.t("ကူးပြီးပါပြီ", "Copied")
                        } else {
                            AppStrings.t("ကူးမယ်", "Copy")
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = BrandLavender,
                        modifier = Modifier
                            .clickable {
                                copyToClipboard(context, script)
                                copied = true
                            }
                            .padding(4.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NavyCard)
                    .border(1.dp, NavyOutline, RoundedCornerShape(18.dp))
                    .padding(16.dp),
            ) {
                Text(
                    text = script.ifBlank {
                        AppStrings.t(
                            "Server က စာသား ပြန်မပို့ပါ။",
                            "No script text was returned for this video.",
                        )
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (script.isBlank()) MutedText else AppText,
                )
            }

            if (script.isNotBlank()) {
                Text(
                    text = AppStrings.t("↗ စာသား မျှဝေမယ်", "↗ Share script"),
                    style = MaterialTheme.typography.labelLarge,
                    color = BrandLavender,
                    modifier = Modifier
                        .clickable {
                            shareText(
                                context,
                                AppStrings.t(
                                    "LinnClip အသံထည့် စာသား",
                                    "LinnClip voiceover script",
                                ),
                                script,
                            )
                        }
                        .padding(vertical = 4.dp),
                )
            }

            if (path != null) {
                OutlineButton(
                    text = if (state.savedClip == null) {
                        AppStrings.t("Library ထဲ သိမ်းမယ်", "Save to Library")
                    } else {
                        AppStrings.t("Library ထဲ သိမ်းပြီး", "Saved to Library")
                    },
                    onClick = viewModel::saveToLibrary,
                )
            }
            state.saveError?.let { message ->
                Text(
                    text = AppStrings.errorText(message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            GradientButton(
                text = AppStrings.t("နောက်တစ်ခု ထပ်လုပ်မယ်", "Create another"),
                onClick = onCreateAnother,
            )
            OutlineButton(
                text = AppStrings.t("ပြီးပါပြီ", "Done"),
                onClick = onDone,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard?.setPrimaryClip(
        ClipData.newPlainText(
            AppStrings.t("LinnClip အသံထည့် စာသား", "LinnClip voiceover script"),
            text,
        ),
    )
}
