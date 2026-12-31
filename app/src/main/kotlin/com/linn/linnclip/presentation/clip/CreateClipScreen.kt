package com.linn.linnclip.presentation.clip

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.CreditEstimateNote
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.DashedPickerBox
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.LinkInputCard
import com.linn.linnclip.presentation.common.OrDivider
import com.linn.linnclip.presentation.common.SelectedVideoCard
import com.linn.linnclip.presentation.common.ProxyLocalToggle
import com.linn.linnclip.presentation.common.ToggleCard
import com.linn.linnclip.presentation.common.formatClock
import com.linn.linnclip.presentation.common.formatMegabytes
import com.linn.linnclip.presentation.common.looksLikeSupportedLink
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.AppText

/**
 * Create step: paste a YouTube / TikTok link OR pick a video file.
 * Exactly one source is active at a time (see LinnClipFlowViewModel).
 */
@Composable
fun CreateClipScreen(
    viewModel: LinnClipFlowViewModel,
    onContinue: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.onVideoPicked(uri)
    }
    val link = state.youtubeUrl
    val linkLooksWrong = link.isNotBlank() && !looksLikeSupportedLink(link)

    AppScaffold(title = AppStrings.t("Recap ဖန်တီးမယ်", "Create Recap"), onBack = onBack) { _ ->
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
                onValueChange = viewModel::onYoutubeUrlChanged,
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

            ToggleCard(
                icon = "🌫",
                title = AppStrings.t(
                    "မူရင်း စာတန်းထိုး မှုန်အောင်လုပ်မယ်",
                    "Blur original subtitles",
                ),
                subtitle = AppStrings.t(
                    "မူရင်း ဗီဒီယိုထဲက စာတန်းထိုးအဟောင်းကို မှုန်အောင် လုပ်ပေးပါမယ်။",
                    "Blurs the original subtitles burned into the video.",
                ),
                checked = state.settings.blurOriginalSubtitles,
                onCheckedChange = { checked ->
                    viewModel.updateSettings { it.copy(blurOriginalSubtitles = checked) }
                },
            )

            ToggleCard(
                icon = "🔊",
                title = AppStrings.t(
                    "မူရင်းအသံ",
                    "Original audio",
                ),
                subtitle = AppStrings.t(
                    "ဖွင့်ရင် အသံဖတ်ထားတဲ့ အောက်မှာ မူရင်းအသံ တိုးတိုးပါမယ်။ " +
                        "ပိတ်ရင် အသံဖတ်ထားတာပဲ ပါမယ်။",
                    "On: the original audio plays quietly under the narration. " +
                        "Off: narration only.",
                ),
                checked = state.settings.keepOriginal,
                onCheckedChange = { checked ->
                    viewModel.updateSettings { it.copy(keepOriginal = checked) }
                },
            )

            Text(
                text = AppStrings.t(
                    "နောက်တစ်ဆင့်မှာ ဘာသာစကားနဲ့ အသံ ရွေးရပါမယ်။",
                    "Next, choose the language and voice.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
            )


            ToggleCard(
                icon = "🎭",
                title = AppStrings.t(
                    "အသံခွဲပြောမယ်",
                    "Character voices",
                ),
                subtitle = AppStrings.t(
                    "ယောက်ျားလေးအခန်း ယောက်ျားလေးအသံ၊ မိန်းကလေးအခန်း " +
                        "မိန်းကလေးအသံ၊ လူကြီးအခန်း အသံနိမ့်နိမ့်နဲ့ ပြောပါမယ်။",
                    "Male lines in a male voice, female lines in a " +
                        "female voice, older characters deeper.",
                ),
                checked = state.settings.characterVoices,
                onCheckedChange = { checked ->
                    viewModel.updateSettings { it.copy(characterVoices = checked) }
                },
            )

            ProxyLocalToggle(
                checked = state.settings.proxyLocal,
                onCheckedChange = { checked ->
                    viewModel.updateSettings { it.copy(proxyLocal = checked) }
                },
            )

            CreditEstimateNote(
                baseCredits = 10,
                durationMs = state.video?.durationMs,
                isLink = link.isNotBlank(),
            )

            Spacer(Modifier.height(4.dp))

            GradientButton(
                text = AppStrings.t("ဆက်မယ် →", "Continue →"),
                onClick = onContinue,
                enabled = state.hasSource && !state.isReadingVideo && !linkLooksWrong,
            )
        }
    }
}
