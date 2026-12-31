package com.linn.linnclip.presentation.voiceover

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linn.linnclip.domain.model.VoiceLanguage
import com.linn.linnclip.domain.model.VoiceOption
import com.linn.linnclip.presentation.common.AppMultilineTextField
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.ChoicePill
import com.linn.linnclip.presentation.common.CreditEstimateNote
import com.linn.linnclip.presentation.common.estimatedCredits
import com.linn.linnclip.presentation.common.DarkCard
import com.linn.linnclip.presentation.common.DashedPickerBox
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.LinkInputCard
import com.linn.linnclip.presentation.common.OrDivider
import com.linn.linnclip.presentation.common.SectionTitle
import com.linn.linnclip.presentation.common.SelectCard
import com.linn.linnclip.presentation.common.SelectedVideoCard
import com.linn.linnclip.presentation.common.ProxyLocalToggle
import com.linn.linnclip.presentation.common.ToggleCard
import com.linn.linnclip.presentation.common.CloneVoiceSelectCard
import com.linn.linnclip.presentation.common.cloneUnavailableMessage
import com.linn.linnclip.presentation.common.rememberVoiceCloneStatus
import com.linn.linnclip.presentation.common.rememberVoicePreview
import com.linn.linnclip.presentation.common.formatClock
import com.linn.linnclip.presentation.common.formatMegabytes
import com.linn.linnclip.presentation.common.looksLikeSupportedLink
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.AppText

/**
 * Create step for the Voiceover tool: paste a YouTube / TikTok link OR
 * pick a video file (exactly one source), write the script yourself or
 * let AI write it from the video, then choose the language and voice.
 */
@Composable
fun CreateVoiceoverScreen(
    viewModel: VoiceoverFlowViewModel,
    onStart: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.onVideoPicked(uri)
    }
    val link = state.url
    val linkLooksWrong = link.isNotBlank() && !looksLikeSupportedLink(link)
    val settings = state.settings
    val preview = rememberVoicePreview { voiceId -> viewModel.voicePreviewFile(voiceId) }
    val clone = rememberVoiceCloneStatus { viewModel.voiceCloneStatus() }
    var cloneNotice by remember { mutableStateOf<String?>(null) }

    // A clone selection the server cannot honour falls back to an AI voice.
    LaunchedEffect(clone.loaded, clone.usable, settings.voice) {
        if (clone.loaded && !clone.usable &&
            settings.voice == VoiceOption.CLONE_ID
        ) {
            val fallback = state.voicesForLanguage.firstOrNull()?.id
                ?: (settings.language.code + "-f")
            viewModel.updateSettings { it.copy(voice = fallback) }
            cloneNotice = cloneUnavailableMessage(clone.status)
        }
    }
    val canStart = state.hasSource && !state.isReadingVideo &&
        !linkLooksWrong && settings.scriptReady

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
                        "ကြာချိန် ${formatClock(video.durationMs / 1000)} · " +
                            "အရွယ် ${formatMegabytes(video.sizeBytes)}",
                        "Length ${formatClock(video.durationMs / 1000)} · " +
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
                        "YouTube သို့မဟုတ် TikTok link နဲ့ မတူပါ။ " +
                            "Link ကို စစ်ပြီး ပြန်ကြိုးစားပါ။",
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
                    AppStrings.t("စာသား", "Script"),
                    modifier = Modifier.weight(1f),
                )
                ChoicePill(
                    label = AppStrings.t("Auto စာသား", "Auto script"),
                    selected = settings.autoScript,
                    onSelect = {
                        viewModel.updateSettings { it.copy(autoScript = !it.autoScript) }
                    },
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ChoicePill(
                    label = AppStrings.t("ကိုယ်တိုင်ရေး", "Write my own"),
                    selected = !settings.autoScript,
                    onSelect = {
                        viewModel.updateSettings { it.copy(autoScript = false) }
                    },
                    modifier = Modifier.weight(1f),
                )
                ChoicePill(
                    label = AppStrings.t("Auto စာသား", "Auto script"),
                    selected = settings.autoScript,
                    onSelect = {
                        viewModel.updateSettings { it.copy(autoScript = true) }
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            if (settings.autoScript) {
                DarkCard {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = AppStrings.t(
                                "AI က ဗီဒီယိုကို ကြည့်ပြီး အောက်မှာ ရွေးတဲ့ " +
                                    "ဘာသာစကားနဲ့ စာသား ရေးပေးပါမယ်။ " +
                                    "ပြီးတဲ့ ဗီဒီယိုနဲ့အတူ စာသားကို မြင်ရပါမယ်။",
                                "AI watches the video and writes the script " +
                                    "in the language you choose below. You will " +
                                    "see the script with the finished video.",
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = AppText,
                        )
                    }
                }
            } else {
                AppMultilineTextField(
                    value = settings.scriptText,
                    onValueChange = { text ->
                        viewModel.updateSettings { it.copy(scriptText = text) }
                    },
                    label = AppStrings.t("ပြောစေချင်တဲ့ စာသား", "Script"),
                    placeholder = AppStrings.t(
                        "ဒီနေရာမှာ ရေးပါ ဒါမှမဟုတ် paste လုပ်ပါ…",
                        "Write or paste here…",
                    ),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (settings.scriptText.isBlank()) {
                            AppStrings.t(
                                "စာသား ရေးပေးပါ",
                                "Please write the script",
                            )
                        } else {
                            AppStrings.t(
                                "AI အသံနဲ့ ဒီစာသားကို ပြောပေးပါမယ်။",
                                "The AI voice will speak this script.",
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = AppStrings.t(
                            "စာလုံး ${settings.scriptText.length}",
                            "${settings.scriptText.length} characters",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                    )
                }
            }

            SectionTitle(AppStrings.t("အသံ ဘာသာစကား", "Voice language"))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                VoiceLanguage.entries.chunked(2).forEach { rowLanguages ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        rowLanguages.forEach { language ->
                            ChoicePill(
                                label = language.label,
                                selected = settings.language == language,
                                onSelect = { viewModel.onLanguageSelected(language) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(2 - rowLanguages.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            SectionTitle(AppStrings.t("အသံ ရွေးမယ်", "Choose voice"))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.voicesForLanguage.forEach { voice ->
                    SelectCard(
                        title = voice.label,
                        subtitle = AppStrings.t(
                            "${settings.language.label} · AI အသံ",
                            "${settings.language.label} · AI voice",
                        ),
                        badge = preview.badgeFor(voice.id, "▶"),
                        showWaveform = true,
                            waveformProgress = preview.progressFor(voice.id),
                        selected = settings.voice == voice.id,
                        onClick = {
                            cloneNotice = null
                            viewModel.updateSettings { it.copy(voice = voice.id) }
                            preview.toggle(voice.id)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            CloneVoiceSelectCard(
                clone = clone,
                selected = settings.voice == VoiceOption.CLONE_ID,
                onClick = {
                    if (clone.usable) {
                        cloneNotice = null
                        viewModel.updateSettings {
                            it.copy(voice = VoiceOption.CLONE_ID)
                        }
                    } else {
                        if (settings.voice == VoiceOption.CLONE_ID) {
                            val fallback = state.voicesForLanguage
                                .firstOrNull()?.id
                                ?: (settings.language.code + "-f")
                            viewModel.updateSettings {
                                it.copy(voice = fallback)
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
            if (state.isLoadingVoices) {
                Text(
                    text = AppStrings.t("အသံစာရင်း ယူနေပါတယ်…", "Loading voices…"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            }

            ToggleCard(
                icon = "🔊",
                title = AppStrings.t(
                    "မူရင်းအသံ",
                    "Original audio",
                ),
                subtitle = AppStrings.t(
                    "ဖွင့်ရင် အသံအသစ်အောက်မှာ မူရင်းအသံ တိုးတိုးပါမယ်။ " +
                        "ပိတ်ရင် မူရင်းအသံကို အသံအသစ်နဲ့ အစားထိုးပါမယ်။",
                    "On: the original audio plays quietly under the new voice. " +
                        "Off: the new voice replaces the original audio.",
                ),
                checked = settings.keepOriginal,
                onCheckedChange = { checked ->
                    viewModel.updateSettings { it.copy(keepOriginal = checked) }
                },
            )

            Spacer(Modifier.height(4.dp))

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
                checked = settings.characterVoices,
                onCheckedChange = { checked ->
                    viewModel.updateSettings { it.copy(characterVoices = checked) }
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
                checked = settings.blurOriginalSubtitles,
                onCheckedChange = { checked ->
                    viewModel.updateSettings {
                        it.copy(blurOriginalSubtitles = checked)
                    }
                },
            )

            ProxyLocalToggle(
                checked = settings.proxyLocal,
                onCheckedChange = { checked ->
                    viewModel.updateSettings { it.copy(proxyLocal = checked) }
                },
            )

            // Base 8 credits, tiered by duration (see CreditUi);
            // a link's duration is unknown here, so show "8+".
            val voiceoverCost = estimatedCredits(8, state.video?.durationMs)
            val voiceoverCostLabel = voiceoverCost?.toString() ?: "8+"
            CreditEstimateNote(
                baseCredits = 8,
                durationMs = state.video?.durationMs,
                isLink = link.isNotBlank(),
            )
            GradientButton(
                text = AppStrings.t(
                    "အသံထည့်မယ် · $voiceoverCostLabel credits →",
                    "Generate · $voiceoverCostLabel credits →",
                ),
                onClick = onStart,
                enabled = canStart,
            )
            if (!canStart) {
                Text(
                    text = when {
                        linkLooksWrong -> AppStrings.t(
                            "Link ကို စစ်ပေးပါ",
                            "Check the link",
                        )
                        !state.hasSource -> AppStrings.t(
                            "Link ထည့်ပါ ဒါမှမဟုတ် ဗီဒီယို ရွေးပါ",
                            "Paste a link or choose a video",
                        )
                        !settings.scriptReady -> AppStrings.t(
                            "စာသား ရေးပေးပါ၊ ဒါမှမဟုတ် Auto စာသား ရွေးပါ",
                            "Write a script or choose Auto script",
                        )
                        else -> AppStrings.t("ခဏစောင့်ပါ…", "Please wait…")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            }
        }
    }
}
