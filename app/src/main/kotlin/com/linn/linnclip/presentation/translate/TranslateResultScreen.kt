package com.linn.linnclip.presentation.translate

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.linn.linnclip.domain.model.TranslateMode
import com.linn.linnclip.presentation.common.ActionTile
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.OutlineButton
import com.linn.linnclip.presentation.common.SectionTitle
import com.linn.linnclip.presentation.common.StatusChip
import com.linn.linnclip.presentation.common.shareFile
import com.linn.linnclip.presentation.theme.AppGradientDiagonal
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.BrandPurple
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.NavyCard
import com.linn.linnclip.presentation.theme.NavyOutline
import com.linn.linnclip.presentation.theme.AppText
import java.io.File

/**
 * Result of a finished translate job: the translated subtitle text, the
 * .srt file, and — when the server burned them in — the video with the
 * translated subtitles. Everything shown came from the server job,
 * including the honest notes when translation, burn-in, or blur did not
 * happen as asked. The audio is the original; nothing here is dubbed.
 */
@Composable
fun TranslateResultScreen(
    viewModel: TranslateFlowViewModel,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val job = state.job
    val transcript = job?.transcript.orEmpty()
    var copied by remember { mutableStateOf(false) }
    val targetLabel = languageLabel(job?.targetLanguage)
    val sourceLabel = languageLabel(job?.sourceLanguage)
    val mode = TranslateMode.fromCode(job?.mode)
    val srtLines = remember(state.srtPath) {
        state.srtPath?.let { path ->
            runCatching { parseSrtLines(File(path).readText()) }.getOrDefault(emptyList())
        } ?: emptyList()
    }

    AppScaffold(title = AppStrings.t("ဘာသာပြန်", "Translate"), onBack = onBack) { _ ->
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
                        text = AppStrings.t("ဘာသာပြန် ရပါပြီ", "Translated"),
                        style = MaterialTheme.typography.titleMedium,
                        color = AppText,
                    )
                    Text(
                        text = sourceLabel + " → " + targetLabel +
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusChip(
                    text = if (mode == TranslateMode.MUSIC) {
                        AppStrings.t("သီချင်း", "Music")
                    } else {
                        AppStrings.t("ဗီဒီယို", "Video")
                    },
                )
                StatusChip(text = targetLabel)
            }

            // Honest notes, only for what the server actually reported.
            if (job?.translationUnavailable == true) {
                Text(
                    text = AppStrings.t(
                        "ဘာသာပြန် မရခဲ့ပါ။ အောက်က စာသားက မူရင်း " +
                            "ဘာသာစကား ဖြစ်နိုင်ပါတယ်။",
                        "Translation was unavailable. The text below may " +
                            "be in the original language.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            } else if (job != null && !job.translated &&
                job.sourceLanguage != null &&
                job.sourceLanguage == job.targetLanguage
            ) {
                Text(
                    text = AppStrings.t(
                        "ဗီဒီယိုက ရွေးထားတဲ့ ဘာသာစကားနဲ့ ဖြစ်နေလို့ " +
                            "စာတန်းထိုးကို မူရင်းအတိုင်း ထားပါတယ်။",
                        "The video is already in the chosen language, so " +
                            "the subtitles were kept as-is.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            }

            if (job != null && job.burnInRequested == true && !job.burned) {
                Text(
                    text = job.burnNote ?: AppStrings.t(
                        "ဗီဒီယိုထဲ စာတန်း မထည့်နိုင်ခဲ့ပါ။ SRT ဖိုင်ကိုသာ ရပါမယ်။",
                        "Could not burn the subtitles into the video. " +
                            "Only the SRT file is available.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            } else if (!job?.burnNote.isNullOrBlank()) {
                Text(
                    text = job?.burnNote.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            }

            if (job?.blurOriginalSubtitles == true) {
                when (job.blurApplied) {
                    true -> Text(
                        text = AppStrings.t(
                            "မူရင်း စာတန်းထိုးကို ဖုံးပေးထားပါတယ်။",
                            "The original subtitles were blurred.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                    )
                    false -> Text(
                        text = AppStrings.t(
                            "မူရင်း စာတန်းထိုးကို မဖုံးနိုင်ခဲ့ပါ။",
                            "The original subtitles could not be blurred.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                    )
                    null -> Unit
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SectionTitle(
                    AppStrings.t("ဘာသာပြန် စာသား", "Translated text"),
                    modifier = Modifier.weight(1f),
                )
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
                                "No subtitle text was returned for this video.",
                            )
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (transcript.isBlank()) MutedText else AppText,
                    )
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
                            "ဘာသာပြန်ဖိုင်တွေ ဒေါင်းလုဒ် လုပ်နေပါတယ်…",
                            "Downloading translated files…",
                        ),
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
                                title = AppStrings.t(
                                    "ဘာသာပြန် စာတန်းထိုး မျှဝေမယ် (.srt)",
                                    "Share translated subtitles (.srt)",
                                ),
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

            if (job?.videoAvailable == true) {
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
                                    title = AppStrings.t(
                                        "ဘာသာပြန် စာတန်းထိုး ဗီဒီယို မျှဝေမယ်",
                                        "Share translated video",
                                    ),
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

/**
 * Display name for a language code: the language's own name for the
 * four supported ones, the code itself for anything else the server
 * detected, and a single-language "Original" when unknown.
 */
private fun languageLabel(code: String?): String = when (code?.lowercase()) {
    "my" -> "မြန်မာ"
    "en" -> "English"
    "th" -> "ไทย"
    "ja" -> "日本語"
    null, "" -> AppStrings.t("မူရင်း", "Original")
    else -> code.uppercase()
}

private const val SRT_MIME_TYPE = "application/x-subrip"

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard?.setPrimaryClip(
        ClipData.newPlainText(AppStrings.t("LinnClip စာသား", "LinnClip transcript"), text),
    )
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
