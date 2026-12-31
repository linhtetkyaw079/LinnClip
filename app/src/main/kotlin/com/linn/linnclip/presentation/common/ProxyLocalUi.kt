package com.linn.linnclip.presentation.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.linn.linnclip.domain.model.LocalRenderOutcome
import com.linn.linnclip.presentation.theme.MutedText

/**
 * Proxy-upload toggle for Recap/Subtitles/Voiceover file uploads.
 * Default on: a small proxy is uploaded for analysis and the final
 * video is rendered on this phone at original quality. Off: the
 * original is uploaded and the server renders (20 MB limit).
 * Link jobs are unaffected either way (server downloads the video).
 */
@Composable
fun ProxyLocalToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    ToggleCard(
        icon = "📱",
        title = AppStrings.t(
            "ဖိုင်သေးသေးတင်ပြီး ဖုန်းမှာ original quality ထုတ်မယ်",
            "Small upload, original quality on this phone",
        ),
        subtitle = AppStrings.t(
            "ဖွင့်ရင် ဖိုင်သေးသေးပဲ တင်ပြီး အပြီးသတ် video ကို ဒီဖုန်းမှာ " +
                "original quality နဲ့ ထုတ်ပါမယ် (ဖိုင်ကြီးလည်း ရပါတယ်၊ " +
                "ထုတ်ချိန်နဲ့ ဘက်ထရီ ပိုသုံးပါမယ်)။ ပိတ်ရင် မူရင်းဖိုင်ကို " +
                "server တင်ပြီး server မှာ ထုတ်ပါမယ် (20 MB အထိ)။",
            "On: only a small proxy is uploaded and the final video is " +
                "rendered on this phone at original quality (large " +
                "files work; rendering takes time and battery). Off: " +
                "the original is uploaded and rendered on the server " +
                "(up to 20 MB).",
        ),
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
    )
}

/**
 * Honest result note for a proxy_local finish, in the selected
 * language only: rendered on phone vs server fallback, subtitle
 * burn/blur not done locally, cancelled local render.
 */
@Composable
fun LocalRenderNote(
    outcome: LocalRenderOutcome?,
    modifier: Modifier = Modifier,
) {
    if (outcome == null) return
    val lines = mutableListOf<String>()
    if (outcome.renderedLocally) {
        lines.add(
            AppStrings.t(
                "အပြီးသတ် video ကို ဒီဖုန်းမှာ original quality နဲ့ ထုတ်ထားပါတယ်။",
                "The final video was rendered on this phone at original quality.",
            ),
        )
    }
    if (outcome.usedServerFallback) {
        lines.add(
            AppStrings.t(
                "ဖုန်းမှာ ထုတ်မရလို့ server က ထုတ်ပေးတဲ့ video ကို သုံးထားပါတယ် " +
                    "(quality နိမ့်နိုင်ပါတယ်)။",
                "The phone render could not run, so the server-rendered " +
                    "video is used (quality may be lower).",
            ),
        )
    }
    if (outcome.localRenderCancelled) {
        lines.add(
            AppStrings.t(
                "ဖုန်းမှာ ထုတ်တာကို ရပ်လိုက်လို့ server video ကို သုံးထားပါတယ်။ " +
                    "အလုပ်ပြီးပြီးသားမို့ credits ပြန်မရပါ။",
                "The phone render was cancelled, so the server video is " +
                    "used. The job had already finished, so credits are " +
                    "not refunded.",
            ),
        )
    }
    if (outcome.subtitleBurnSkipped) {
        lines.add(
            AppStrings.t(
                "စာတန်းထိုးကို video ထဲ မထည့်ထားပါ။ .srt ဖိုင်ကို video နဲ့ " +
                    "အတူ သိမ်းထားပါတယ်။",
                "Subtitles are not burned into the video. An .srt file " +
                    "is saved next to it.",
            ),
        )
    }
    if (outcome.blurSkipped) {
        lines.add(
            AppStrings.t(
                "မူရင်း စာတန်းထိုးအဟောင်းကို ဖုန်းမှာ မှုန်အောင် မလုပ်ထားပါ။",
                "Original burned-in subtitles were not blurred on the phone.",
            ),
        )
    }
    if (lines.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        lines.forEach { line ->
            Text(
                text = line,
                style = MaterialTheme.typography.bodyMedium,
                color = MutedText,
            )
        }
    }
}
