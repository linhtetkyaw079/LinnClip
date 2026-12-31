package com.linn.linnclip.presentation.clip

import com.linn.linnclip.presentation.common.AppIcon

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.linn.linnclip.presentation.common.ActionTile
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.DarkCard
import com.linn.linnclip.presentation.common.EditScriptDialog
import com.linn.linnclip.presentation.common.FullscreenVideoDialog
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.IconChip
import com.linn.linnclip.presentation.common.LocalRenderNote
import com.linn.linnclip.presentation.common.OutlineButton
import com.linn.linnclip.presentation.common.StatusChip
import com.linn.linnclip.presentation.common.formatClock
import com.linn.linnclip.presentation.common.formatMegabytes
import com.linn.linnclip.presentation.common.copyText
import com.linn.linnclip.presentation.common.keyPointsShareText
import com.linn.linnclip.presentation.common.shareText
import com.linn.linnclip.presentation.common.transcriptShareText
import com.linn.linnclip.presentation.common.shareVideoFile
import com.linn.linnclip.domain.model.LinnClipLength
import com.linn.linnclip.presentation.theme.AppGradient
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.GlassBorderBrush
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.NavyCard
import com.linn.linnclip.presentation.theme.NavyOutline
import com.linn.linnclip.presentation.theme.RecapGradient
import com.linn.linnclip.presentation.theme.SuccessGreen
import com.linn.linnclip.presentation.theme.AppText
import java.io.File

/**
 * Plays the downloaded clip video and offers Download, Share, Transcript
 * and Save to Library. [onCreateAnother] should return to the create
 * step; until navigation wires it, the button falls back to [onBack].
 */
@Composable
fun ClipPreviewScreen(
    viewModel: LinnClipFlowViewModel,
    onBack: () -> Unit,
    onCreateAnother: (() -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val path = state.downloadedVideoPath
    val title = state.job?.title?.ifBlank { null }
        ?: state.video?.displayName
        ?: "Recap"
    var transcriptExpanded by rememberSaveable { mutableStateOf(false) }
    var keyPointsCopied by remember { mutableStateOf(false) }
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

    AppScaffold(title = "LinnClip", onBack = onBack) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = AppStrings.t("ဗီဒီယို အစမ်းကြည့်မယ်", "Video Preview"),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = AppText,
                )
                Text(
                    text = AppStrings.t(
                        "Recap အဆင်သင့်ဖြစ်ပြီ၊ ကြည့်ပြီး မျှဝေနိုင်ပါပြီ",
                        "Your recap is ready to review & share",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(AppGradient),
                )
            }

            if (path == null) {
                DarkCard {
                    Text(
                        text = AppStrings.t(
                            "Recap ဗီဒီယို မရှိသေးပါ။ နောက်ပြန်သွားပြီး အရင် လုပ်ပါ။",
                            "No recap video yet. Go back and generate it first.",
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MutedText,
                    )
                }
                return@Column
            }

            // Player card with an honest AI Recap / DEMO badge overlay.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(NavyCard)
                    .border(1.dp, GlassBorderBrush, RoundedCornerShape(22.dp)),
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
                Box(modifier = Modifier.align(Alignment.TopStart).padding(12.dp)) {
                    StatusChip(text = if (state.isDemo) "AI Recap (DEMO)" else "AI Recap")
                }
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

            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = AppText,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip(
                    text = when (state.settings.length) {
                        LinnClipLength.SHORT -> AppStrings.t("တို", "Short")
                        LinnClipLength.MEDIUM -> AppStrings.t("အလတ်", "Medium")
                        LinnClipLength.LONG -> AppStrings.t("ရှည်", "Long")
                    },
                )
                StatusChip(
                    text = AppStrings.t(
                        "${state.settings.language.label} အသံ",
                        "${state.settings.language.label} Voice",
                    ),
                )
                StatusChip(
                    text = if (state.settings.subtitles) {
                        AppStrings.t("စာတန်းထိုး ပါ", "Subtitles on")
                    } else {
                        AppStrings.t("စာတန်းထိုး မပါ", "No subtitles")
                    },
                )
            }
            val fileSize = remember(path) {
                runCatching { File(path).length() }.getOrDefault(0L)
            }
            if (fileSize > 0L) {
                Text(
                    text = AppStrings.t(
                        "ဖိုင်အရွယ် ${formatMegabytes(fileSize)}",
                        "File size ${formatMegabytes(fileSize)}",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            }

            if (state.isDemo) {
                Text(
                    text = AppStrings.t(
                        "ဒီ Recap ကို server မှာ demo AI နဲ့ လုပ်ထားလို့ " +
                            "အသံက ဗီဒီယိုနဲ့ မကိုက်နိုင်ပါ။",
                        "This recap was made with demo AI on the server, " +
                            "so the narration may not match the video.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            }

            LocalRenderNote(outcome = state.localOutcome)

            state.blurNote?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    text = AppStrings.t(
                        "မူရင်း စာတန်းထိုး မှုန်အောင်လုပ်ခြင်း: $note",
                        "Original subtitle blur: $note",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            }

            state.originalAudioNote?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    text = AppStrings.t(
                        "မူရင်းအသံ: $note",
                        "Original audio: $note",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            }

            if (state.keyPoints.isNotEmpty()) {
                DarkCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            IconChip(symbol = "📌", brush = RecapGradient, size = 44.dp)
                            Column(
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = AppStrings.t("အဓိက အချက်များ", "Key Points"),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = AppText,
                                )
                                if (state.keyPointsSource == "script_fallback") {
                                    Text(
                                        text = AppStrings.t(
                                            "စာသားထဲကနေ အလိုအလျောက် ထုတ်ထားပါတယ်",
                                            "Automatically taken from the script text",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedText,
                                    )
                                }
                            }
                        }
                        state.keyPoints.forEachIndexed { index, point ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Text(
                                    text = "${index + 1}.",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = BrandLavender,
                                )
                                Text(
                                    text = point,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AppText,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            OutlineButton(
                                text = if (keyPointsCopied) {
                                    AppStrings.t("ကူးပြီးပါပြီ", "Copied")
                                } else {
                                    AppStrings.t("ကူးမယ်", "Copy")
                                },
                                onClick = {
                                    copyText(
                                        context,
                                        AppStrings.t("အဓိက အချက်များ", "Key Points"),
                                        keyPointsShareText(state.keyPoints),
                                    )
                                    keyPointsCopied = true
                                },
                                modifier = Modifier.weight(1f),
                            )
                            OutlineButton(
                                text = AppStrings.t("↗ မျှဝေမယ်", "↗ Share"),
                                onClick = {
                                    shareText(
                                        context,
                                        AppStrings.t(
                                            "အဓိက အချက်များ မျှဝေမယ်",
                                            "Share key points",
                                        ),
                                        keyPointsShareText(state.keyPoints),
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            if (state.savedClip != null) {
                SavedBanner()
            }

            state.saveError?.let { message ->
                Text(text = AppStrings.errorText(message), color = MaterialTheme.colorScheme.error)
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

            // Action pills: Download / Share / Transcript (all real).
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ActionTile(
                    symbol = "⬇",
                    label = AppStrings.t("ဒေါင်းလုဒ်", "Download"),
                    onClick = viewModel::saveVideoToGallery,
                    modifier = Modifier.weight(1f),
                )
                ActionTile(
                    symbol = "↗",
                    label = AppStrings.t("မျှဝေမယ်", "Share"),
                    onClick = { runCatching { shareVideoFile(context, File(path)) } },
                    modifier = Modifier.weight(1f),
                )
                ActionTile(
                    symbol = "📄",
                    label = AppStrings.t("စာသား", "Transcript"),
                    onClick = { transcriptExpanded = !transcriptExpanded },
                    enabled = state.transcript.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                )
            }

            OutlineButton(
                text = if (state.savedClip == null) {
                    AppStrings.t("Library ထဲ သိမ်းမယ်", "Save to Library")
                } else {
                    AppStrings.t("Library ထဲ သိမ်းပြီး", "Saved to Library")
                },
                onClick = viewModel::saveClip,
            )

            if (state.transcript.isNotEmpty()) {
                DarkCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            IconChip(symbol = "📄", brush = RecapGradient, size = 44.dp)
                            Column(
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = AppStrings.t("စာသား အစမ်းကြည့်မယ်", "Transcript Preview"),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = AppText,
                                )
                                Text(
                                    text = AppStrings.t(
                                        "${state.settings.language.label} စာသား",
                                        "${state.settings.language.label} transcript",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedText,
                                )
                            }
                            Text(
                                text = if (transcriptExpanded) {
                                    AppStrings.t("နည်းနည်း ပြမယ်", "Show less")
                                } else {
                                    AppStrings.t("အကုန် ကြည့်မယ် ›", "View All ›")
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = BrandLavender,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clickable {
                                        transcriptExpanded = !transcriptExpanded
                                    }
                                    .padding(6.dp),
                            )
                        }
                        val shown = if (transcriptExpanded) {
                            state.transcript
                        } else {
                            state.transcript.take(3)
                        }
                        shown.forEach { segment ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Text(
                                    text = formatClock(segment.startSeconds.toLong()),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(AppGradient)
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                                Text(
                                    text = segment.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MutedText,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Text(
                            text = AppStrings.t("↗ စာသား မျှဝေမယ်", "↗ Share transcript"),
                            style = MaterialTheme.typography.labelLarge,
                            color = BrandLavender,
                            modifier = Modifier
                                .clickable {
                                    val text = state.transcript
                                        .joinToString("\n") { it.text }
                                    shareText(
                                        context,
                                        title,
                                        transcriptShareText(state.keyPoints, text),
                                    )
                                }
                                .padding(vertical = 4.dp),
                        )
                    }
                }
            }

            GradientButton(
                text = AppStrings.t("နောက်တစ်ခု ဖန်တီးမယ် →", "Create Another →"),
                onClick = onCreateAnother ?: onBack,
            )
            Text(
                text = AppStrings.t("ပယ်ပြီး နောက်ပြန်သွားမယ်", "Discard & Go Back"),
                style = MaterialTheme.typography.labelLarge,
                color = MutedText,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onBack)
                    .padding(vertical = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Green success banner, shown once the clip is saved to the library. */
@Composable
private fun SavedBanner() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(NavyCard)
            .border(1.dp, NavyOutline, RoundedCornerShape(20.dp))
            .padding(20.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(SuccessGreen),
        ) {
            AppIcon(symbol = "✓", size = 24.dp, tint = Color.White)
        }
        Text(
            text = AppStrings.t("Recap ဖန်တီးပြီးပါပြီ!", "Recap Created Successfully!"),
            style = MaterialTheme.typography.titleMedium,
            color = AppText,
            textAlign = TextAlign.Center,
        )
        Text(
            text = AppStrings.t(
                "Library ထဲ သိမ်းပြီးပါပြီ။ အချိန်မရွေး ဒေါင်းလုဒ် လုပ်ပြီး မျှဝေနိုင်ပါတယ်။",
                "Saved to your library. Download or share it any time.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MutedText,
            textAlign = TextAlign.Center,
        )
    }
}
