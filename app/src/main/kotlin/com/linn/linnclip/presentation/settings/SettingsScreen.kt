package com.linn.linnclip.presentation.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.linn.linnclip.presentation.common.AppIcon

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linn.linnclip.domain.model.VoiceOption
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.BottomNavBar
import com.linn.linnclip.presentation.common.BottomTab
import com.linn.linnclip.presentation.common.DarkCard
import com.linn.linnclip.presentation.common.GradientButton
import com.linn.linnclip.presentation.common.OutlineButton
import com.linn.linnclip.presentation.common.VoiceCloneUiState
import com.linn.linnclip.presentation.common.cloneUnavailableMessage
import com.linn.linnclip.presentation.common.formatClock
import com.linn.linnclip.presentation.common.rememberVoiceCloneStatus
import com.linn.linnclip.presentation.common.IconChip
import com.linn.linnclip.presentation.common.RecordedVoiceSample
import com.linn.linnclip.presentation.common.VoiceRecorderController
import com.linn.linnclip.presentation.common.rememberVoicePreview
import com.linn.linnclip.presentation.common.rememberVoiceRecorder
import com.linn.linnclip.presentation.common.formatGrouped
import com.linn.linnclip.presentation.common.StatusChip
import com.linn.linnclip.presentation.common.formatMegabytes
import com.linn.linnclip.presentation.theme.AppGradientDiagonal
import com.linn.linnclip.presentation.theme.AppThemeState
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.ErrorRed
import com.linn.linnclip.presentation.theme.MutedText
import com.linn.linnclip.presentation.theme.NavyCard
import com.linn.linnclip.presentation.theme.NavyOutline
import com.linn.linnclip.presentation.theme.RecapGradient
import com.linn.linnclip.presentation.theme.SubtitlesGradient
import com.linn.linnclip.presentation.theme.TrimGradient
import com.linn.linnclip.presentation.theme.VoiceoverGradient
import com.linn.linnclip.presentation.theme.AppText
import com.linn.linnclip.presentation.theme.InsetSurface
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** Real on-device usage, read from the library files (never estimated). */
private data class StorageInfo(
    val recapCount: Int = 0,
    val recapBytes: Long = 0L,
    val subtitleBytes: Long = 0L,
    val voiceoverBytes: Long = 0L,
    val translateBytes: Long = 0L,
) {
    val totalBytes: Long
        get() = recapBytes + subtitleBytes + voiceoverBytes + translateBytes
}

private enum class SettingsDialog { THEME, LANGUAGE, VOICE, STORAGE, LOGOUT, DELETE_CLONE }

/** Settings groups: the main list plus one sub-screen per group. */
private enum class SettingsSection { MAIN, ACCOUNT, APPEARANCE, VOICE, PLANS, HELP, ABOUT }

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onSelectTab: (BottomTab) -> Unit,
    onOpenPlans: () -> Unit,
    onOpenPaymentHistory: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenFeedback: () -> Unit,
    onOpenDebug: () -> Unit,
    onOpenTutorial: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var voiceId by remember { mutableStateOf(SettingsPrefs.defaultVoiceId(context)) }
    val preview = rememberVoicePreview { id -> viewModel.voicePreviewFile(id) }
    val clone = rememberVoiceCloneStatus { viewModel.voiceCloneStatus() }
    val scope = rememberCoroutineScope()
    var cloneConsent by remember { mutableStateOf(false) }
    var cloneSample by remember { mutableStateOf<PickedAudioSample?>(null) }
    var cloneBusy by remember { mutableStateOf(false) }
    var cloneMessage by remember { mutableStateOf<String?>(null) }
    var cloneError by remember { mutableStateOf<String?>(null) }
    var cloneNotice by remember { mutableStateOf<String?>(null) }
    // In-app recording for the clone sample (Linn, 2026-12-27): record
    // here instead of needing a separate recorder app and file. The
    // finished recording feeds the same upload path as a picked file.
    val recorder = rememberVoiceRecorder()
    var recordedSample by remember { mutableStateOf(false) }

    val clonePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val sample = withContext(Dispatchers.IO) {
                    readPickedAudioSample(context, uri)
                }
                val problem = audioSampleError(sample)
                if (problem != null) {
                    cloneSample = null
                    cloneError = problem
                } else {
                    recorder.discardRecorded()
                    recordedSample = false
                    cloneSample = sample
                    cloneError = null
                    cloneMessage = null
                }
            }
        }
    }

    fun acceptRecording(sample: RecordedVoiceSample?) {
        if (sample == null || sample.durationMs < VoiceRecorderController.MIN_MS) {
            recorder.discardRecorded()
            recordedSample = false
            if (cloneSample?.displayName ==
                VoiceRecorderController.RECORDING_FILE_NAME
            ) {
                cloneSample = null
            }
            cloneError = AppStrings.t(
                "အသံသွင်းချိန် တိုလွန်းပါတယ်။ 30 စက္ကန့် အနည်းဆုံး သွင်းပါ။",
                "That recording is too short. Record at least 30 seconds.",
            )
            return
        }
        cloneSample = PickedAudioSample(
            uri = Uri.fromFile(sample.file).toString(),
            displayName = VoiceRecorderController.RECORDING_FILE_NAME,
            mimeType = "audio/mp4",
            sizeBytes = sample.file.length(),
            durationMs = sample.durationMs,
        )
        recordedSample = true
        cloneError = null
        cloneMessage = null
    }

    fun beginRecording() {
        preview.stop()
        cloneError = null
        cloneMessage = null
        recorder.onAutoStop = { sample -> acceptRecording(sample) }
        if (!recorder.startRecording(context)) {
            cloneError = AppStrings.t(
                "မိုက်ခရိုဖုန်း ဖွင့်မရပါ။ တခြား app က သုံးနေရင် ပိတ်ပြီး ပြန်ကြိုးစားပါ။",
                "Could not open the microphone. Close other apps using it and try again.",
            )
        }
    }

    val recordPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            beginRecording()
        } else {
            cloneError = AppStrings.t(
                "အသံသွင်းဖို့ မိုက်ခရိုဖုန်း ခွင့်ပြုချက် လိုပါတယ်။ " +
                    "ဖုန်း Settings မှာ LinnClip အတွက် ခွင့်ပြုပေးပါ။",
                "Microphone permission is needed to record. " +
                    "Allow it for LinnClip in your phone Settings.",
            )
        }
    }

    fun requestRecording() {
        if (cloneBusy || recorder.isRecording) return
        val granted = context.checkSelfPermission(
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            beginRecording()
        } else {
            try {
                recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } catch (error: Exception) {
                cloneError = AppStrings.t(
                    "မိုက်ခရိုဖုန်း ခွင့်ပြုချက် တောင်းမရပါ။",
                    "Could not request microphone permission.",
                )
            }
        }
    }

    // A clone default the server cannot honour falls back to an AI voice.
    LaunchedEffect(clone.loaded, clone.usable, voiceId) {
        if (clone.loaded && !clone.usable && voiceId == VoiceOption.CLONE_ID) {
            voiceId = VoiceOption.defaults.first().id
            SettingsPrefs.setDefaultVoiceId(context, voiceId)
            cloneNotice = cloneUnavailableMessage(clone.status)
        }
    }
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    // Current Settings group. Saveable so returning from Plans, Privacy
    // etc. lands back on the same sub-screen, not the main list.
    var sectionName by rememberSaveable { mutableStateOf(SettingsSection.MAIN.name) }
    val section = SettingsSection.entries.firstOrNull { it.name == sectionName }
        ?: SettingsSection.MAIN
    BackHandler(enabled = section != SettingsSection.MAIN) {
        preview.stop()
        if (recorder.isRecording) {
            acceptRecording(recorder.stopRecording())
        }
        recorder.stopPlayback()
        sectionName = SettingsSection.MAIN.name
    }
    // Switching to another Settings group mid-recording finalizes the
    // take the same way the Stop button does; the microphone is never
    // left running behind another screen.
    LaunchedEffect(section) {
        if (section != SettingsSection.VOICE && recorder.isRecording) {
            acceptRecording(recorder.stopRecording())
        }
        if (section != SettingsSection.VOICE) {
            recorder.stopPlayback()
        }
    }
    var storage by remember { mutableStateOf(StorageInfo()) }
    var idCopied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(Unit) {
        storage = withContext(Dispatchers.IO) { readStorageInfo(context.filesDir) }
    }

    // Fresh plan + balance every time Settings is entered.
    LaunchedEffect(Unit) { viewModel.refreshAccount() }

    val selectedVoice = if (voiceId == VoiceOption.CLONE_ID) {
        VoiceOption.clone
    } else {
        VoiceOption.defaults.firstOrNull { it.id == voiceId }
            ?: VoiceOption.defaults.first()
    }
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()
    }

    AppScaffold(
        title = when (section) {
            SettingsSection.MAIN -> ""
            SettingsSection.ACCOUNT -> AppStrings.t("အကောင့်", "Account")
            SettingsSection.APPEARANCE -> AppStrings.t("အသွင်အပြင်", "Appearance")
            SettingsSection.VOICE -> AppStrings.t("အသံ", "Voice")
            SettingsSection.PLANS -> AppStrings.t("Plans နဲ့ Credits", "Plans & Credits")
            SettingsSection.HELP -> AppStrings.t("အကူအညီ", "Help")
            SettingsSection.ABOUT -> AppStrings.t("LinnClip အကြောင်း", "About LinnClip")
        },
        onBack = if (section == SettingsSection.MAIN) {
            null
        } else {
            {
                preview.stop()
                sectionName = SettingsSection.MAIN.name
            }
        },
        bottomBar = {
            BottomNavBar(
                selected = BottomTab.SETTINGS,
                onSelect = { tab ->
                    if (tab == BottomTab.SETTINGS) {
                        preview.stop()
                        sectionName = SettingsSection.MAIN.name
                    } else {
                        onSelectTab(tab)
                    }
                },
            )
        },
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (section) {
                SettingsSection.MAIN -> {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = AppStrings.t("ဆက်တင်", "Settings"),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = AppText,
                )
                Text(
                    text = AppStrings.t(
                        "သင့်အကောင့်နဲ့ ရွေးချယ်မှုများ",
                        "Your account and preferences",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            }

            DarkCard {
                Column {
                    SettingsRow(
                        symbol = "👤",
                        iconBrush = RecapGradient,
                        title = AppStrings.t("အကောင့်", "Account"),
                        subtitle = AppStrings.t("Profile၊ သိုလှောင်မှုနဲ့ ထွက်ရန်", "Profile, storage and logout"),
                        trailing = null,
                        onClick = { sectionName = SettingsSection.ACCOUNT.name },
                    )
                    SettingsDivider()
                    SettingsRow(
                        symbol = "✨",
                        iconBrush = VoiceoverGradient,
                        title = AppStrings.t("အသွင်အပြင်", "Appearance"),
                        subtitle = AppStrings.t("Theme နဲ့ ဘာသာစကား", "Theme and language"),
                        trailing = themeModeLabel(AppThemeState.mode),
                        onClick = { sectionName = SettingsSection.APPEARANCE.name },
                    )
                    SettingsDivider()
                    SettingsRow(
                        symbol = "🎙",
                        iconBrush = VoiceoverGradient,
                        title = AppStrings.t("အသံ", "Voice"),
                        subtitle = AppStrings.t("AI အသံနဲ့ ကိုယ့်အသံ", "AI voice and my voice"),
                        trailing = null,
                        onClick = { sectionName = SettingsSection.VOICE.name },
                    )
                    SettingsDivider()
                    SettingsRow(
                        symbol = "🪙",
                        iconBrush = RecapGradient,
                        title = AppStrings.t("Plans နဲ့ Credits", "Plans & Credits"),
                        subtitle = state.account?.let { account ->
                            "${account.planDisplayName} · " +
                                "${formatGrouped(account.credits)} credits"
                        } ?: AppStrings.t(
                            "Plan ဝယ်မယ်၊ credits ဖြည့်မယ်",
                            "Subscribe or top up credits",
                        ),
                        trailing = null,
                        onClick = { sectionName = SettingsSection.PLANS.name },
                    )
                    SettingsDivider()
                    SettingsRow(
                        symbol = "💬",
                        iconBrush = SubtitlesGradient,
                        title = AppStrings.t("အကူအညီ", "Help"),
                        subtitle = AppStrings.t("အသုံးပြုနည်း၊ မူဝါဒနဲ့ အကြံပြုချက်", "Tutorial, policy and feedback"),
                        trailing = null,
                        onClick = { sectionName = SettingsSection.HELP.name },
                    )
                    SettingsDivider()
                    SettingsRow(
                        symbol = "ℹ",
                        iconBrush = TrimGradient,
                        title = AppStrings.t("LinnClip အကြောင်း", "About LinnClip"),
                        subtitle = versionName?.let {
                            AppStrings.t("ဗားရှင်း $it", "Version $it")
                        } ?: "com.linn.linnclip",
                        trailing = null,
                        onClick = { sectionName = SettingsSection.ABOUT.name },
                    )
                }
            }

                }
                SettingsSection.ACCOUNT -> {
            // Profile glass card: real Name + @username captured by the
            // login bot, and the public LinnClip ID — the raw Telegram
            // ID is never shown. Older accounts have no stored name
            // until their next login; the card says so honestly.
            DarkCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(InsetSurface)
                                .border(2.dp, AppGradientDiagonal, CircleShape),
                        ) {
                            AppIcon(symbol = "👤", size = 24.dp, tint = AppText)
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = state.account?.name
                                    ?: state.account?.username?.let { "@$it" }
                                    ?: AppStrings.t(
                                        "Telegram အကောင့်", "Telegram Account",
                                    ),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = AppText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (state.account?.name != null &&
                                state.account?.username != null
                            ) {
                                Text(
                                    text = "@${state.account?.username}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = BrandLavender,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            val linnclipId = state.account?.linnclipId
                            if (linnclipId != null) {
                                Text(
                                    text = if (idCopied) {
                                        AppStrings.t(
                                            "LinnClip ID: $linnclipId · ကူးပြီး",
                                            "LinnClip ID: $linnclipId · Copied",
                                        )
                                    } else {
                                        "LinnClip ID: $linnclipId"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = BrandLavender,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable {
                                        clipboard.setText(
                                            AnnotatedString(linnclipId),
                                        )
                                        idCopied = true
                                    },
                                )
                            } else if (state.account != null &&
                                state.account?.name == null
                            ) {
                                // Account from before profile capture:
                                // honest note, fixed at next login.
                                Text(
                                    text = AppStrings.t(
                                        "နာမည် ပြဖို့ bot မှာ /login ပြန်လုပ်ပါ",
                                        "Log in again in the bot to show your name",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedText,
                                )
                            }
                        }
                        if (state.telegramId != null) {
                            StatusChip(text = AppStrings.t("ဝင်ထားပြီး", "Logged in"))
                        }
                    }
                }
            }

            DarkCard {
                Column {
                    SettingsRow(
                        symbol = "💾",
                        iconBrush = SubtitlesGradient,
                        title = AppStrings.t("သိုလှောင်မှု", "Storage"),
                        subtitle = AppStrings.t(
                            "Recap ${storage.recapCount} ခု၊ ဒီဖုန်းထဲမှာ " +
                                formatMegabytes(storage.totalBytes),
                            "${storage.recapCount} recaps, " +
                                "${formatMegabytes(storage.totalBytes)} on this device",
                        ),
                        trailing = null,
                        onClick = { dialog = SettingsDialog.STORAGE },
                    )
                }
            }

            // Logout: red row, always confirmed first.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(ErrorRed.copy(alpha = 0.08f))
                    .border(1.dp, ErrorRed.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                    .clickable { dialog = SettingsDialog.LOGOUT }
                    .padding(16.dp),
            ) {
                IconChip(
                    symbol = "↩",
                    brush = Brush.linearGradient(
                        listOf(Color(0xFFE11D48), Color(0xFF9F1239)),
                    ),
                    size = 48.dp,
                )
                Text(
                    text = AppStrings.t("ထွက်မယ်", "Logout"),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = ErrorRed,
                    modifier = Modifier.weight(1f),
                )
                AppIcon(symbol = "›", size = 24.dp, tint = ErrorRed)
            }

                }
                SettingsSection.APPEARANCE -> {
            DarkCard {
                Column {
                    SettingsRow(
                        symbol = "✨",
                        iconBrush = VoiceoverGradient,
                        title = AppStrings.t("Theme", "Theme"),
                        subtitle = AppStrings.t("အလင်း၊ အမှောင် သို့မဟုတ် ဖုန်းအတိုင်း", "Light, dark or system"),
                        trailing = themeModeLabel(AppThemeState.mode),
                        onClick = { dialog = SettingsDialog.THEME },
                    )
                    SettingsDivider()
                    SettingsRow(
                        symbol = "🌐",
                        iconBrush = RecapGradient,
                        title = AppStrings.t("ဘာသာစကား", "Language"),
                        subtitle = AppStrings.t("App ဘာသာစကား", "App language"),
                        trailing = if (AppStrings.isMyanmar) "မြန်မာ" else "English",
                        onClick = { dialog = SettingsDialog.LANGUAGE },
                    )
                }
            }

                }
                SettingsSection.VOICE -> {
            DarkCard {
                Column {
                    SettingsRow(
                        symbol = "🎙",
                        iconBrush = VoiceoverGradient,
                        title = AppStrings.t("ပုံသေ အသံ", "Default voice"),
                        subtitle = voiceLabel(selectedVoice),
                        trailing = null,
                        onClick = { dialog = SettingsDialog.VOICE },
                    )
                }
            }

            // Own voice (clone): upload a sample, see its real status,
            // or delete it. The clone is only pickable once the server
            // says it is ready; until then the status says so honestly.
            Text(
                text = AppStrings.t("ကိုယ့်အသံ", "MY VOICE"),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                ),
                color = MutedText,
            )
            DarkCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        IconChip(
                            symbol = "🎙",
                            brush = VoiceoverGradient,
                            size = 52.dp,
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = AppStrings.cloneVoiceLabel(),
                                style = MaterialTheme.typography.titleMedium,
                                color = AppText,
                            )
                            Text(
                                text = cloneSectionStatus(clone),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedText,
                            )
                        }
                        if (clone.usable) {
                            StatusChip(
                                text = AppStrings.t("အဆင်သင့်", "Ready"),
                            )
                        }
                    }
                    Text(
                        text = AppStrings.t(
                            "ကိုယ့်အသံနမူနာ 30 စက္ကန့် မှ 3 မိနစ် အထိ " +
                                "MP3, WAV, M4A, OGG ဖိုင် တင်နိုင်ပါတယ်။ " +
                                "Recap နဲ့ Voiceover မှာ ကိုယ့်အသံကို ရွေးနိုင်ပါမယ်။",
                            "Upload a 30-second to 3-minute sample of your " +
                                "own voice (MP3, WAV, M4A or OGG) to use it " +
                                "in Recap and Voiceover.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                    )
                    if (recorder.isRecording) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(ErrorRed),
                            )
                            Text(
                                text = AppStrings.t("သွင်းနေပါတယ်", "Recording") +
                                    "  " +
                                    formatClock(recorder.elapsedMs / 1000) +
                                    " / " +
                                    formatClock(
                                        VoiceRecorderController.MAX_MS / 1000,
                                    ),
                                style = MaterialTheme.typography.titleMedium,
                                color = AppText,
                            )
                        }
                        // Live microphone level bars.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp),
                        ) {
                            for (barIndex in 0 until 28) {
                                val phase = ((barIndex * 37) % 10) / 10f
                                val barFraction = (0.12f +
                                    recorder.level * (0.35f + phase * 0.65f))
                                    .coerceIn(0.12f, 1f)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height((36f * barFraction).dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(
                                            if (recorder.elapsedMs >=
                                                VoiceRecorderController.MIN_MS
                                            ) {
                                                BrandLavender
                                            } else {
                                                ErrorRed
                                            },
                                        ),
                                )
                            }
                        }
                        Text(
                            text = if (recorder.elapsedMs <
                                VoiceRecorderController.MIN_MS
                            ) {
                                AppStrings.t(
                                    "အနည်းဆုံး 30 စက္ကန့် သွင်းပါ။ " +
                                        "စကားကို ပုံမှန်အသံနဲ့ ပြောပါ။",
                                    "Record at least 30 seconds. " +
                                        "Speak in your normal voice.",
                                )
                            } else {
                                AppStrings.t(
                                    "ရပါပြီ။ 3 မိနစ်မှာ အလိုအလျောက် ရပ်ပါမယ်။",
                                    "Long enough. It stops by itself at 3 minutes.",
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedText,
                        )
                        GradientButton(
                            text = AppStrings.t(
                                "ရပ်မယ်",
                                "Stop recording",
                            ),
                            onClick = {
                                acceptRecording(recorder.stopRecording())
                            },
                        )
                    } else {
                        OutlineButton(
                            text = AppStrings.t(
                                "🎙 အသံသွင်းမယ်",
                                "🎙 Record my voice",
                            ),
                            onClick = { requestRecording() },
                        )
                    }
                    if (recordedSample && !recorder.isRecording &&
                        recorder.recorded != null
                    ) {
                        if (recorder.isPlaying) {
                            LinearProgressIndicator(
                                progress = { recorder.playProgress },
                                modifier = Modifier.fillMaxWidth(),
                                color = BrandLavender,
                                trackColor = BrandLavender.copy(alpha = 0.2f),
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                OutlineButton(
                                    text = if (recorder.isPlaying) {
                                        AppStrings.t("ရပ်မယ်", "Stop")
                                    } else {
                                        AppStrings.t(
                                            "နားထောင်မယ်",
                                            "Play recording",
                                        )
                                    },
                                    onClick = {
                                        if (!cloneBusy) {
                                            preview.stop()
                                            recorder.togglePlayback()
                                        }
                                    },
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                OutlineButton(
                                    text = AppStrings.t(
                                        "ပြန်သွင်းမယ်",
                                        "Re-record",
                                    ),
                                    onClick = {
                                        if (!cloneBusy) requestRecording()
                                    },
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                if (!cloneBusy) {
                                    recorder.discardRecorded()
                                    recordedSample = false
                                    cloneSample = null
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = AppStrings.t(
                                    "သွင်းထားတာ ဖျက်မယ်",
                                    "Delete recording",
                                ),
                                color = ErrorRed,
                            )
                        }
                    }
                    cloneSample?.let { sample ->
                        Text(
                            text = sample.displayName + if (sample.durationMs > 0L) {
                                " · " + formatClock(sample.durationMs / 1000)
                            } else {
                                ""
                            } + " · " + formatMegabytes(sample.sizeBytes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !cloneBusy) {
                                cloneConsent = !cloneConsent
                            },
                    ) {
                        Checkbox(
                            checked = cloneConsent,
                            onCheckedChange = { cloneConsent = it },
                            enabled = !cloneBusy,
                            colors = CheckboxDefaults.colors(
                                checkedColor = BrandLavender,
                                uncheckedColor = MutedText,
                                checkmarkColor = Color.White,
                            ),
                        )
                        Text(
                            text = AppStrings.t(
                                "ဒါ ကျွန်တော့်/ကျွန်မ ကိုယ်ပိုင်အသံ အစစ်ဖြစ်ပြီး " +
                                    "ကိုယ့်အသံ clone လုပ်ရန် သဘောတူပါတယ်။ " +
                                    "သူများအသံ မဟုတ်ပါ။",
                                "This is my own voice and I agree to clone " +
                                    "it. It is not someone else's voice.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = AppText,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlineButton(
                        text = if (cloneSample == null) {
                            AppStrings.t(
                                "အသံဖိုင် ရွေးမယ်",
                                "Choose audio file",
                            )
                        } else {
                            AppStrings.t(
                                "အသံဖိုင် ပြောင်းရွေးမယ်",
                                "Choose a different file",
                            )
                        },
                        onClick = {
                            if (!cloneBusy && !recorder.isRecording) {
                                recorder.stopPlayback()
                                clonePicker.launch(arrayOf("audio/*"))
                            }
                        },
                    )
                    GradientButton(
                        text = if (cloneBusy) {
                            AppStrings.t("တင်နေပါတယ်…", "Uploading…")
                        } else {
                            AppStrings.t("ကိုယ့်အသံ တင်မယ်", "Upload my voice")
                        },
                        onClick = {
                            val sample = cloneSample
                            if (sample != null && cloneConsent && !cloneBusy) {
                                cloneBusy = true
                                cloneError = null
                                cloneMessage = null
                                scope.launch {
                                    try {
                                        val returned = viewModel.uploadVoiceClone(
                                            sampleUri = sample.uri,
                                            fileName = sample.displayName,
                                            mimeType = sample.mimeType,
                                            fileSizeBytes = sample.sizeBytes,
                                        )
                                        returned?.let { clone.apply(it) }
                                        clone.reload { viewModel.voiceCloneStatus() }
                                        cloneSample = null
                                        recordedSample = false
                                        recorder.discardRecorded()
                                        cloneConsent = false
                                        cloneMessage = AppStrings.t(
                                            "ကိုယ့်အသံ တင်ပြီးပါပြီ။",
                                            "Your voice sample is uploaded.",
                                        )
                                    } catch (error: CancellationException) {
                                        throw error
                                    } catch (error: Exception) {
                                        cloneError =
                                            AppStrings.errorText(error.message)
                                    } finally {
                                        cloneBusy = false
                                    }
                                }
                            }
                        },
                        enabled = cloneSample != null && cloneConsent && !cloneBusy &&
                            !recorder.isRecording,
                    )
                    if (clone.status?.hasSample == true) {
                        TextButton(
                            onClick = { if (!cloneBusy) dialog = SettingsDialog.DELETE_CLONE },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = AppStrings.t(
                                    "ကိုယ့်အသံ ဖျက်မယ်",
                                    "Delete my voice",
                                ),
                                color = ErrorRed,
                            )
                        }
                    }
                    cloneNotice?.let { notice ->
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    cloneMessage?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandLavender,
                        )
                    }
                    cloneError?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

                }
                SettingsSection.PLANS -> {
            DarkCard {
                Column {
                    SettingsRow(
                        symbol = "🪙",
                        iconBrush = RecapGradient,
                        title = AppStrings.t("Plans နဲ့ Credits", "Plans & Credits"),
                        subtitle = state.account?.let { account ->
                            "${account.planDisplayName} · " +
                                "${formatGrouped(account.credits)} credits"
                        } ?: AppStrings.t(
                            "Plan ဝယ်မယ်၊ credits ဖြည့်မယ်",
                            "Subscribe or top up credits",
                        ),
                        trailing = null,
                        onClick = onOpenPlans,
                    )
                    SettingsDivider()
                    SettingsRow(
                        symbol = "🧾",
                        iconBrush = SubtitlesGradient,
                        title = AppStrings.t("ငွေပေးချေမှု မှတ်တမ်း", "Payment History"),
                        subtitle = AppStrings.t(
                            "ငွေပေးချေမှုများနဲ့ အခြေအနေ",
                            "Your payments and their status",
                        ),
                        trailing = null,
                        onClick = onOpenPaymentHistory,
                    )
                }
            }

                }
                SettingsSection.HELP -> {
            DarkCard {
                Column {
                    SettingsRow(
                        symbol = "ℹ",
                        iconBrush = SubtitlesGradient,
                        title = AppStrings.t("အသုံးပြုနည်း", "Tutorial"),
                        subtitle = AppStrings.t(
                            "LinnClip သုံးနည်း ပြန်ကြည့်မယ်",
                            "See how LinnClip works again",
                        ),
                        trailing = null,
                        onClick = onOpenTutorial,
                    )
                    SettingsDivider()
                    SettingsRow(
                        symbol = "🛡",
                        iconBrush = RecapGradient,
                        title = AppStrings.t("ကိုယ်ရေးအချက်အလက် မူဝါဒ", "Privacy Policy"),
                        subtitle = AppStrings.t(
                            "အချက်အလက် အသုံးပြုပုံ",
                            "How your data is used",
                        ),
                        trailing = null,
                        onClick = onOpenPrivacyPolicy,
                    )
                    SettingsDivider()
                    SettingsRow(
                        symbol = "💬",
                        iconBrush = VoiceoverGradient,
                        title = AppStrings.t("အကြံပြုချက်", "Feedback"),
                        subtitle = AppStrings.t(
                            "အမှား / အကြံပြုချက် ပို့မယ်",
                            "Report a bug or suggest an idea",
                        ),
                        trailing = null,
                        onClick = onOpenFeedback,
                    )
                    SettingsDivider()
                    SettingsRow(
                        symbol = "🐞",
                        iconBrush = TrimGradient,
                        title = AppStrings.t("Debug", "Debug"),
                        subtitle = AppStrings.t(
                            "Version, server နဲ့ error မှတ်တမ်း",
                            "Version, server and error log",
                        ),
                        trailing = null,
                        onClick = onOpenDebug,
                    )
                }
            }

                }
                SettingsSection.ABOUT -> {
            DarkCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "LinnClip",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = AppText,
                    )
                    Text(
                        text = AppStrings.t(
                            "Video recap၊ စာတန်းထိုး နဲ့ AI voiceover " +
                                "လုပ်ပေးတဲ့ app ပါ။ Processing ကို server မှာ " +
                                "လုပ်ပြီး ရလဒ်ကို ဒီဖုန်းထဲ သိမ်းပါတယ်။",
                            "AI video recaps, subtitles and voiceover. " +
                                "Processing runs on the server; results are " +
                                "saved on this device.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                    )
                    StorageLine(
                        AppStrings.t("ဘာသာစကားများ", "Languages"),
                        "မြန်မာ · English · ไทย · 日本語",
                    )
                    StorageLine(AppStrings.t("Package အမည်", "Package"), "com.linn.linnclip")
                    if (versionName != null) {
                        StorageLine(AppStrings.t("ဗားရှင်း", "Version"), versionName)
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            ) {
                Text(
                    text = "LinnClip",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = AppText,
                )
                Text(
                    text = AppStrings.t(
                    "ဗီဒီယို အကျဉ်းချုပ်၊ ပုံစံအသစ်နဲ့။",
                    "Video Recaps, Reimagined.",
                ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                )
            }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    when (dialog) {
        SettingsDialog.THEME -> AlertDialog(
            onDismissRequest = { dialog = null },
            containerColor = NavyCard,
            title = { Text(AppStrings.t("Theme", "Theme"), color = AppText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ChoiceRow(
                        label = AppStrings.t("အလင်း", "Light"),
                        selected = AppThemeState.mode == AppThemeState.MODE_LIGHT,
                        onClick = {
                            AppThemeState.updateMode(AppThemeState.MODE_LIGHT)
                            SettingsPrefs.setThemeMode(
                                context,
                                SettingsPrefs.THEME_LIGHT,
                            )
                            dialog = null
                        },
                    )
                    ChoiceRow(
                        label = AppStrings.t("အမှောင်", "Dark"),
                        selected = AppThemeState.mode == AppThemeState.MODE_DARK,
                        onClick = {
                            AppThemeState.updateMode(AppThemeState.MODE_DARK)
                            SettingsPrefs.setThemeMode(
                                context,
                                SettingsPrefs.THEME_DARK,
                            )
                            dialog = null
                        },
                    )
                    ChoiceRow(
                        label = AppStrings.t("ဖုန်းဆက်တင်အတိုင်း", "System"),
                        selected = AppThemeState.mode == AppThemeState.MODE_SYSTEM,
                        onClick = {
                            AppThemeState.updateMode(AppThemeState.MODE_SYSTEM)
                            SettingsPrefs.setThemeMode(
                                context,
                                SettingsPrefs.THEME_SYSTEM,
                            )
                            dialog = null
                        },
                    )
                    Text(
                        text = AppStrings.t(
                            "ရွေးလိုက်တာနဲ့ app တစ်ခုလုံး ချက်ချင်း " +
                                "ပြောင်းသွားပါမယ်။",
                            "The whole app switches right away.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { dialog = null }) {
                    Text(AppStrings.t("ပိတ်မယ်", "Close"), color = BrandLavender)
                }
            },
        )

        SettingsDialog.LANGUAGE -> AlertDialog(
            onDismissRequest = { dialog = null },
            containerColor = NavyCard,
            title = { Text(AppStrings.t("ဘာသာစကား", "Language"), color = AppText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ChoiceRow(
                        label = "မြန်မာ",
                        selected = AppStrings.isMyanmar,
                        onClick = {
                            AppStrings.setLanguage(
                                context,
                                SettingsPrefs.LANGUAGE_MYANMAR,
                            )
                            dialog = null
                        },
                    )
                    ChoiceRow(
                        label = "English",
                        selected = !AppStrings.isMyanmar,
                        onClick = {
                            AppStrings.setLanguage(
                                context,
                                SettingsPrefs.LANGUAGE_ENGLISH,
                            )
                            dialog = null
                        },
                    )
                    Text(
                        text = AppStrings.t(
                            "ရွေးလိုက်တာနဲ့ app တစ်ခုလုံး ချက်ချင်း " +
                                "ပြောင်းသွားပါမယ်။",
                            "The whole app switches right away.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    preview.stop()
                    dialog = null
                }) {
                    Text(AppStrings.t("ပိတ်မယ်", "Close"), color = BrandLavender)
                }
            },
        )

        SettingsDialog.VOICE -> AlertDialog(
            onDismissRequest = {
                preview.stop()
                dialog = null
            },
            containerColor = NavyCard,
            title = {
                Text(
                    AppStrings.t("ပုံသေ အသံ", "Default voice"),
                    color = AppText,
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                ) {
                    VoiceOption.defaults.forEach { voice ->
                        ChoiceRow(
                            label = voiceLabel(voice),
                            selected = voice.id == voiceId,
                            status = preview.badgeFor(voice.id, "▶"),
                            progress = if (preview.playingId == voice.id) preview.progress else null,
                            onClick = {
                                voiceId = voice.id
                                SettingsPrefs.setDefaultVoiceId(context, voice.id)
                                preview.toggle(voice.id)
                            },
                        )
                    }
                    ChoiceRow(
                        label = AppStrings.cloneVoiceLabel(),
                        selected = voiceId == VoiceOption.CLONE_ID,
                        status = "🎙",
                        onClick = {
                            if (clone.usable) {
                                cloneNotice = null
                                voiceId = VoiceOption.CLONE_ID
                                SettingsPrefs.setDefaultVoiceId(
                                    context,
                                    VoiceOption.CLONE_ID,
                                )
                            } else {
                                if (voiceId == VoiceOption.CLONE_ID) {
                                    voiceId = VoiceOption.defaults.first().id
                                    SettingsPrefs.setDefaultVoiceId(
                                        context,
                                        voiceId,
                                    )
                                }
                                cloneNotice =
                                    cloneUnavailableMessage(clone.status)
                            }
                        },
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
                    Text(
                        text = AppStrings.t(
                            "အသံကို နှိပ်ရင် နမူနာ ကြားရပါမယ်။ ရွေးထားတဲ့ အသံကို ဒီဖုန်းမှာ သိမ်းထားပါမယ်။",
                            "Tap a voice to hear a sample. Your choice is saved on this device.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { dialog = null }) {
                    Text(AppStrings.t("ပိတ်မယ်", "Close"), color = BrandLavender)
                }
            },
        )

        SettingsDialog.STORAGE -> AlertDialog(
            onDismissRequest = { dialog = null },
            containerColor = NavyCard,
            title = { Text(AppStrings.t("သိုလှောင်မှု", "Storage"), color = AppText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StorageLine(
                        AppStrings.t("Recap video များ", "Recap videos"),
                        "${storage.recapCount} · ${formatMegabytes(storage.recapBytes)}",
                    )
                    StorageLine(
                        AppStrings.t("စာတန်းထိုး file များ", "Subtitle files"),
                        formatMegabytes(storage.subtitleBytes),
                    )
                    StorageLine(
                        AppStrings.t("Voiceover video များ", "Voiceover videos"),
                        formatMegabytes(storage.voiceoverBytes),
                    )
                    StorageLine(
                        AppStrings.t("ဘာသာပြန် file များ", "Translate files"),
                        formatMegabytes(storage.translateBytes),
                    )
                    StorageLine(
                        AppStrings.t("စုစုပေါင်း", "Total on this device"),
                        formatMegabytes(storage.totalBytes),
                    )
                    Text(
                        text = AppStrings.t(
                            "File များက ဒီဖုန်းထဲမှာပဲ ရှိပါတယ်။ " +
                                "နေရာလွတ်ချင်ရင် Library ကနေ ဖျက်ပါ။",
                            "Files live only on this device. " +
                                "Delete from Library to free space.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { dialog = null }) {
                    Text(AppStrings.t("ပိတ်မယ်", "Close"), color = BrandLavender)
                }
            },
        )

        SettingsDialog.LOGOUT -> AlertDialog(
            onDismissRequest = { dialog = null },
            containerColor = NavyCard,
            title = { Text(AppStrings.t("ထွက်မှာလား?", "Log out?"), color = AppText) },
            text = {
                Text(
                    text = AppStrings.t(
                        "ဒီဖုန်းက session ကို ဖျက်ပါမယ်။ " +
                            "@Linncliploginbot က code အသစ်နဲ့ " +
                            "အချိန်မရွေး ပြန်ဝင်နိုင်ပါတယ်။",
                        "This removes the session from this device. " +
                            "You can log in again any time with a new code " +
                            "from @Linncliploginbot.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        dialog = null
                        viewModel.logout()
                    },
                ) {
                    Text(AppStrings.t("ထွက်မယ်", "Logout"), color = ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { dialog = null }) {
                    Text(AppStrings.t("မထွက်တော့ဘူး", "Cancel"), color = BrandLavender)
                }
            },
        )

        SettingsDialog.DELETE_CLONE -> AlertDialog(
            onDismissRequest = { dialog = null },
            containerColor = NavyCard,
            title = {
                Text(
                    AppStrings.t("ကိုယ့်အသံ ဖျက်မှာလား?", "Delete my voice?"),
                    color = AppText,
                )
            },
            text = {
                Text(
                    text = AppStrings.t(
                        "တင်ထားတဲ့ အသံနမူနာကို server ကနေ ဖျက်ပါမယ်။ " +
                            "နောက်မှ အသစ် ပြန်တင်နိုင်ပါတယ်။",
                        "Your uploaded voice sample will be deleted from " +
                            "the server. You can upload a new one later.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        dialog = null
                        if (!cloneBusy) {
                            cloneBusy = true
                            cloneError = null
                            cloneMessage = null
                            scope.launch {
                                try {
                                    val returned = viewModel.deleteVoiceClone()
                                    returned?.let { clone.apply(it) }
                                    clone.reload { viewModel.voiceCloneStatus() }
                                    if (voiceId == VoiceOption.CLONE_ID) {
                                        voiceId = VoiceOption.defaults.first().id
                                        SettingsPrefs.setDefaultVoiceId(
                                            context,
                                            voiceId,
                                        )
                                    }
                                    cloneMessage = AppStrings.t(
                                        "ကိုယ့်အသံ ဖျက်ပြီးပါပြီ။",
                                        "Your voice sample is deleted.",
                                    )
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Exception) {
                                    cloneError =
                                        AppStrings.errorText(error.message)
                                } finally {
                                    cloneBusy = false
                                }
                            }
                        }
                    },
                ) {
                    Text(
                        AppStrings.t("ဖျက်မယ်", "Delete"),
                        color = ErrorRed,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { dialog = null }) {
                    Text(
                        AppStrings.t("မဖျက်တော့ဘူး", "Cancel"),
                        color = BrandLavender,
                    )
                }
            },
        )

        null -> Unit
    }
}

/** Current theme choice in the selected language only. */
private fun themeModeLabel(mode: String): String = when (mode) {
    AppThemeState.MODE_LIGHT -> AppStrings.t("အလင်း", "Light")
    AppThemeState.MODE_DARK -> AppStrings.t("အမှောင်", "Dark")
    else -> AppStrings.t("ဖုန်းအတိုင်း", "System")
}

/** One preference row: gradient icon chip, title + subtitle, trailing value. */
@Composable
private fun SettingsRow(
    symbol: String,
    iconBrush: Brush,
    title: String,
    subtitle: String,
    trailing: String?,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
    ) {
        IconChip(symbol = symbol, brush = iconBrush, size = 52.dp)
        Column(
            verticalArrangement = Arrangement.spacedBy(1.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = AppText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.bodyMedium,
                color = AppText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AppIcon(symbol = "›", size = 24.dp, tint = MutedText)
    }
}

@Composable
private fun SettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 66.dp, top = 8.dp, bottom = 8.dp)
            .height(1.dp)
            .background(NavyOutline.copy(alpha = 0.6f)),
    )
}

/** Selectable row inside a dialog, with a check on the current choice. */
@Composable
private fun ChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    status: String? = null,
    progress: Float? = null,
) {
  Column {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) BrandLavender.copy(alpha = 0.16f) else Color.Transparent,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = AppText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (status != null) {
            Text(
                text = status,
                style = MaterialTheme.typography.titleMedium,
                color = BrandLavender,
                textAlign = TextAlign.End,
            )
        }
        if (selected) {
            AppIcon(symbol = "✓", size = 24.dp, tint = BrandLavender)
        }
    }
    if (progress != null) {
        LinearProgressIndicator(
            progress = { progress },
            color = BrandLavender,
            trackColor = BrandLavender.copy(alpha = 0.2f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(50)),
        )
    }
  }
}

@Composable
private fun StorageLine(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MutedText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = AppText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Counts saved recaps from the library index and sums the real bytes of
 * LinnClip's on-device folders. Folder/file names mirror the DI container.
 */
private fun readStorageInfo(filesDir: File): StorageInfo {
    val recapCount = runCatching {
        val index = File(filesDir, "recap_library.json")
        if (index.exists()) JSONArray(index.readText()).length() else 0
    }.getOrDefault(0)
    return StorageInfo(
        recapCount = recapCount,
        recapBytes = folderBytes(File(filesDir, "recap_videos")),
        subtitleBytes = folderBytes(File(filesDir, "subtitles")),
        voiceoverBytes = folderBytes(File(filesDir, "voiceover")),
        translateBytes = folderBytes(File(filesDir, "translate")),
    )
}

private fun folderBytes(dir: File): Long {
    val files = dir.listFiles() ?: return 0L
    var total = 0L
    for (file in files) {
        total += if (file.isDirectory) folderBytes(file) else file.length()
    }
    return total
}

/**
 * VoiceOption.label in the domain model is bilingual; map by id so the
 * Settings rows show one language only.
 */
private fun voiceLabel(voice: VoiceOption): String = voice.label

/** Status line for the own-voice section: none / ready / not configured. */
private fun cloneSectionStatus(clone: VoiceCloneUiState): String {
    val status = clone.status
    return when {
        !clone.loaded -> AppStrings.t("စစ်နေပါတယ်…", "Checking…")
        status?.usable == true ->
            AppStrings.t("အဆင်သင့် — ကိုယ့်အသံ သုံးနိုင်ပါပြီ", "Ready to use")
        status == null -> AppStrings.t(
            "အခြေအနေ စစ်မရပါ။ Internet စစ်ပြီး ပြန်ဝင်ကြည့်ပါ။",
            "Could not check the status. Check your connection.",
        )
        status.hasSample && !status.cloneConfigured -> AppStrings.t(
            "နမူနာ တင်ထားပြီး — admin ပြင်ဆင်နေသည်",
            "Sample uploaded — being set up by the admin",
        )
        status.hasSample -> AppStrings.t(
            "နမူနာ တင်ထားပြီး — အဆင်မသင့်သေးပါ",
            "Sample uploaded — not ready yet",
        )
        !status.cloneConfigured -> AppStrings.t(
            "နမူနာ မရှိသေးပါ — admin ပြင်ဆင်နေသည်",
            "No sample yet — being set up by the admin",
        )
        else -> AppStrings.t("နမူနာ မရှိသေးပါ", "No sample yet")
    }
}

/** Audio file picked for the own-voice sample, with real metadata. */
private data class PickedAudioSample(
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    /** 0 when the duration could not be read on this device. */
    val durationMs: Long,
)

/** Name/size/mime/duration of a picked audio file, read like videos are. */
private fun readPickedAudioSample(context: Context, uri: Uri): PickedAudioSample {
    val resolver = context.contentResolver
    var displayName = "voice-sample.mp3"
    var sizeBytes = 0L
    runCatching {
        resolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                displayName = cursor.getString(0) ?: displayName
                if (!cursor.isNull(1)) sizeBytes = cursor.getLong(1)
            }
        }
    }
    val retriever = MediaMetadataRetriever()
    val durationMs = try {
        retriever.setDataSource(context, uri)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: 0L
    } catch (error: RuntimeException) {
        0L
    } finally {
        retriever.release()
    }
    val mimeType = resolver.getType(uri).orEmpty().ifBlank {
        when (displayName.substringAfterLast('.', "").lowercase()) {
            "wav" -> "audio/wav"
            "m4a" -> "audio/mp4"
            "ogg" -> "audio/ogg"
            else -> "audio/mpeg"
        }
    }
    return PickedAudioSample(
        uri = uri.toString(),
        displayName = displayName,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        durationMs = durationMs,
    )
}

/**
 * Client-side sample check: MP3/WAV/M4A/OGG only, and 30 seconds to
 * 3 minutes when the duration is readable (an unreadable duration is
 * left for the server to judge). Returns the problem, or null.
 */
private fun audioSampleError(sample: PickedAudioSample): String? {
    val extension = sample.displayName.substringAfterLast('.', "").lowercase()
    val mime = sample.mimeType.lowercase()
    val supported = extension in setOf("mp3", "wav", "m4a", "ogg") ||
        mime in setOf(
            "audio/mpeg", "audio/mp3", "audio/wav", "audio/x-wav",
            "audio/wave", "audio/mp4", "audio/x-m4a", "audio/ogg",
        )
    if (!supported) {
        return AppStrings.t(
            "MP3, WAV, M4A, OGG အသံဖိုင်ပဲ တင်နိုင်ပါတယ်။",
            "Only MP3, WAV, M4A or OGG audio files can be uploaded.",
        )
    }
    if (sample.durationMs in 1 until 30_000L) {
        return AppStrings.t(
            "အသံနမူနာ တိုလွန်းပါတယ်။ 30 စက္ကန့် အနည်းဆုံး လိုပါတယ်။",
            "That sample is too short. At least 30 seconds is needed.",
        )
    }
    if (sample.durationMs > 180_000L) {
        return AppStrings.t(
            "အသံနမူနာ ရှည်လွန်းပါတယ်။ 3 မိနစ် အများဆုံးပဲ ရပါတယ်။",
            "That sample is too long. At most 3 minutes is allowed.",
        )
    }
    return null
}
