package com.linn.linnclip.presentation.clip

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linn.linnclip.domain.model.LinnClipLength
import com.linn.linnclip.domain.model.VoiceOption
import com.linn.linnclip.domain.model.VoiceLanguage
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.ChoicePill
import com.linn.linnclip.presentation.common.CreditEstimateNote
import com.linn.linnclip.presentation.common.estimatedCredits
import com.linn.linnclip.presentation.common.DarkCard
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.SectionTitle
import com.linn.linnclip.presentation.common.ToggleCard
import com.linn.linnclip.presentation.common.SelectCard
import com.linn.linnclip.presentation.common.CloneVoiceSelectCard
import com.linn.linnclip.presentation.common.cloneUnavailableMessage
import com.linn.linnclip.presentation.common.rememberVoiceCloneStatus
import com.linn.linnclip.presentation.common.rememberVoicePreview
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.AppText

@Composable
fun ClipSettingsScreen(
    viewModel: LinnClipFlowViewModel,
    onStart: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    val preview = rememberVoicePreview { voiceId -> viewModel.voicePreviewFile(voiceId) }
    val clone = rememberVoiceCloneStatus { viewModel.voiceCloneStatus() }
    var cloneNotice by remember { mutableStateOf<String?>(null) }

    // A clone selection the server cannot honour falls back to an AI voice.
    LaunchedEffect(clone.loaded, clone.usable, settings.voiceId) {
        if (clone.loaded && !clone.usable &&
            settings.voiceId == VoiceOption.CLONE_ID
        ) {
            viewModel.updateSettings {
                it.copy(voiceId = it.language.code + "-f")
            }
            cloneNotice = cloneUnavailableMessage(clone.status)
        }
    }

    AppScaffold(title = AppStrings.t("Recap ပြင်ဆင်မှု", "Recap Settings"), onBack = onBack) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            state.sourceLabel?.let { source ->
                DarkCard {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (state.youtubeUrl.isNotBlank()) {
                                AppStrings.t("ဗီဒီယို လင့်ခ်", "Video link")
                            } else {
                                AppStrings.t("ဗီဒီယို ဖိုင်", "Video file")
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MutedText,
                        )
                        Text(
                            text = source,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppText,
                            maxLines = 2,
                        )
                    }
                }
            }

            SectionTitle(AppStrings.t("ဘာသာစကား", "Language"))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VoiceLanguage.entries.chunked(2).forEach { rowLanguages ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        rowLanguages.forEach { language ->
                            SelectCard(
                                title = language.label,
                                subtitle = when (language) {
                                    VoiceLanguage.MYANMAR ->
                                        AppStrings.t("မြန်မာ Recap", "Myanmar recap")
                                    VoiceLanguage.ENGLISH ->
                                        AppStrings.t("English ဖြင့် Recap", "Recap in English")
                                    VoiceLanguage.THAI ->
                                        AppStrings.t("ไทย ဖြင့် Recap", "Thai recap")
                                    VoiceLanguage.JAPANESE ->
                                        AppStrings.t("日本語 ဖြင့် Recap", "Japanese recap")
                                },
                                badge = when (language) {
                                    VoiceLanguage.MYANMAR -> "🇲🇲"
                                    VoiceLanguage.ENGLISH -> "A"
                                    VoiceLanguage.THAI -> "🇹🇭"
                                    VoiceLanguage.JAPANESE -> "🇯🇵"
                                },
                                selected = settings.language == language,
                                onClick = {
                                    viewModel.updateSettings {
                                        it.copy(
                                            language = language,
                                            voiceId = if (
                                                it.voiceId == VoiceOption.CLONE_ID
                                            ) {
                                                VoiceOption.CLONE_ID
                                            } else {
                                                language.code + "-f"
                                            },
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(2 - rowLanguages.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SectionTitle(AppStrings.t("အသံ", "Voice"), modifier = Modifier.weight(1f))
                Text(
                    text = AppStrings.t("သဘာဝကျ", "Natural"),
                    style = MaterialTheme.typography.labelLarge,
                    color = BrandLavender,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VoiceOption.defaults
                    .filter { it.languageCode == settings.language.code }
                    .forEach { voice ->
                        SelectCard(
                            title = voice.label,
                            subtitle = AppStrings.t(
                                "${settings.language.label} AI အသံ",
                                "${settings.language.label} AI voice",
                            ),
                            badge = preview.badgeFor(voice.id, "▶"),
                            showWaveform = true,
                            waveformProgress = preview.progressFor(voice.id),
                            selected = settings.voiceCode == voice.id,
                            onClick = {
                                cloneNotice = null
                                viewModel.updateSettings { it.copy(voiceId = voice.id) }
                                preview.toggle(voice.id)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
            }

            CloneVoiceSelectCard(
                clone = clone,
                selected = settings.voiceId == VoiceOption.CLONE_ID,
                onClick = {
                    if (clone.usable) {
                        cloneNotice = null
                        viewModel.updateSettings {
                            it.copy(voiceId = VoiceOption.CLONE_ID)
                        }
                    } else {
                        if (settings.voiceId == VoiceOption.CLONE_ID) {
                            viewModel.updateSettings {
                                it.copy(voiceId = it.language.code + "-f")
                            }
                        }
                        cloneNotice = cloneUnavailableMessage(clone.status)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            cloneNotice?.let { notice ->
                Text(
                    text = notice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (preview.failedId != null) {
                Text(
                    text = AppStrings.t(
                        "အသံနမူနာ ဖွင့်မရပါ။ Internet စစ်ပြီး ပြန်နှိပ်ပါ။",
                        "Could not play the voice sample. Check your connection and tap again.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            SectionTitle(AppStrings.t("Recap ကြာချိန်", "Recap Length"))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ChoicePill(
                        label = AppStrings.t("တို (1-3 မိနစ်)", "Short (1-3 min)"),
                        selected = settings.length == LinnClipLength.SHORT,
                        onSelect = {
                            viewModel.updateSettings { it.copy(length = LinnClipLength.SHORT) }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                    )
                    ChoicePill(
                        label = AppStrings.t("အလတ် (3-6 မိနစ်)", "Medium (3-6 min)"),
                        selected = settings.length == LinnClipLength.MEDIUM,
                        onSelect = {
                            viewModel.updateSettings { it.copy(length = LinnClipLength.MEDIUM) }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    ChoicePill(
                        label = AppStrings.t("ရှည် (5-10 မိနစ်)", "Long (5-10 min)"),
                        selected = settings.length == LinnClipLength.LONG,
                        onSelect = {
                            viewModel.updateSettings { it.copy(length = LinnClipLength.LONG) }
                        },
                        modifier = Modifier.weight(0.5f).heightIn(min = 44.dp),
                    )
                    Spacer(Modifier.weight(0.5f))
                }
            }

            ToggleCard(
                icon = "💬",
                title = AppStrings.t("စာတန်းထိုး", "Subtitles"),
                subtitle = AppStrings.t(
                    "Recap ဗီဒီယိုမှာ စာတန်းထိုး ထည့်မယ်",
                    "Add subtitles to the recap video",
                ),
                checked = settings.subtitles,
                onCheckedChange = { checked ->
                    viewModel.updateSettings { it.copy(subtitles = checked) }
                },
            )

            Spacer(Modifier.height(8.dp))
            // Recap base 10 credits, tiered by duration (see CreditUi);
            // a link's duration is unknown here, so show "10+".
            val recapCost = estimatedCredits(10, state.video?.durationMs)
            val recapCostLabel = recapCost?.toString() ?: "10+"
            CreditEstimateNote(
                baseCredits = 10,
                durationMs = state.video?.durationMs,
                isLink = state.youtubeUrl.isNotBlank(),
            )
            GradientButton(
                text = AppStrings.t(
                    "Recap စမယ် — $recapCostLabel credits →",
                    "Start Recap — $recapCostLabel credits →",
                ),
                onClick = onStart,
            )
        }
    }
}

