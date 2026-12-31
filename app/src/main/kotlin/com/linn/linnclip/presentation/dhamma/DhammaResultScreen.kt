package com.linn.linnclip.presentation.dhamma

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.linn.linnclip.domain.model.DhammaAspect
import com.linn.linnclip.domain.model.DhammaBackground
import com.linn.linnclip.presentation.common.ActionTile
import com.linn.linnclip.presentation.common.AppIcon
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.OutlineButton
import com.linn.linnclip.presentation.common.StatusChip
import com.linn.linnclip.presentation.common.shareFile
import com.linn.linnclip.presentation.theme.AppGradientDiagonal
import com.linn.linnclip.presentation.theme.AppText
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.NavyCard
import com.linn.linnclip.presentation.theme.NavyOutline
import java.io.File

/**
 * Result of a finished Dhamma Studio job: the rendered video played
 * in-app (preview), downloadable to the gallery and shareable. The
 * finished video is also saved to the Library by the ViewModel.
 * Everything shown came from the server job or the submitted choices.
 */
@Composable
fun DhammaResultScreen(
    viewModel: DhammaFlowViewModel,
    onCreateAnother: () -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val job = state.job
    val path = state.videoPath
    val submitted = state.submittedSettings ?: state.settings
    val title = job?.title?.takeIf { it.isNotBlank() }
        ?: submitted.title.trim().takeIf { it.isNotBlank() }
        ?: AppStrings.t("တရားတော် ဗီဒီယို", "Dhamma video")
    val aspect = DhammaAspect.fromCode(job?.aspect ?: submitted.aspect.code)
    val background = DhammaBackground.fromCode(job?.background ?: submitted.background.code)
    val pitch = job?.pitchSemitones ?: submitted.pitchSemitones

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

    AppScaffold(
        title = AppStrings.t("တရားတော် Studio", "Dhamma Studio"),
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
                        text = AppStrings.t("တရားတော် ဗီဒီယို ရပါပြီ", "Your Dhamma video is ready"),
                        style = MaterialTheme.typography.titleMedium,
                        color = AppText,
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                job?.creditCost?.let { cost ->
                    StatusChip(text = "$cost credits")
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusChip(text = dhammaBackgroundLabel(background))
                StatusChip(text = aspect.code)
                StatusChip(
                    text = when {
                        pitch > 0 -> "+$pitch"
                        else -> "$pitch"
                    },
                )
                if (job?.subtitles ?: submitted.subtitles) {
                    StatusChip(text = AppStrings.t("စာတန်းထိုးပါ", "Subtitles"))
                }
            }

            if (path != null) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = true
                            this.player = player
                        }
                    },
                    update = { view -> view.player = player },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (aspect == DhammaAspect.VERTICAL) 460.dp else 230.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(NavyCard)
                        .border(1.dp, NavyOutline, RoundedCornerShape(20.dp)),
                )
                Text(
                    text = AppStrings.t(
                        "Library ထဲ သိမ်းပြီးပါပြီ။ အချိန်မရွေး ပြန်ကြည့်နိုင်ပါတယ်။",
                        "Saved to your Library. Watch it again any time.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            } else if (!state.isDownloadingFiles && state.downloadError == null) {
                Text(
                    text = AppStrings.t("ဗီဒီယို မရသေးပါ။", "No Dhamma video yet."),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MutedText,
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
                            "တရားတော် ဗီဒီယို ဒေါင်းလုဒ်လုပ်နေပါတယ်…",
                            "Downloading Dhamma video…",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                    )
                }
            }

            state.downloadError?.let { message ->
                Text(text = AppStrings.errorText(message), color = MaterialTheme.colorScheme.error)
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
                            runCatching {
                                shareFile(
                                    context = context,
                                    file = File(path),
                                    mimeType = "video/mp4",
                                    title = title,
                                )
                            }
                        }
                    },
                    enabled = path != null,
                    modifier = Modifier.weight(1f),
                )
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
