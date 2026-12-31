package com.linn.linnclip.presentation.tutorial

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.linn.linnclip.presentation.common.AppBackground
import com.linn.linnclip.presentation.common.AppIcon
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.BrandPurple
import com.linn.linnclip.presentation.theme.GlassBorderBrush
import com.linn.linnclip.presentation.theme.GlassBrush
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.RecapGradient
import com.linn.linnclip.presentation.theme.SubtitlesGradient
import com.linn.linnclip.presentation.theme.TrimGradient
import com.linn.linnclip.presentation.theme.VoiceoverGradient
import com.linn.linnclip.presentation.theme.AppText
import kotlinx.coroutines.launch

private data class TutorialPage(
    val symbol: String,
    val brush: Brush,
    val titleMyanmar: String,
    val titleEnglish: String,
    val bodyMyanmar: String,
    val bodyEnglish: String,
)

private val tutorialPages = listOf(
    TutorialPage(
        symbol = "🎬",
        brush = RecapGradient,
        titleMyanmar = "အလိုအလျောက် Recap",
        titleEnglish = "Auto Recap",
        bodyMyanmar = "YouTube / TikTok လင့်ခ် ထည့်ပါ၊ ဒါမှမဟုတ် ဖုန်းက ဗီဒီယို တင်ပါ။ အရေးကြီးတဲ့ အပိုင်းတွေကို အလိုအလျောက် ဖြတ်ပြီး မြန်မာအသံနဲ့ အကျဉ်းချုပ် လုပ်ပေးပါမယ်။",
        bodyEnglish = "Paste a YouTube or TikTok link, or upload a video from your phone. LinnClip cuts the key moments and narrates a short recap for you.",
    ),
    TutorialPage(
        symbol = "💬",
        brush = SubtitlesGradient,
        titleMyanmar = "စာတန်းထိုး",
        titleEnglish = "Subtitles",
        bodyMyanmar = "ဗီဒီယိုက စကားကို စာသားပြောင်းပြီး မြန်မာ၊ English၊ ထိုင်း၊ ဂျပန် စာတန်းထိုး ထုတ်ပေးပါတယ်။ SRT ဖိုင်လည်း ဒေါင်းလို့ရပါတယ်။",
        bodyEnglish = "Turn speech into subtitles in Myanmar, English, Thai or Japanese, and download the SRT file too.",
    ),
    TutorialPage(
        symbol = "🎙",
        brush = VoiceoverGradient,
        titleMyanmar = "အသံပြောင်းနဲ့ ဘာသာပြန်",
        titleEnglish = "Voiceover & Translate",
        bodyMyanmar = "ကိုယ်ရေးထားတဲ့ စာသားကို AI အသံနဲ့ ဗီဒီယိုပေါ် ထည့်နိုင်သလို၊ ဗီဒီယိုကို တခြားဘာသာစကား စာတန်းထိုးနဲ့လည်း ဘာသာပြန်နိုင်ပါတယ်။",
        bodyEnglish = "Add an AI voice to your video from your own script, or translate a video with subtitles in another language.",
    ),
    TutorialPage(
        symbol = "🪙",
        brush = TrimGradient,
        titleMyanmar = "Credits နဲ့ Plans",
        titleEnglish = "Credits & Plans",
        bodyMyanmar = "Tool တစ်ခုသုံးရင် credits ကုန်ပါတယ် — Recap 10၊ စာတန်းထိုး 5၊ အသံပြောင်း 8၊ ဘာသာပြန် 5။ Free plan မှာ လတိုင်း credits 20 ရပြီး၊ ပိုလိုရင် Plans မှာ ဝယ်နိုင်ပါတယ်။",
        bodyEnglish = "Each tool uses credits — Recap 10, Subtitles 5, Voiceover 8, Translate 5. The Free plan gives 20 credits every month, and you can buy more in Plans.",
    ),
    TutorialPage(
        symbol = "▤",
        brush = RecapGradient,
        titleMyanmar = "Library နဲ့ ပြင်ဆင်ရန်",
        titleEnglish = "Library & Editing",
        bodyMyanmar = "လုပ်ပြီးတဲ့ ဗီဒီယိုတွေက Library ထဲမှာ ရှိပါမယ်။ Preview မှာ ချဲ့ကြည့်နိုင်ပြီး၊ စာသားမှားနေရင် ပြင်ပြီး ပြန်လုပ်နိုင်ပါတယ်။",
        bodyEnglish = "Finished videos live in your Library. Open the preview to watch full-screen, or edit the text and render it again.",
    ),
)

/**
 * First-use onboarding: shown once after the first login (the seen flag
 * lives in SettingsPrefs) and replayable from Settings. Swipeable pages
 * with Skip, Next / Get Started and dots; single-language via AppStrings.
 */
@Composable
fun TutorialScreen(
    onFinish: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { tutorialPages.size })
    val scope = rememberCoroutineScope()
    val isLastPage = pagerState.currentPage == tutorialPages.lastIndex

    AppBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                if (!isLastPage) {
                    Text(
                        text = AppStrings.t("ကျော်မယ်", "Skip"),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = BrandLavender,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { onFinish() }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { page ->
                TutorialPageContent(page = tutorialPages[page])
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                tutorialPages.forEachIndexed { index, _ ->
                    Box(
                        modifier = Modifier
                            .size(
                                width = if (index == pagerState.currentPage) 22.dp else 7.dp,
                                height = 7.dp,
                            )
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (index == pagerState.currentPage) {
                                    BrandLavender
                                } else {
                                    AppText.copy(alpha = 0.25f)
                                },
                            ),
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            GradientButton(
                text = if (isLastPage) {
                    AppStrings.t("စတင်အသုံးပြုမယ်", "Get Started")
                } else {
                    AppStrings.t("နောက်တစ်ခု", "Next")
                },
                onClick = {
                    if (isLastPage) {
                        onFinish()
                    } else {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun TutorialPageContent(page: TutorialPage) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(132.dp)
                .clip(RoundedCornerShape(36.dp))
                .background(GlassBrush)
                .border(1.dp, GlassBorderBrush, RoundedCornerShape(36.dp)),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(page.brush),
            ) {
                AppIcon(symbol = page.symbol, size = 44.dp, tint = Color.White)
            }
        }
        Spacer(Modifier.height(34.dp))
        Text(
            text = AppStrings.t(page.titleMyanmar, page.titleEnglish),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.ExtraBold,
            ),
            color = AppText,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = AppStrings.t(page.bodyMyanmar, page.bodyEnglish),
            style = MaterialTheme.typography.bodyLarge,
            color = MutedText,
            textAlign = TextAlign.Center,
        )
        // Small brand accent under the copy.
        Spacer(Modifier.height(26.dp))
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 4.dp)
                .clip(RoundedCornerShape(50))
                .background(BrandPurple),
        )
    }
}
