package com.linn.linnclip.presentation.home


import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linn.linnclip.domain.model.AppUpdate
import com.linn.linnclip.domain.model.SavedClip
import com.linn.linnclip.presentation.common.AppLogo
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.BottomNavBar
import com.linn.linnclip.presentation.common.BottomTab
import com.linn.linnclip.domain.model.UserAccount
import com.linn.linnclip.presentation.common.CreditPill
import com.linn.linnclip.presentation.common.DarkCard
import com.linn.linnclip.presentation.common.MaintenanceDialog
import com.linn.linnclip.presentation.common.SectionTitle
import com.linn.linnclip.presentation.common.StatusChip
import com.linn.linnclip.presentation.common.ToolCard
import com.linn.linnclip.presentation.common.VideoThumb
import com.linn.linnclip.presentation.common.formatDate
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.DubbingGradient
import com.linn.linnclip.presentation.theme.GlassBorderBrush
import com.linn.linnclip.presentation.theme.GlassBrush
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.RecapGradient
import com.linn.linnclip.presentation.theme.SubtitlesGradient
import com.linn.linnclip.presentation.theme.TranslateGradient
import com.linn.linnclip.presentation.theme.LongToShortGradient
import com.linn.linnclip.presentation.theme.DhammaGradient
import com.linn.linnclip.presentation.theme.SplitterGradient
import com.linn.linnclip.presentation.common.toolLabel
import com.linn.linnclip.presentation.theme.RecapAgainGradient
import com.linn.linnclip.presentation.theme.VoiceoverGradient
import com.linn.linnclip.presentation.theme.AppText
import java.util.Calendar

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    maintenanceMessage: String? = null,
    onCreateClip: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenVoiceover: () -> Unit,
    onOpenSplitter: () -> Unit,
    onOpenLongToShort: () -> Unit,
    onOpenDhamma: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlans: () -> Unit,
    onOpenRecent: (String) -> Unit = {},
) {
    val recent by viewModel.recentClips.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()
    val banners by viewModel.banners.collectAsStateWithLifecycle()
    val appUpdate by viewModel.appUpdate.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val installedVersionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()
    }

    // Fresh balance + banners every time Home is entered, plus the
    // admin-set update check. Maintenance itself is a top banner
    // (AppNavHost) that dims the tools below — no full-screen block.
    LaunchedEffect(Unit) {
        viewModel.refreshAccount()
        viewModel.refreshBanners()
        viewModel.checkAppStatus(installedVersionName)
    }

    // Maintenance ON: tools dimmed; tapping one explains instead of
    // opening it. Library/Settings/Plans stay viewable.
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

    appUpdate?.let { update ->
        AppUpdateDialog(
            update = update,
            onDownload = {
                update.apkUrl?.let { link ->
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(link)),
                        )
                    }
                }
                viewModel.dismissAppUpdate()
            },
            onLater = { viewModel.dismissAppUpdate() },
        )
    }

    AppScaffold(
        title = "",
        onBack = null,
        bottomBar = {
            BottomNavBar(
                selected = BottomTab.HOME,
                onSelect = { tab ->
                    when (tab) {
                        BottomTab.HOME -> Unit
                        BottomTab.EDITOR -> onOpenEditor()
                        BottomTab.LIBRARY -> onOpenLibrary()
                        BottomTab.SETTINGS -> onOpenSettings()
                    }
                },
            )
        },
    ) { _ ->
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item { HomeHeader(account = account, onOpenPlans = onOpenPlans) }

            item { GreetingHeadline() }

            // Spotlight carousel in the hero position: tool slides with
            // admin banner (ad) slides interleaved — no separate slider.
            item {
                SpotlightCarousel(
                    banners = banners,
                    maintenance = maintenance,
                    onOpenRecap = toolClick(onCreateClip),
                    onOpenSubtitles = toolClick(onOpenSubtitles),
                    onOpenVoiceover = toolClick(onOpenVoiceover),
                    onOpenTranslate = toolClick(onOpenTranslate),
                    onOpenSplitter = toolClick(onOpenSplitter),
                    onOpenLongToShort = toolClick(onOpenLongToShort),
                    onOpenDhamma = toolClick(onOpenDhamma),
                )
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SectionTitle(AppStrings.t("ကိရိယာများ", "Tools"), modifier = Modifier.weight(1f))
                    Text(
                        text = AppStrings.t("တည်းဖြတ်ရန် →", "Editor →"),
                        style = MaterialTheme.typography.labelLarge,
                        color = BrandLavender,
                        modifier = Modifier
                            .clickable(onClick = onOpenEditor)
                            .padding(4.dp),
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ToolCard(
                            symbol = "🎬",
                            title = "Recap",
                            subtitle = AppStrings.t("ဗီဒီယို အကျဉ်းချုပ်", "Auto recap"),
                            iconBrush = RecapGradient,
                            statusText = AppStrings.t("အသင့်သုံး", "Live"),
                            onClick = toolClick(onCreateClip),
                            dimmed = maintenance,
                            modifier = Modifier.weight(1f).heightIn(min = 148.dp),
                        )
                        ToolCard(
                            symbol = "💬",
                            title = AppStrings.t("စာတန်းထိုး", "Subtitles"),
                            subtitle = AppStrings.t(".srt ဖိုင် လုပ်မယ်", ".srt maker"),
                            iconBrush = SubtitlesGradient,
                            statusText = AppStrings.t("အသင့်သုံး", "Live"),
                            onClick = toolClick(onOpenSubtitles),
                            dimmed = maintenance,
                            modifier = Modifier.weight(1f).heightIn(min = 148.dp),
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ToolCard(
                            symbol = "🎙",
                            title = AppStrings.t("အသံထည့်", "Voiceover"),
                            subtitle = AppStrings.t("AI အသံ ထည့်မယ်", "Add an AI voice"),
                            iconBrush = VoiceoverGradient,
                            statusText = AppStrings.t("အသင့်သုံး", "Live"),
                            onClick = toolClick(onOpenVoiceover),
                            dimmed = maintenance,
                            modifier = Modifier.weight(1f).heightIn(min = 148.dp),
                        )
                        ToolCard(
                            symbol = "🌐",
                            title = AppStrings.t("ဘာသာပြန်", "Translate"),
                            subtitle = AppStrings.t(
                                "စာတန်းထိုး ဘာသာပြန်မယ်",
                                "Translated subtitles",
                            ),
                            iconBrush = TranslateGradient,
                            statusText = AppStrings.t("အသင့်သုံး", "Live"),
                            onClick = toolClick(onOpenTranslate),
                            dimmed = maintenance,
                            modifier = Modifier.weight(1f).heightIn(min = 148.dp),
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ToolCard(
                            symbol = "splitter",
                            title = AppStrings.t("ဗီဒီယို ခွဲမယ်", "Splitter"),
                            subtitle = AppStrings.t(
                                "အပိုင်းတွေ ခွဲမယ်",
                                "Cut into parts",
                            ),
                            iconBrush = SplitterGradient,
                            statusText = AppStrings.t("အသင့်သုံး", "Live"),
                            onClick = toolClick(onOpenSplitter),
                            dimmed = maintenance,
                            modifier = Modifier.weight(1f).heightIn(min = 148.dp),
                        )
                        ToolCard(
                            symbol = "longtoshort",
                            title = AppStrings.t("အရှည်မှ အတို", "Long to Short"),
                            subtitle = AppStrings.t(
                                "Clip အတိုတွေ လုပ်မယ်",
                                "Best moments as clips",
                            ),
                            iconBrush = LongToShortGradient,
                            statusText = AppStrings.t("အသင့်သုံး", "Live"),
                            onClick = toolClick(onOpenLongToShort),
                            dimmed = maintenance,
                            modifier = Modifier.weight(1f).heightIn(min = 148.dp),
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ToolCard(
                            symbol = "🔊",
                            title = AppStrings.t("အသံပြောင်း", "Dubbing"),
                            subtitle = AppStrings.t("ဘာသာပြန်ပြီး အသံထည့်မယ်", "Translate and voice over"),
                            iconBrush = DubbingGradient,
                            statusText = AppStrings.t("မကြာမီ", "Soon"),
                            comingSoon = true,
                            modifier = Modifier.weight(1f).heightIn(min = 148.dp),
                        )
                        ToolCard(
                            symbol = "🔁",
                            title = AppStrings.t("Recap ဆက်လုပ်မယ်", "Recap to Recap"),
                            subtitle = AppStrings.t("Recap တွေ ဆက်တိုက် လုပ်မယ်", "Chain your recaps"),
                            iconBrush = RecapAgainGradient,
                            statusText = AppStrings.t("မကြာမီ", "Soon"),
                            comingSoon = true,
                            modifier = Modifier.weight(1f).heightIn(min = 148.dp),
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ToolCard(
                            symbol = "dhamma",
                            title = AppStrings.t("တရားတော် Studio", "Dhamma Studio"),
                            subtitle = AppStrings.t(
                                "တရားတော် ဗီဒီယို လုပ်မယ်",
                                "Dhamma videos with subtitles",
                            ),
                            iconBrush = DhammaGradient,
                            statusText = AppStrings.t("အသင့်သုံး", "Live"),
                            onClick = toolClick(onOpenDhamma),
                            dimmed = maintenance,
                            modifier = Modifier.weight(1f).heightIn(min = 148.dp),
                        )
                        ToolCard(
                            symbol = "✂",
                            title = AppStrings.t("တည်းဖြတ်ရန်", "Editor"),
                            subtitle = AppStrings.t("ဗီဒီယို ပြင်မယ်၊ ဖြတ်မယ်", "Trim and tools"),
                            iconBrush = RecapAgainGradient,
                            statusText = AppStrings.t("အသင့်သုံး", "Live"),
                            onClick = onOpenEditor,
                            modifier = Modifier.weight(1f).heightIn(min = 148.dp),
                        )
                    }
                }
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SectionTitle(AppStrings.t("မကြာသေးမီ", "Recent"), modifier = Modifier.weight(1f))
                    Text(
                        text = AppStrings.t("အားလုံး ကြည့်မယ်", "View all"),
                        style = MaterialTheme.typography.labelLarge,
                        color = BrandLavender,
                        modifier = Modifier
                            .clickable(onClick = onOpenLibrary)
                            .padding(4.dp),
                    )
                }
            }

            if (recent.isEmpty()) {
                item {
                    DarkCard {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            VideoThumb(size = 58.dp)
                            Text(
                                text = AppStrings.t("အကျဉ်းချုပ် မရှိသေးပါ", "No recaps yet"),
                                style = MaterialTheme.typography.titleMedium,
                                color = AppText,
                            )
                            Text(
                                text = AppStrings.t(
                                    "YouTube / TikTok လင့်ခ် ထည့်ပါ၊ ဒါမှမဟုတ် " +
                                        "ဗီဒီယို ရွေးပြီး ပထမဆုံး recap လုပ်ပါ။ " +
                                        "ဒီမှာ ပေါ်လာပါမယ်။",
                                    "Paste a YouTube / TikTok link or pick a video " +
                                        "to make your first recap. It will appear here.",
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedText,
                            )
                        }
                    }
                }
            } else {
                items(recent, key = { it.id }) { clip ->
                    RecentRow(clip = clip, onClick = { onOpenRecent(clip.id) })
                }
            }

            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

/** Brand header: logo tile, app name + tagline, Telegram-login chip. */
@Composable
private fun HomeHeader(account: UserAccount?, onOpenPlans: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        AppLogo(size = 48.dp)
        Column(modifier = Modifier.weight(1f)) {
            Row {
                Text(
                    text = "Linn",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = AppText,
                )
                Text(
                    text = "Clip",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = BrandLavender,
                )
            }
            Text(
                text = AppStrings.t("နည်းနည်းကြည့်၊ များများမှတ်မိ", "Watch Less, Remember More"),
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
            )
        }
        CreditPill(account = account, onClick = onOpenPlans)
    }
}

@Composable
private fun RecentRow(clip: SavedClip, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(GlassBrush)
            .border(1.dp, GlassBorderBrush, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        VideoThumb(size = 54.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = clip.title,
                style = MaterialTheme.typography.titleSmall,
                color = AppText,
                maxLines = 2,
            )
            Text(
                text = toolLabel(clip.tool) + " · " + formatDate(clip.createdAtMillis),
                style = MaterialTheme.typography.labelMedium,
                color = BrandLavender,
            )
        }
        if (clip.isDemo) {
            StatusChip(text = AppStrings.t("ဒီမို", "DEMO"))
        }
    }
}


/** Time-of-day greeting + mockup headline (no invented user name). */
@Composable
private fun GreetingHeadline() {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val greeting = when (hour) {
        in 5..11 -> AppStrings.t("မင်္ဂလာနံနက်ခင်းပါ", "Good morning")
        in 12..16 -> AppStrings.t("မင်္ဂလာနေ့လယ်ခင်းပါ", "Good afternoon")
        in 17..21 -> AppStrings.t("မင်္ဂလာညနေခင်းပါ", "Good evening")
        else -> AppStrings.t("မင်္ဂလာညပါ", "Good night")
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = greeting,
            style = MaterialTheme.typography.bodyMedium,
            color = BrandLavender,
        )
        if (AppStrings.isMyanmar) {
            Text(
                text = "ဒီနေ့ ဘာကို recap လုပ်မလဲ?",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                ),
                color = AppText,
            )
        } else {
            Row {
                Text(
                    text = "What will you ",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = AppText,
                )
                Text(
                    text = "recap",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = BrandLavender,
                )
                Text(
                    text = " today?",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = AppText,
                )
            }
        }
        Text(
            text = AppStrings.t(
                "ဗီဒီယိုအရှည်တွေကို အကျဉ်းချုပ်၊ စာတန်းထိုး၊ " +
                    "အသံ အဖြစ် ပြောင်းပါ။",
                "Turn long videos into clear, shareable stories.",
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MutedText,
        )
    }
}

/**
 * Shown when the admin-set latest version is newer than the installed
 * one. Download opens the admin's APK link in the browser; Later
 * dismisses for this session and the next launch checks again.
 */
@Composable
private fun AppUpdateDialog(
    update: AppUpdate,
    onDownload: () -> Unit,
    onLater: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onLater,
        title = {
            Text(
                text = AppStrings.t(
                    "Version အသစ် ရပါပြီ",
                    "New version available",
                ),
            )
        },
        text = {
            Text(
                text = buildString {
                    append(
                        AppStrings.t(
                            "LinnClip ${update.latestVersionName} " +
                                "ထွက်ပါပြီ။ အသစ်ကို ဒေါင်းလုပ် လုပ်ပြီး " +
                                "install လုပ်ပါ။",
                            "LinnClip ${update.latestVersionName} is out. " +
                                "Download and install the new version.",
                        ),
                    )
                    val note = update.note?.takeIf { it.isNotBlank() }
                    if (note != null) {
                        append("\n\n")
                        append(note)
                    }
                },
            )
        },
        confirmButton = {
            TextButton(onClick = onDownload) {
                Text(text = AppStrings.t("ဒေါင်းလုပ် လုပ်မယ်", "Download"))
            }
        },
        dismissButton = {
            TextButton(onClick = onLater) {
                Text(text = AppStrings.t("နောက်မှ", "Later"))
            }
        },
    )
}
