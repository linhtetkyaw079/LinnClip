package com.linn.linnclip.presentation.translate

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
import com.linn.linnclip.domain.model.TranslateMode
import com.linn.linnclip.domain.model.TranslateSubtitleColor
import com.linn.linnclip.domain.model.TranslateSubtitleSize
import com.linn.linnclip.domain.model.VoiceLanguage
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
import com.linn.linnclip.presentation.common.ToggleCard
import com.linn.linnclip.presentation.common.formatClock
import com.linn.linnclip.presentation.common.formatMegabytes
import com.linn.linnclip.presentation.common.looksLikeSupportedLink
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.AppText

/**
 * Create step for the Translate tool: paste a YouTube / TikTok link OR
 * pick a video file (exactly one source), choose video speech or music
 * lyrics, pick the target language, and set how the translated
 * subtitles are burned in. The original audio is kept — this tool
 * translates subtitles only, it does not dub.
 */
@Composable
fun CreateTranslateScreen(
    viewModel: TranslateFlowViewModel,
    onStart: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.onVideoPicked(uri)
    }
    val link = state.url
    val linkLooksWrong = link.isNotBlank() && !looksLikeSupportedLink(link)

    AppScaffold(title = AppStrings.t("ဘာသာပြန်", "Translate"), onBack = onBack) { _ ->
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

            SectionTitle(AppStrings.t("အမျိုးအစား", "Type"))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ChoicePill(
                    label = AppStrings.t("ဗီဒီယို စကားပြော", "Video speech"),
                    selected = state.settings.mode == TranslateMode.VIDEO,
                    onSelect = {
                        viewModel.updateSettings { it.copy(mode = TranslateMode.VIDEO) }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                )
                ChoicePill(
                    label = AppStrings.t("သီချင်း စာသား", "Music lyrics"),
                    selected = state.settings.mode == TranslateMode.MUSIC,
                    onSelect = {
                        viewModel.updateSettings { it.copy(mode = TranslateMode.MUSIC) }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                )
            }
            Text(
                text = if (state.settings.mode == TranslateMode.MUSIC) {
                    AppStrings.t(
                        "သီချင်းဗီဒီယိုအတွက် သီဆိုသံကို နားထောင်ပြီး " +
                            "သီချင်းစာသားကို ဘာသာပြန်ပေးပါမယ်။",
                        "For music videos, the singing is transcribed " +
                            "and the lyrics are translated.",
                    )
                } else {
                    AppStrings.t(
                        "ဗီဒီယိုထဲက စကားပြောသံကို နားထောင်ပြီး " +
                            "စာတန်းထိုးကို ဘာသာပြန်ပေးပါမယ်။",
                        "The speech in the video is transcribed and " +
                            "the subtitles are translated.",
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SectionTitle(
                    AppStrings.t("ဘာသာပြန်မယ့် ဘာသာစကား", "Translate to"),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = AppStrings.t("AI ဘာသာပြန်", "AI translate"),
                    style = MaterialTheme.typography.labelLarge,
                    color = BrandLavender,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                VoiceLanguage.entries.forEach { language ->
                    ChoicePill(
                        label = language.label,
                        selected = state.settings.targetLanguage == language,
                        onSelect = {
                            viewModel.updateSettings { it.copy(targetLanguage = language) }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                    )
                }
            }
            Text(
                text = AppStrings.t(
                    "အသံကို မပြောင်းပါ။ စာတန်းထိုးကိုသာ ဘာသာပြန်ပေးပါမယ်။",
                    "The audio stays original. Only the subtitles are translated.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
            )

            ToggleCard(
                icon = "🔥",
                title = AppStrings.t("ဗီဒီယိုထဲ စာတန်းထည့်မယ်", "Burn into video"),
                subtitle = AppStrings.t(
                    "ဘယ်နေရာမှာမဆို မျှဝေနိုင်အောင် ဘာသာပြန်စာတန်းထိုးကို " +
                        "ဗီဒီယိုထဲ တိုက်ရိုက် ထည့်မယ်",
                    "Embed the translated subtitles directly for sharing " +
                        "on any platform",
                ),
                checked = state.settings.burnIn,
                onCheckedChange = { checked ->
                    viewModel.updateSettings { it.copy(burnIn = checked) }
                },
            )

            if (state.settings.burnIn) {
                ToggleCard(
                    icon = "🫥",
                    title = AppStrings.t(
                        "မူရင်း စာတန်းထိုးကို ဖုံးမယ်",
                        "Blur original subtitles",
                    ),
                    subtitle = AppStrings.t(
                        "ဗီဒီယိုထဲမှာ ပါပြီးသား စာတန်းထိုးကို ဖုံးပြီး " +
                            "ဘာသာပြန်စာတန်းထိုး ထည့်မယ်",
                        "Blur the subtitles already in the video before " +
                            "adding the translated ones",
                    ),
                    checked = state.settings.blurOriginalSubtitles,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(blurOriginalSubtitles = checked) }
                    },
                )
            }

            SectionTitle(AppStrings.t("စာတန်းထိုး အရွယ်", "Subtitle size"))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ChoicePill(
                    label = "S",
                    selected = state.settings.subtitleSize == TranslateSubtitleSize.SMALL,
                    onSelect = {
                        viewModel.updateSettings {
                            it.copy(subtitleSize = TranslateSubtitleSize.SMALL)
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                )
                ChoicePill(
                    label = "M",
                    selected = state.settings.subtitleSize == TranslateSubtitleSize.MEDIUM,
                    onSelect = {
                        viewModel.updateSettings {
                            it.copy(subtitleSize = TranslateSubtitleSize.MEDIUM)
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                )
                ChoicePill(
                    label = "L",
                    selected = state.settings.subtitleSize == TranslateSubtitleSize.LARGE,
                    onSelect = {
                        viewModel.updateSettings {
                            it.copy(subtitleSize = TranslateSubtitleSize.LARGE)
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                )
            }

            SectionTitle(AppStrings.t("စာတန်းထိုး အရောင်", "Subtitle colour"))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ChoicePill(
                    label = AppStrings.t("အဖြူ", "White"),
                    selected = state.settings.subtitleColor == TranslateSubtitleColor.WHITE,
                    onSelect = {
                        viewModel.updateSettings {
                            it.copy(subtitleColor = TranslateSubtitleColor.WHITE)
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                )
                ChoicePill(
                    label = AppStrings.t("အဝါ", "Yellow"),
                    selected = state.settings.subtitleColor == TranslateSubtitleColor.YELLOW,
                    onSelect = {
                        viewModel.updateSettings {
                            it.copy(subtitleColor = TranslateSubtitleColor.YELLOW)
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                )
            }

            Spacer(Modifier.height(4.dp))

            // Base 5 credits, tiered by duration (see CreditUi);
            // a link's duration is unknown here, so show "5+".
            val translateCost = estimatedCredits(5, state.video?.durationMs)
            val translateCostLabel = translateCost?.toString() ?: "5+"
            CreditEstimateNote(
                baseCredits = 5,
                durationMs = state.video?.durationMs,
                isLink = link.isNotBlank(),
            )
            GradientButton(
                text = AppStrings.t(
                    "ဘာသာပြန် စမယ် — $translateCostLabel credits →",
                    "Start translate — $translateCostLabel credits →",
                ),
                onClick = onStart,
                enabled = state.hasSource && !state.isReadingVideo && !linkLooksWrong,
            )
        }
    }
}
