package com.linn.linnclip.presentation.subtitles

import com.linn.linnclip.presentation.common.AppIcon

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linn.linnclip.domain.model.SubtitleLanguage
import com.linn.linnclip.presentation.common.ActionTile
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.LocalRenderNote
import com.linn.linnclip.presentation.common.OutlineButton
import com.linn.linnclip.presentation.common.SectionTitle
import com.linn.linnclip.presentation.common.StatusChip
import com.linn.linnclip.presentation.common.shareFile
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.AppGradientDiagonal
import com.linn.linnclip.presentation.theme.BrandPurple
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.NavyCard
import com.linn.linnclip.presentation.theme.NavyOutline
import com.linn.linnclip.presentation.theme.AppText
import java.io.File

/**
 * Result of a finished subtitles job: the transcript text, the .srt
 * file, and — when the user asked for it — the video with the
 * subtitles burned in. Everything shown came from the server job.
 */
@Composable
fun SubtitlesResultScreen(
    viewModel: SubtitlesFlowViewModel,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val job = state.job
    val transcript = job?.transcript.orEmpty()
    var copied by remember { mutableStateOf(false) }
    val subtitleLanguage = SubtitleLanguage.fromCode(job?.language)
    val languageLabel = if (subtitleLanguage == SubtitleLanguage.ORIGINAL) {
        AppStrings.t("မူရင်း", "Original")
    } else {
        subtitleLanguage.label
    }
    val srtLines = remember(state.srtPath) {
        state.srtPath?.let { path ->
            runCatching { parseSrtLines(File(path).readText()) }.getOrDefault(emptyList())
        } ?: emptyList()
    }

    AppScaffold(title = AppStrings.t("စာတန်းထိုး", "Subtitles"), onBack = onBack) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        text = AppStrings.t("စာတန်းထိုး ရပါပြီ", "Generated"),
                        style = MaterialTheme.typography.titleMedium,
                        color = AppText,
                    )
                    Text(
                        text = languageLabel +
                            if (srtLines.isNotEmpty()) {
                                AppStrings.t(
                                    " — ${srtLines.size} ကြောင်း",
                                    " — ${srtLines.size} lines",
                                )
                            } else {
                                ""
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                    )
                }
                StatusChip(text = languageLabel)
                if (state.isDemo) {
                    StatusChip(text = "DEMO")
                }
            }

            if (state.isDemo) {
                Text(
                    text = AppStrings.t(
                        "ဒီ စာတန်းထိုးကို server မှာ demo AI နဲ့ လုပ်ထားလို့ " +
                            "စာသားက ဗီဒီယိုနဲ့ မကိုက်နိုင်ပါ။",
                        "These subtitles were made with demo AI on the server, " +
                            "so the text may not match the video.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            }

            if (job?.translated == true) {
                Text(
                    text = AppStrings.t(
                        "ဘာသာပြန်ထားတဲ့ စာတန်းထိုးပါ။",
                        "These subtitles were translated from the spoken language.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SectionTitle(AppStrings.t("စာသား", "Transcript"), modifier = Modifier.weight(1f))
                if (transcript.isNotBlank()) {
                    Text(
                        text = if (copied) {
                            AppStrings.t("ကူးပြီး", "Copied")
                        } else {
                            AppStrings.t("ကူးမယ်", "Copy")
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = BrandLavender,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clickable {
                                copyToClipboard(context, transcript)
                                copied = true
                            }
                            .padding(4.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NavyCard)
                    .border(1.dp, NavyOutline, RoundedCornerShape(18.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                if (srtLines.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        srtLines.forEach { line ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(BrandPurple.copy(alpha = 0.25f))
                                        .border(
                                            1.dp,
                                            BrandLavender.copy(alpha = 0.45f),
                                            RoundedCornerShape(10.dp),
                                        )
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = line.first,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = BrandLavender,
                                    )
                                }
                                Text(
                                    text = line.second,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = AppText,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = transcript.ifBlank {
                            AppStrings.t(
                                "ဒီ ဗီဒီယိုအတွက် စာသား ပြန်မရပါ။",
                                "No transcript text was returned for this video.",
                            )
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (transcript.isBlank()) MutedText else AppText,
                    )
                }
            }

            LocalRenderNote(outcome = state.localOutcome)

            if (state.isDownloadingFiles) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(color = AppText)
                    Text(
                        text = AppStrings.t("စာတန်းထိုး ဖိုင်တွေ ဒေါင်းလုဒ် လုပ်နေပါတယ်…", "Downloading subtitle files…"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                    )
                }
            }

            state.downloadError?.let { message ->
                Text(text = AppStrings.errorText(message), color = MaterialTheme.colorScheme.error)
                OutlineButton(
                    text = AppStrings.t("↻ ဒေါင်းလုဒ် ပြန်လုပ်မယ်", "↻ Retry download"),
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

            if (job?.srtAvailable == true || state.srtPath != null) {
                val srtPath = state.srtPath
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ActionTile(
                        symbol = "⬇",
                        label = AppStrings.t("SRT ဒေါင်းလုဒ်", "Download SRT"),
                        onClick = viewModel::saveSrtToDownloads,
                        enabled = srtPath != null,
                        modifier = Modifier.weight(1f),
                    )
                    ActionTile(
                        symbol = "↗",
                        label = AppStrings.t("SRT မျှဝေမယ်", "Share SRT"),
                        onClick = {
                            if (srtPath != null) {
                                shareFile(
                                    context = context,
                                    file = File(srtPath),
                                    mimeType = SRT_MIME_TYPE,
                                    title = AppStrings.t("စာတန်းထိုး မျှဝေမယ် (.srt)", "Share subtitles (.srt)"),
                                )
                            }
                        },
                        enabled = srtPath != null,
                        modifier = Modifier.weight(1f),
                    )
                    ActionTile(
                        symbol = "⧉",
                        label = if (copied) {
                            AppStrings.t("ကူးပြီး", "Copied")
                        } else {
                            AppStrings.t("ကူးမယ်", "Copy")
                        },
                        onClick = {
                            if (transcript.isNotBlank()) {
                                copyToClipboard(context, transcript)
                                copied = true
                            }
                        },
                        enabled = transcript.isNotBlank(),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (job?.videoAvailable == true || state.videoPath != null) {
                val videoPath = state.videoPath
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ActionTile(
                        symbol = "⬇",
                        label = AppStrings.t("ဗီဒီယို", "Video"),
                        onClick = viewModel::saveVideoToGallery,
                        enabled = videoPath != null,
                        modifier = Modifier.weight(1f),
                    )
                    ActionTile(
                        symbol = "↗",
                        label = AppStrings.t("ဗီဒီယို မျှဝေမယ်", "Share video"),
                        onClick = {
                            if (videoPath != null) {
                                shareFile(
                                    context = context,
                                    file = File(videoPath),
                                    mimeType = "video/mp4",
                                    title = AppStrings.t("စာတန်းထိုး ဗီဒီယို မျှဝေမယ်", "Share subtitled video"),
                                )
                            }
                        },
                        enabled = videoPath != null,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            GradientButton(text = AppStrings.t("ပြီးပါပြီ", "Done"), onClick = onDone)
            Spacer(Modifier.height(8.dp))
        }
    }
}

private const val SRT_MIME_TYPE = "application/x-subrip"

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard?.setPrimaryClip(ClipData.newPlainText(AppStrings.t("LinnClip စာသား", "LinnClip transcript"), text))
}


/** Parses a real .srt file into (start timestamp, text) pairs for display. */
private fun parseSrtLines(content: String): List<Pair<String, String>> {
    val lines = mutableListOf<Pair<String, String>>()
    val blocks = content.replace("\r\n", "\n").split("\n\n")
    for (block in blocks) {
        val rows = block.trim().lines().filter { it.isNotBlank() }
        if (rows.size < 2) continue
        val timingIndex = rows.indexOfFirst { it.contains("-->") }
        if (timingIndex < 0 || timingIndex + 1 >= rows.size) continue
        val start = rows[timingIndex].substringBefore("-->").trim()
            .substringBefore(",").substringBefore(".")
        val text = rows.drop(timingIndex + 1).joinToString(" ").trim()
        if (start.isNotBlank() && text.isNotBlank()) {
            lines.add(start to text)
        }
    }
    return lines
}
