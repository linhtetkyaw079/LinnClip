package com.linn.linnclip.presentation.home

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linn.linnclip.R
import com.linn.linnclip.domain.model.HomeBanner
import com.linn.linnclip.presentation.common.AppIcon
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.SubtitlesGradient
import com.linn.linnclip.presentation.theme.TranslateGradient
import com.linn.linnclip.presentation.theme.LongToShortGradient
import com.linn.linnclip.presentation.theme.DhammaGradient
import com.linn.linnclip.presentation.theme.SplitterGradient
import com.linn.linnclip.presentation.theme.VoiceoverGradient
import com.linn.linnclip.presentation.theme.AppText
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class SpotlightSlide(
    val pill: String,
    val title: String,
    val subtitle: String,
    val symbol: String? = null,
    val brush: Brush? = null,
    val artworkRes: Int? = null,
    val banner: HomeBanner? = null,
    val dimmed: Boolean = false,
    val onClick: (() -> Unit)? = null,
)

/**
 * Play Store Spotlight-style carousel in the Home hero position.
 * Tool slides and admin banner (ad) slides live in this one carousel —
 * there is no separate banner slider. Ads are interleaved between the
 * tool slides and labelled as ads; no active banner means no ad slide
 * (never a fake ad). Swipe, dots, 4s auto-rotate, next card peeks in
 * from the right edge. Maintenance dims tool slides only.
 */
@Composable
fun SpotlightCarousel(
    banners: List<HomeBanner>,
    maintenance: Boolean,
    onOpenRecap: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenVoiceover: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenSplitter: () -> Unit,
    onOpenLongToShort: () -> Unit,
    onOpenDhamma: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spotlightPill = AppStrings.t("အထူးပြသချက်", "Spotlight")
    val tools = listOf(
        SpotlightSlide(
            pill = spotlightPill,
            title = AppStrings.t("အလိုအလျောက် ဗီဒီယို Recap", "Auto Video Recap"),
            subtitle = AppStrings.t(
                "အရေးကြီးတဲ့ အပိုင်းတွေကို အလိုအလျောက် ဖြတ်ပေးတယ်",
                "Key moments, cut automatically",
            ),
            artworkRes = R.drawable.spotlight_recap,
            dimmed = maintenance,
            onClick = onOpenRecap,
        ),
        SpotlightSlide(
            pill = spotlightPill,
            title = AppStrings.t("စာတန်းထိုး", "Subtitles"),
            subtitle = AppStrings.t(
                "ဗီဒီယိုကနေ .srt စာတန်းထိုး လုပ်မယ်",
                "Make .srt subtitles from a video",
            ),
            symbol = "💬",
            brush = SubtitlesGradient,
            dimmed = maintenance,
            onClick = onOpenSubtitles,
        ),
        SpotlightSlide(
            pill = spotlightPill,
            title = AppStrings.t("AI အသံထည့်", "AI Voiceover"),
            subtitle = AppStrings.t(
                "မြန်မာ၊ English၊ Thai၊ Japanese အသံတွေ",
                "Myanmar, English, Thai and Japanese voices",
            ),
            symbol = "🎙",
            brush = VoiceoverGradient,
            dimmed = maintenance,
            onClick = onOpenVoiceover,
        ),
        SpotlightSlide(
            pill = spotlightPill,
            title = AppStrings.t("ဘာသာပြန်", "Translate"),
            subtitle = AppStrings.t(
                "စာတန်းထိုး ဘာသာပြန်ပြီး ဗီဒီယို ထုတ်မယ်",
                "Translated subtitles, burned into video",
            ),
            symbol = "🌐",
            brush = TranslateGradient,
            dimmed = maintenance,
            onClick = onOpenTranslate,
        ),
        SpotlightSlide(
            pill = spotlightPill,
            title = AppStrings.t("ဗီဒီယို ခွဲမယ်", "Splitter"),
            subtitle = AppStrings.t(
                "အရှည်ကို 1/2/3/5 မိနစ် အပိုင်းတွေ ခွဲမယ်",
                "Cut a long video into 1/2/3/5 min parts",
            ),
            symbol = "splitter",
            brush = SplitterGradient,
            dimmed = maintenance,
            onClick = onOpenSplitter,
        ),
        SpotlightSlide(
            pill = spotlightPill,
            title = AppStrings.t("အရှည်မှ အတို", "Long to Short"),
            subtitle = AppStrings.t(
                "အကောင်းဆုံး အပိုင်းတွေ၊ မြန်မာ စာတန်းထိုးပါ",
                "Best moments as clips, Myanmar subtitles",
            ),
            symbol = "longtoshort",
            brush = LongToShortGradient,
            dimmed = maintenance,
            onClick = onOpenLongToShort,
        ),
        SpotlightSlide(
            pill = spotlightPill,
            title = AppStrings.t("တရားတော် Studio", "Dhamma Studio"),
            subtitle = AppStrings.t(
                "တရားတော် အသံကို စာတန်းထိုးပါ ဗီဒီယို လုပ်မယ်",
                "Turn Dhamma audio into a subtitled video",
            ),
            symbol = "dhamma",
            brush = DhammaGradient,
            dimmed = maintenance,
            onClick = onOpenDhamma,
        ),
    )

    // Interleave: Recap, ad, Subtitles, ad, Voiceover, ad, Translate,
    // ad, then any remaining banners.
    val adPill = AppStrings.t("ကြော်ငြာ", "Ad")
    val slides = mutableListOf<SpotlightSlide>()
    tools.forEachIndexed { index, tool ->
        slides.add(tool)
        banners.getOrNull(index)?.let { banner ->
            slides.add(
                SpotlightSlide(
                    pill = adPill,
                    title = banner.title,
                    subtitle = banner.subtitle,
                    banner = banner,
                ),
            )
        }
    }
    banners.drop(tools.size).forEach { banner ->
        slides.add(
            SpotlightSlide(
                pill = adPill,
                title = banner.title,
                subtitle = banner.subtitle,
                banner = banner,
            ),
        )
    }

    // Keyed on slide count so the pager rebuilds cleanly when banners
    // arrive after Home first composes.
    key(slides.size) {
        val pagerState = rememberPagerState(pageCount = { slides.size })

        // Auto-advance every 4s; keyed on the current page so a manual
        // swipe restarts the timer, and paused while dragging.
        LaunchedEffect(
            pagerState.currentPage,
            slides.size,
            pagerState.isScrollInProgress,
        ) {
            if (slides.size > 1 && !pagerState.isScrollInProgress) {
                delay(AUTO_SCROLL_MS)
                pagerState.animateScrollToPage(
                    (pagerState.currentPage + 1) % slides.size,
                )
            }
        }

        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(end = 36.dp),
                pageSpacing = 12.dp,
                modifier = Modifier.fillMaxWidth(),
            ) { page ->
                SpotlightCard(slide = slides[page])
            }
            if (slides.size > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    slides.forEachIndexed { index, _ ->
                        Box(
                            modifier = Modifier
                                .size(if (index == pagerState.currentPage) 8.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (index == pagerState.currentPage) {
                                        BrandLavender
                                    } else {
                                        AppText.copy(alpha = 0.3f)
                                    },
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotlightCard(slide: SpotlightSlide) {
    val context = LocalContext.current
    val banner = slide.banner
    val clickAction: (() -> Unit)? = when {
        banner != null -> banner.linkUrl
            ?.takeIf { it.isNotBlank() }
            ?.let { link ->
                {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(link)),
                        )
                    }
                    Unit
                }
            }
        else -> slide.onClick
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(216.dp)
            .alpha(if (slide.dimmed) 0.55f else 1f)
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xFF171233))
            .then(
                if (clickAction != null) {
                    Modifier.clickable(onClick = clickAction)
                } else {
                    Modifier
                },
            ),
    ) {
        // Background artwork.
        when {
            slide.artworkRes != null -> Image(
                painter = painterResource(slide.artworkRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            banner != null -> BannerImage(url = banner.imageUrl)
            slide.brush != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(slide.brush),
                )
                // Large real Material icon as the slide artwork.
                slide.symbol?.let { symbol ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 18.dp, y = (-18).dp)
                            .size(168.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(
                                1.dp,
                                Color.White.copy(alpha = 0.25f),
                                CircleShape,
                            ),
                    ) {
                        AppIcon(
                            symbol = symbol,
                            size = 84.dp,
                            tint = Color.White.copy(alpha = 0.92f),
                        )
                    }
                }
            }
        }

        // Gradient scrim so the title stays readable over any artwork.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.18f),
                            Color.Transparent,
                            Color(0xE60B0820),
                        ),
                    ),
                ),
        )

        // Pill label, top-left (Spotlight / Ad).
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.92f))
                .padding(horizontal = 12.dp, vertical = 5.dp),
        ) {
            Text(
                text = slide.pill,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = Color(0xFF2A1656),
                maxLines = 1,
            )
        }

        // Title + subtitle, bottom over the scrim.
        if (slide.title.isNotBlank() || slide.subtitle.isNotBlank()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                if (slide.title.isNotBlank()) {
                    Text(
                        text = slide.title,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (slide.subtitle.isNotBlank()) {
                    Text(
                        text = slide.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Downloads + decodes a banner image; failure leaves the dark tile. */
@Composable
private fun BannerImage(url: String) {
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 10_000
                connection.readTimeout = 15_000
                try {
                    if (connection.responseCode !in 200..299) return@runCatching null
                    connection.inputStream.use { input ->
                        BitmapFactory.decodeStream(input)?.asImageBitmap()
                    }
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()
        }
    }
    bitmap?.let { image ->
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private const val AUTO_SCROLL_MS = 4_000L
