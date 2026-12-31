package com.linn.linnclip.presentation.dhamma

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linn.linnclip.domain.model.DhammaAspect
import com.linn.linnclip.domain.model.DhammaBackground
import com.linn.linnclip.domain.model.SelectedImage
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.AppTextField
import com.linn.linnclip.presentation.common.ChoicePill
import com.linn.linnclip.presentation.common.CreditEstimateNote
import com.linn.linnclip.presentation.common.DarkCard
import com.linn.linnclip.presentation.common.DashedPickerBox
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.LinkInputCard
import com.linn.linnclip.presentation.common.OrDivider
import com.linn.linnclip.presentation.common.SectionTitle
import com.linn.linnclip.presentation.common.ToggleCard
import com.linn.linnclip.presentation.common.VideoThumb
import com.linn.linnclip.presentation.common.estimatedCredits
import com.linn.linnclip.presentation.common.formatClock
import com.linn.linnclip.presentation.common.formatMegabytes
import com.linn.linnclip.presentation.common.looksLikeSupportedLink
import com.linn.linnclip.presentation.theme.AppText
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.MutedText
import kotlin.math.roundToInt

/** Single-language label for a Dhamma background choice. */
fun dhammaBackgroundLabel(background: DhammaBackground): String = when (background) {
    DhammaBackground.PAGODA -> AppStrings.t("စေတီ", "Pagoda")
    DhammaBackground.LOTUS -> AppStrings.t("ကြာပန်း", "Lotus")
    DhammaBackground.TEMPLE -> AppStrings.t("ဘုရားကျောင်း", "Temple")
    DhammaBackground.PLAIN -> AppStrings.t("ရိုးရိုး", "Plain")
}

/**
 * Create step for Dhamma Studio: paste a YouTube / TikTok link OR pick
 * an audio/video file (exactly one source), set the title, voice pitch
 * (-6..+6 semitones), background scene with optional custom background
 * and monk images (file uploads only), output shape, and subtitles.
 */
@Composable
fun CreateDhammaScreen(
    viewModel: DhammaFlowViewModel,
    onStart: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val mediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.onMediaPicked(uri)
    }
    val backgroundPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.onBackgroundImagePicked(uri)
    }
    val monkPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.onMonkImagePicked(uri)
    }
    val link = state.url
    val linkLooksWrong = link.isNotBlank() && !looksLikeSupportedLink(link)
    val settings = state.settings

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
            DashedPickerBox(
                title = AppStrings.t("အသံ / ဗီဒီယို တင်မယ်", "Upload Audio / Video"),
                subtitle = AppStrings.t(
                    "ဖုန်းထဲက တရားတော် ဖိုင် ရွေးပါ",
                    "Tap to browse from your device",
                ),
                chips = listOf(
                    "MP3", "M4A", "WAV", "MP4",
                    AppStrings.t("20 MB / 120 မိနစ် အထိ", "Up to 20 MB / 120 min"),
                ),
                onClick = {
                    if (!state.isReadingFile) {
                        mediaPicker.launch(arrayOf("audio/*", "video/*"))
                    }
                },
            )

            if (state.isReadingFile) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(color = AppText)
                    Text(
                        text = AppStrings.t("ဖိုင် ဖတ်နေပါတယ်…", "Reading file…"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                    )
                }
            }

            state.media?.let { media ->
                SelectedFileCard(
                    heading = AppStrings.t("ဖိုင် ရွေးပြီးပါပြီ", "File selected"),
                    name = media.displayName,
                    meta = AppStrings.t(
                        "ကြာချိန် ${formatClock(media.durationMs / 1000)}, " +
                            "အရွယ် ${formatMegabytes(media.sizeBytes)}",
                        "Length ${formatClock(media.durationMs / 1000)}, " +
                            "Size ${formatMegabytes(media.sizeBytes)}",
                    ),
                    onReplace = {
                        if (!state.isReadingFile) {
                            mediaPicker.launch(arrayOf("audio/*", "video/*"))
                        }
                    },
                    onRemove = null,
                )
            }

            state.mediaError?.let { message ->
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

            SectionTitle(AppStrings.t("ခေါင်းစဉ်", "Title"))
            AppTextField(
                value = settings.title,
                onValueChange = { title ->
                    viewModel.updateSettings { it.copy(title = title) }
                },
                label = AppStrings.t("တရားတော် ခေါင်းစဉ်", "Dhamma title"),
                placeholder = AppStrings.t(
                    "ခေါင်းစဉ် ရေးပါ (မထည့်လည်း ရပါတယ်)",
                    "Write a title (optional)",
                ),
            )

            SectionTitle(AppStrings.t("အသံ အနိမ့်အမြင့်", "Voice pitch"))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ChoicePill(
                    label = "−",
                    selected = false,
                    onSelect = {
                        viewModel.updateSettings {
                            it.copy(pitchSemitones = it.pitchSemitones - 1)
                        }
                    },
                    modifier = Modifier.heightIn(min = 44.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Slider(
                        value = settings.pitchSemitones.toFloat(),
                        onValueChange = { value ->
                            viewModel.updateSettings {
                                it.copy(pitchSemitones = value.roundToInt())
                            }
                        },
                        valueRange = -6f..6f,
                        steps = 11,
                    )
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "-6",
                            style = MaterialTheme.typography.labelMedium,
                            color = MutedText,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "0",
                            style = MaterialTheme.typography.labelMedium,
                            color = MutedText,
                        )
                        Text(
                            text = "+6",
                            style = MaterialTheme.typography.labelMedium,
                            color = MutedText,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                ChoicePill(
                    label = "+",
                    selected = false,
                    onSelect = {
                        viewModel.updateSettings {
                            it.copy(pitchSemitones = it.pitchSemitones + 1)
                        }
                    },
                    modifier = Modifier.heightIn(min = 44.dp),
                )
            }
            Text(
                text = when {
                    settings.pitchSemitones > 0 -> AppStrings.t(
                        "အသံကို ${settings.pitchSemitones} အဆင့် မြှင့်ထားပါတယ်။",
                        "Pitch raised by ${settings.pitchSemitones} semitones.",
                    )
                    settings.pitchSemitones < 0 -> AppStrings.t(
                        "အသံကို ${-settings.pitchSemitones} အဆင့် နိမ့်ထားပါတယ်။",
                        "Pitch lowered by ${-settings.pitchSemitones} semitones.",
                    )
                    else -> AppStrings.t(
                        "မူရင်း အသံအတိုင်းပါ။",
                        "Original pitch, unchanged.",
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
            )

            SectionTitle(AppStrings.t("နောက်ခံ", "Background"))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                DhammaBackground.entries.take(2).forEach { background ->
                    ChoicePill(
                        label = dhammaBackgroundLabel(background),
                        selected = settings.background == background,
                        onSelect = {
                            viewModel.updateSettings { it.copy(background = background) }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                DhammaBackground.entries.drop(2).forEach { background ->
                    ChoicePill(
                        label = dhammaBackgroundLabel(background),
                        selected = settings.background == background,
                        onSelect = {
                            viewModel.updateSettings { it.copy(background = background) }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                    )
                }
            }

            SectionTitle(AppStrings.t("ကိုယ်ပိုင် ပုံများ", "Your own images"))
            ImagePickRow(
                title = AppStrings.t("နောက်ခံ ပုံ", "Background image"),
                image = state.backgroundImage,
                onPick = {
                    if (!state.isReadingFile) backgroundPicker.launch(arrayOf("image/*"))
                },
                onRemove = viewModel::clearBackgroundImage,
            )
            ImagePickRow(
                title = AppStrings.t("ဆရာတော် ပုံ", "Monk image"),
                image = state.monkImage,
                onPick = {
                    if (!state.isReadingFile) monkPicker.launch(arrayOf("image/*"))
                },
                onRemove = viewModel::clearMonkImage,
            )
            state.imageError?.let { message ->
                Text(text = AppStrings.errorText(message), color = MaterialTheme.colorScheme.error)
            }
            Text(
                text = if (link.isNotBlank()) {
                    AppStrings.t(
                        "ကိုယ်ပိုင် ပုံများက ဖိုင် တင်တဲ့အခါမှာသာ သုံးလို့ ရပါတယ်။ " +
                            "လင့်ခ်နဲ့ လုပ်ရင် ရွေးထားတဲ့ နောက်ခံကို သုံးပါမယ်။",
                        "Your own images work with a file upload. " +
                            "A link job uses the chosen background scene.",
                    )
                } else {
                    AppStrings.t(
                        "မထည့်လည်း ရပါတယ်။ ပုံ ထည့်ရင် အဲဒီပုံကို သုံးပါမယ်။",
                        "Optional. When you add an image, it is used in the video.",
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
            )

            SectionTitle(AppStrings.t("ဗီဒီယို ပုံစံ", "Video shape"))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ChoicePill(
                    label = AppStrings.t("16:9 အလျားလိုက်", "16:9 Landscape"),
                    selected = settings.aspect == DhammaAspect.WIDE,
                    onSelect = {
                        viewModel.updateSettings { it.copy(aspect = DhammaAspect.WIDE) }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                )
                ChoicePill(
                    label = AppStrings.t("9:16 ဒေါင်လိုက်", "9:16 Portrait"),
                    selected = settings.aspect == DhammaAspect.VERTICAL,
                    onSelect = {
                        viewModel.updateSettings { it.copy(aspect = DhammaAspect.VERTICAL) }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                )
            }

            ToggleCard(
                icon = "💬",
                title = AppStrings.t("စာတန်းထိုး ထည့်မယ်", "Add subtitles"),
                subtitle = AppStrings.t(
                    "တရားတော် စာတန်းထိုးကို ဗီဒီယိုထဲ ထည့်မယ်",
                    "Burn subtitles into the Dhamma video",
                ),
                checked = settings.subtitles,
                onCheckedChange = { checked ->
                    viewModel.updateSettings { it.copy(subtitles = checked) }
                },
            )

            Spacer(Modifier.height(4.dp))

            // Base 5 credits, tiered by duration (see CreditUi);
            // a link's duration is unknown here, so show "5+".
            val dhammaCost = estimatedCredits(5, state.media?.durationMs)
            val dhammaCostLabel = dhammaCost?.toString() ?: "5+"
            CreditEstimateNote(
                baseCredits = 5,
                durationMs = state.media?.durationMs,
                isLink = link.isNotBlank(),
            )
            GradientButton(
                text = AppStrings.t(
                    "တရားတော် ဗီဒီယို လုပ်မယ် — $dhammaCostLabel credits →",
                    "Make Dhamma video — $dhammaCostLabel credits →",
                ),
                onClick = onStart,
                enabled = state.hasSource && !state.isReadingFile && !linkLooksWrong,
            )
        }
    }
}

/** Optional image picker row: pick/replace/remove with the real file name. */
@Composable
private fun ImagePickRow(
    title: String,
    image: SelectedImage?,
    onPick: () -> Unit,
    onRemove: () -> Unit,
) {
    if (image == null) {
        DarkCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                VideoThumb(size = 48.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = AppText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = AppStrings.t("မထည့်လည်း ရပါတယ်", "Optional"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                    )
                }
                Text(
                    text = AppStrings.t("ပုံ ရွေးမယ်", "Choose image"),
                    style = MaterialTheme.typography.labelLarge,
                    color = BrandLavender,
                    modifier = Modifier
                        .clickable(onClick = onPick)
                        .padding(8.dp),
                )
            }
        }
    } else {
        SelectedFileCard(
            heading = title,
            name = image.displayName,
            meta = AppStrings.t(
                "အရွယ် ${formatMegabytes(image.sizeBytes)}",
                "Size ${formatMegabytes(image.sizeBytes)}",
            ),
            onReplace = onPick,
            onRemove = onRemove,
        )
    }
}

/** Selected file/image card with Replace (and Remove when given). */
@Composable
private fun SelectedFileCard(
    heading: String,
    name: String,
    meta: String,
    onReplace: () -> Unit,
    onRemove: (() -> Unit)?,
) {
    DarkCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            VideoThumb(size = 58.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = heading,
                    style = MaterialTheme.typography.labelMedium,
                    color = BrandLavender,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    color = AppText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = AppStrings.t("ပြောင်းမယ်", "Replace"),
                    style = MaterialTheme.typography.labelLarge,
                    color = BrandLavender,
                    modifier = Modifier
                        .clickable(onClick = onReplace)
                        .padding(6.dp),
                )
                if (onRemove != null) {
                    Text(
                        text = AppStrings.t("ဖျက်မယ်", "Remove"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MutedText,
                        modifier = Modifier
                            .clickable(onClick = onRemove)
                            .padding(6.dp),
                    )
                }
            }
        }
    }
}
