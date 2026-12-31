package com.linn.linnclip.presentation.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.BottomNavBar
import com.linn.linnclip.presentation.common.BottomTab
import com.linn.linnclip.presentation.common.DarkCard
import com.linn.linnclip.presentation.common.IconChip
import com.linn.linnclip.presentation.common.MaintenanceDialog
import com.linn.linnclip.presentation.common.SectionTitle
import com.linn.linnclip.presentation.common.ToolCard
import com.linn.linnclip.presentation.theme.AppGradientDiagonal
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.DubbingGradient
import com.linn.linnclip.presentation.theme.RecapGradient
import com.linn.linnclip.presentation.theme.SubtitlesGradient
import com.linn.linnclip.presentation.theme.TranslateGradient
import com.linn.linnclip.presentation.theme.LongToShortGradient
import com.linn.linnclip.presentation.theme.DhammaGradient
import com.linn.linnclip.presentation.theme.SplitterGradient
import com.linn.linnclip.presentation.theme.TrimGradient
import com.linn.linnclip.presentation.theme.VoiceoverGradient
import com.linn.linnclip.presentation.theme.AppText

/**
 * Editor hub: every video tool in one place, with its real status.
 * Live tools open their flow; coming-soon tools are dimmed and not
 * clickable, so nothing here pretends to work before it does.
 */
@Composable
fun EditorScreen(
    maintenanceMessage: String? = null,
    onCreateClip: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenVoiceover: () -> Unit,
    onOpenSplitter: () -> Unit,
    onOpenLongToShort: () -> Unit,
    onOpenDhamma: () -> Unit,
    onSelectTab: (BottomTab) -> Unit,
) {
    // Maintenance ON: tools dimmed; tapping one explains instead of
    // opening it (banner itself lives in AppNavHost).
    var showMaintenanceDialog by remember { mutableStateOf(false) }
    val maintenance = maintenanceMessage != null
    val toolClick: (() -> Unit) -> () -> Unit = { action ->
        { if (maintenance) showMaintenanceDialog = true else action() }
    }
    if (showMaintenanceDialog && maintenanceMessage != null) {
        MaintenanceDialog(
            adminMessage = maintenanceMessage,
            onDismiss = { showMaintenanceDialog = false },
        )
    }
    AppScaffold(
        title = "",
        onBack = null,
        bottomBar = {
            BottomNavBar(selected = BottomTab.EDITOR, onSelect = onSelectTab)
        },
    ) { _ ->
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    IconChip(symbol = "✂", brush = AppGradientDiagonal, size = 56.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = AppStrings.t("တည်းဖြတ်ရန်", "Editor"),
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                            ),
                            color = AppText,
                        )
                        Text(
                            text = AppStrings.t("ဗီဒီယို တည်းဖြတ်မယ်", "Video Editor"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedText,
                        )
                    }
                }
            }

            item {
                Text(
                    text = AppStrings.t(
                        "ကိရိယာ တစ်ခုကို ရွေးပြီး စလိုက်ပါ။ " +
                            "ပို့ဖို့ အသင့်ဖြစ်တဲ့ clip ရပါမယ်။",
                        "Pick a tool to turn your video into a ready-to-post clip.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            }

            item { SectionTitle(AppStrings.t("ကိရိယာများ", "Tools")) }

            // Two-column tools grid from chunked rows (plain LazyColumn).
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ToolCard(
                        symbol = "🎬",
                        title = "Recap",
                        subtitle = AppStrings.t(
                            "ဗီဒီယို အကျဉ်းချုပ် အသံပါ",
                            "Auto recap with narration",
                        ),
                        iconBrush = RecapGradient,
                        statusText = AppStrings.t("အသင့်သုံး", "Live"),
                        onClick = toolClick(onCreateClip),
                        dimmed = maintenance,
                        modifier = Modifier.weight(1f).heightIn(min = 172.dp),
                    )
                    ToolCard(
                        symbol = "💬",
                        title = "Subtitles",
                        subtitle = AppStrings.t(
                            "စာတန်းထိုး — မြန်မာ၊ English၊ ไทย၊ 日本語",
                            "Subtitles — မြန်မာ, English, ไทย, 日本語",
                        ),
                        iconBrush = SubtitlesGradient,
                        statusText = AppStrings.t("အသင့်သုံး", "Live"),
                        onClick = toolClick(onOpenSubtitles),
                        dimmed = maintenance,
                        modifier = Modifier.weight(1f).heightIn(min = 172.dp),
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ToolCard(
                        symbol = "🎙",
                        title = AppStrings.t("AI အသံထည့်", "AI Voiceover"),
                        subtitle = AppStrings.t(
                            "ဗီဒီယိုမှာ AI အသံ ထည့်မယ်",
                            "Add an AI voice to your video",
                        ),
                        iconBrush = VoiceoverGradient,
                        statusText = AppStrings.t("အသင့်သုံး", "Live"),
                        onClick = toolClick(onOpenVoiceover),
                        dimmed = maintenance,
                        modifier = Modifier.weight(1f).heightIn(min = 172.dp),
                    )
                    ToolCard(
                        symbol = "🌐",
                        title = AppStrings.t("ဘာသာပြန်", "Translate"),
                        subtitle = AppStrings.t(
                            "စာတန်းထိုးကို မြန်မာ၊ English၊ ไทย၊ 日本語 ဘာသာပြန်မယ်",
                            "Subtitles in မြန်မာ, English, ไทย, 日本語",
                        ),
                        iconBrush = TranslateGradient,
                        statusText = AppStrings.t("အသင့်သုံး", "Live"),
                        onClick = toolClick(onOpenTranslate),
                        dimmed = maintenance,
                        modifier = Modifier.weight(1f).heightIn(min = 172.dp),
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ToolCard(
                        symbol = "splitter",
                        title = AppStrings.t("ဗီဒီယို ခွဲမယ်", "Splitter"),
                        subtitle = AppStrings.t(
                            "1/2/3/5 မိနစ် အပိုင်းတွေ ခွဲမယ်",
                            "Cut into 1/2/3/5 min parts",
                        ),
                        iconBrush = SplitterGradient,
                        statusText = AppStrings.t("အသင့်သုံး", "Live"),
                        onClick = toolClick(onOpenSplitter),
                        dimmed = maintenance,
                        modifier = Modifier.weight(1f).heightIn(min = 172.dp),
                    )
                    ToolCard(
                        symbol = "longtoshort",
                        title = AppStrings.t("အရှည်မှ အတို", "Long to Short"),
                        subtitle = AppStrings.t(
                            "မူရင်း အသံ + မြန်မာ စာတန်းထိုး clip တွေ",
                            "Clips with original audio + Myanmar subtitles",
                        ),
                        iconBrush = LongToShortGradient,
                        statusText = AppStrings.t("အသင့်သုံး", "Live"),
                        onClick = toolClick(onOpenLongToShort),
                        dimmed = maintenance,
                        modifier = Modifier.weight(1f).heightIn(min = 172.dp),
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ToolCard(
                        symbol = "dhamma",
                        title = AppStrings.t("တရားတော် Studio", "Dhamma Studio"),
                        subtitle = AppStrings.t(
                            "အသံ/လင့်ခ်မှ တရားတော် ဗီဒီယို၊ စာတန်းထိုးပါ",
                            "Dhamma video from audio/link, with subtitles",
                        ),
                        iconBrush = DhammaGradient,
                        statusText = AppStrings.t("အသင့်သုံး", "Live"),
                        onClick = toolClick(onOpenDhamma),
                        dimmed = maintenance,
                        modifier = Modifier.weight(1f).heightIn(min = 172.dp),
                    )
                    ToolCard(
                        symbol = "🔊",
                        title = AppStrings.t("အသံပြောင်း", "Dubbing"),
                        subtitle = AppStrings.t(
                            "ပြောတဲ့ ဘာသာစကား ပြောင်းမယ်",
                            "Change the spoken language",
                        ),
                        iconBrush = DubbingGradient,
                        statusText = AppStrings.t("မကြာမီ", "Soon"),
                        comingSoon = true,
                        modifier = Modifier.weight(1f).heightIn(min = 172.dp),
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ToolCard(
                        symbol = "✂️",
                        title = AppStrings.t("ဖြတ်မယ်", "Trim"),
                        subtitle = AppStrings.t(
                            "လိုချင်တဲ့ အပိုင်းကို ဖြတ်ယူမယ်",
                            "Cut out the part you want",
                        ),
                        iconBrush = TrimGradient,
                        statusText = AppStrings.t("မကြာမီ", "Soon"),
                        comingSoon = true,
                        modifier = Modifier.weight(1f).heightIn(min = 172.dp),
                    )
                    DarkCard(modifier = Modifier.weight(1f).heightIn(min = 172.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = AppStrings.t("အကြံပြုချက်", "Tip"),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = AppText,
                            )
                            Text(
                                text = AppStrings.t(
                                    "YouTube/TikTok လင့်ခ် သို့မဟုတ် ဖုန်းထဲက " +
                                        "ဗီဒီယို ဖိုင် နှစ်မျိုးလုံး သုံးနိုင်ပါတယ်။",
                                    "Use a YouTube/TikTok link or a video " +
                                        "file from your phone.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedText,
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}
