package com.linn.linnclip.presentation.clip

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linn.linnclip.domain.model.TranscriptSegment
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.ChoicePill
import com.linn.linnclip.presentation.common.DarkCard
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.IconChip
import com.linn.linnclip.presentation.common.OutlineButton
import com.linn.linnclip.presentation.common.StatusChip
import com.linn.linnclip.presentation.common.formatClock
import com.linn.linnclip.presentation.common.shareText
import com.linn.linnclip.presentation.common.transcriptShareText
import com.linn.linnclip.presentation.theme.AppGradient
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.NavyCard
import com.linn.linnclip.presentation.theme.NavyOutline
import com.linn.linnclip.presentation.theme.RecapGradient
import com.linn.linnclip.presentation.theme.AppText

@Composable
fun TranscriptScreen(
    viewModel: LinnClipFlowViewModel,
    onContinue: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val title = state.job?.title?.ifBlank { null }
        ?: state.video?.displayName
        ?: AppStrings.t("စာသား", "Transcript")

    AppScaffold(title = "LinnClip", onBack = onBack) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 4.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = AppStrings.t("စာသား", "Transcript"),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = AppText,
                )
                Text(
                    text = AppStrings.t(
                        "ဗီဒီယိုထဲက ပြောထားတဲ့ စာသားများ",
                        "What was said in the video",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(AppGradient),
                )
            }
            Spacer(Modifier.height(14.dp))

            // The transcript is in the video's spoken language; the pill
            // shows the narration language chosen for the clip. There is
            // no second transcript to switch to, so none is faked.
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ChoicePill(
                    label = state.settings.language.label,
                    selected = true,
                    onSelect = { },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                )
                if (state.isDemo) {
                    StatusChip(text = "DEMO")
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = AppStrings.t(
                    "စာသားက ဗီဒီယိုထဲ ပြောတဲ့ ဘာသာစကားအတိုင်း ဖြစ်ပါတယ်။",
                    "Transcript stays in the video's spoken language.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
            )
            Spacer(Modifier.height(12.dp))

            state.transcriptError?.let { error ->
                Text(text = AppStrings.errorText(error), color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(8.dp))
            }

            if (state.transcript.isEmpty() && state.transcriptError == null) {
                DarkCard {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    ) {
                        IconChip(symbol = "📄", brush = RecapGradient, size = 52.dp)
                        Text(
                            text = AppStrings.t(
                                "ဒီ Recap အတွက် စာသား မရှိပါ။",
                                "No transcript available for this recap.",
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MutedText,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.transcript) { segment ->
                    TranscriptRow(segment)
                }
            }

            state.exportMessage?.let { Text(text = it, color = AppText) }
            state.exportError?.let {
                Text(text = AppStrings.errorText(it), color = MaterialTheme.colorScheme.error)
            }

            Spacer(Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlineButton(
                    text = AppStrings.t("ဒေါင်းလုဒ်", "Download"),
                    onClick = viewModel::saveTranscriptToDownloads,
                    modifier = Modifier.weight(1f),
                )
                OutlineButton(
                    text = AppStrings.t("↗ မျှဝေမယ်", "↗ Share"),
                    onClick = {
                        val transcript = state.transcript.joinToString("\n") { segment ->
                            "[${formatClock(segment.startSeconds.toLong())}] ${segment.text}"
                        }
                        val text = transcriptShareText(state.keyPoints, transcript)
                        if (text.isNotBlank()) shareText(context, title, text)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(10.dp))
            GradientButton(
                text = AppStrings.t("အစမ်းကြည့်ဖို့ ဆက်မယ် →", "Continue to Preview →"),
                onClick = onContinue,
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun TranscriptRow(segment: TranscriptSegment) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(NavyCard)
            .border(1.dp, NavyOutline, RoundedCornerShape(18.dp))
            .padding(14.dp),
    ) {
        Text(
            text = formatClock(segment.startSeconds.toLong()),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(AppGradient)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f),
        ) {
            segment.speaker?.let { speaker ->
                Text(
                    text = speaker,
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedText,
                )
            }
            Text(
                text = segment.text,
                style = MaterialTheme.typography.bodyLarge,
                color = AppText,
            )
        }
    }
}
