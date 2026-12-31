package com.linn.linnclip.presentation.subtitles

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linn.linnclip.domain.model.SubtitleLanguage
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.ChoicePill
import com.linn.linnclip.presentation.common.CreditEstimateNote
import com.linn.linnclip.presentation.common.estimatedCredits
import com.linn.linnclip.presentation.common.DashedPickerBox
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.LinkInputCard
import com.linn.linnclip.presentation.common.OrDivider
import com.linn.linnclip.presentation.common.SectionTitle
import com.linn.linnclip.presentation.common.SelectedVideoCard
import com.linn.linnclip.presentation.common.ProxyLocalToggle
import com.linn.linnclip.presentation.common.ToggleCard
import com.linn.linnclip.presentation.common.formatClock
import com.linn.linnclip.presentation.common.formatMegabytes
import com.linn.linnclip.presentation.common.looksLikeSupportedLink
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.AppText

/**
 * Create step for the Subtitles tool: paste a YouTube / TikTok link OR
 * pick a video file (exactly one source), choose the subtitle language,
 * and optionally burn the subtitles into the video.
 */
@Composable
fun CreateSubtitlesScreen(
    viewModel: SubtitlesFlowViewModel,
    onStart: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.onVideoPicked(uri)
    }
    val link = state.url
    val linkLooksWrong = link.isNotBlank() && !looksLikeSupportedLink(link)

    AppScaffold(title = AppStrings.t("စာတန်းထိုး", "Subtitles"), onBack = onBack) { _ ->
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
                    AppStrings.t("ဖိုင်ကြီးလည်း proxy နဲ့ ရပါတယ် / 120 မိနစ်", "Large files via proxy / 120 min"),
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
                Text(text = AppStrings.errorText(message), color = MaterialTheme.colorScheme.error)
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

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SectionTitle(
                    AppStrings.t("စာတန်းထိုး ဘာသာစကား", "Subtitle language"),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = AppStrings.t("AI ဘာသာပြန်", "AI auto-translate"),
                    style = MaterialTheme.typography.labelLarge,
                    color = BrandLavender,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SubtitleLanguage.entries.chunked(3).forEach { rowLanguages ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        rowLanguages.forEach { language ->
                            ChoicePill(
                                label = if (language == SubtitleLanguage.ORIGINAL) {
                                    AppStrings.t("မူရင်း", "Original")
                                } else {
                                    language.label
                                },
                                selected = state.settings.language == language,
                                onSelect = {
                                    viewModel.updateSettings { it.copy(language = language) }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                            )
                        }
                        repeat(3 - rowLanguages.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            Text(
                text = AppStrings.t(
                    "မူရင်း ရွေးရင် ဗီဒီယိုထဲက ပြောတဲ့ ဘာသာစကားအတိုင်း " +
                        "စာတန်းထိုးပေးပါမယ်။ မြန်မာ / English / ไทย / 日本語 ရွေးရင် " +
                        "ဘာသာပြန်ပေးပါမယ်။",
                    "Original keeps the spoken language. Choose " +
                        "မြန်မာ / English / ไทย / 日本語 to translate the subtitles.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
            )

            ToggleCard(
                icon = "🔥",
                title = AppStrings.t("ဗီဒီယိုထဲ စာတန်းထည့်မယ်", "Burn into video"),
                subtitle = AppStrings.t(
                    "ဘယ်နေရာမှာမဆို မျှဝေနိုင်အောင် စာတန်းထိုးကို ဗီဒီယိုထဲ တိုက်ရိုက် ထည့်မယ်",
                    "Embed subtitles directly for sharing on any platform",
                ),
                checked = state.settings.burn,
                onCheckedChange = { checked ->
                    viewModel.updateSettings { it.copy(burn = checked) }
                },
            )

            ProxyLocalToggle(
                checked = state.settings.proxyLocal,
                onCheckedChange = { checked ->
                    viewModel.updateSettings { it.copy(proxyLocal = checked) }
                },
            )

            Spacer(Modifier.height(4.dp))

            // Base 5 credits, tiered by duration (see CreditUi);
            // a link's duration is unknown here, so show "5+".
            val subtitlesCost = estimatedCredits(5, state.video?.durationMs)
            val subtitlesCostLabel = subtitlesCost?.toString() ?: "5+"
            CreditEstimateNote(
                baseCredits = 5,
                durationMs = state.video?.durationMs,
                isLink = link.isNotBlank(),
            )
            GradientButton(
                text = AppStrings.t(
                    "စာတန်းထိုး စမယ် — $subtitlesCostLabel credits →",
                    "Start subtitles — $subtitlesCostLabel credits →",
                ),
                onClick = onStart,
                enabled = state.hasSource && !state.isReadingVideo && !linkLooksWrong,
            )
        }
    }
}
