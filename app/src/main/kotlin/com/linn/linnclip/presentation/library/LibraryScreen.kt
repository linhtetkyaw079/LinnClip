package com.linn.linnclip.presentation.library

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.linn.linnclip.domain.model.SavedClip
import com.linn.linnclip.presentation.common.BackButton
import com.linn.linnclip.presentation.common.ActionTile
import com.linn.linnclip.presentation.common.AppIcon
import com.linn.linnclip.presentation.common.AppScaffold
import com.linn.linnclip.presentation.common.AppStrings
import com.linn.linnclip.presentation.common.BottomNavBar
import com.linn.linnclip.presentation.common.BottomTab
import com.linn.linnclip.presentation.common.ChoicePill
import com.linn.linnclip.presentation.common.DarkCard
import com.linn.linnclip.presentation.common.EditScriptDialog
import com.linn.linnclip.presentation.common.FullscreenVideoDialog
import com.linn.linnclip.presentation.common.OutlineButton
import com.linn.linnclip.presentation.common.StatusChip
import com.linn.linnclip.presentation.common.formatDate
import com.linn.linnclip.presentation.common.formatMegabytes
import com.linn.linnclip.presentation.common.shareVideoFile
import com.linn.linnclip.presentation.common.toolLabel
import com.linn.linnclip.presentation.theme.AppGradient
import com.linn.linnclip.presentation.theme.BrandLavender
import com.linn.linnclip.presentation.theme.DubbingGradient
import com.linn.linnclip.presentation.theme.ErrorRed
import com.linn.linnclip.presentation.theme.GlassBorderBrush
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

/** Filters for the saved clip grid. Every filter is real saved-clip data. */
enum class LibraryTab(val labelMyanmar: String, val labelEnglish: String) {
    ALL(labelMyanmar = "အားလုံး", labelEnglish = "All"),
    FAVORITES(labelMyanmar = "အကြိုက်ဆုံး", labelEnglish = "Favorites"),
    THIS_WEEK(labelMyanmar = "ဒီအပတ်", labelEnglish = "This Week"),
}

private const val WEEK_MS = 7L * 24L * 60L * 60L * 1000L

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onSelectTab: (BottomTab) -> Unit,
    initialPreviewId: String? = null,
    onPreviewBack: (() -> Unit)? = null,
) {
    val clips by viewModel.clips.collectAsStateWithLifecycle()
    val retentionDays by viewModel.retentionDays.collectAsStateWithLifecycle()
    val editScript by viewModel.editScript.collectAsStateWithLifecycle()
    val isEditLoading by viewModel.isEditLoading.collectAsStateWithLifecycle()
    val editError by viewModel.editError.collectAsStateWithLifecycle()
    val isRerendering by viewModel.isRerendering.collectAsStateWithLifecycle()
    val rerenderedClipId by viewModel.rerenderedClipId.collectAsStateWithLifecycle()
    val rerenderMessage by viewModel.rerenderMessage.collectAsStateWithLifecycle()
    var showEdit by remember { mutableStateOf(false) }
    var previewId by rememberSaveable { mutableStateOf(initialPreviewId) }

    // A finished re-render opens the new clip's preview.
    LaunchedEffect(rerenderedClipId) {
        rerenderedClipId?.let { newId ->
            showEdit = false
            previewId = newId
            viewModel.consumeRerenderedClip()
        }
    }
    LaunchedEffect(editScript, isRerendering, isEditLoading) {
        if (showEdit && editScript == null && editError == null &&
            !isRerendering && !isEditLoading
        ) {
            showEdit = false
        }
    }
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableStateOf(LibraryTab.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var menuClipId by remember { mutableStateOf<String?>(null) }
    var deleteClipId by remember { mutableStateOf<String?>(null) }

    val sorted = remember(clips) { clips.sortedByDescending { it.createdAtMillis } }
    val visible = remember(sorted, selectedTab, query) {
        val now = System.currentTimeMillis()
        sorted.filter { clip ->
            val inTab = when (selectedTab) {
                LibraryTab.ALL -> true
                LibraryTab.FAVORITES -> clip.isFavorite
                LibraryTab.THIS_WEEK -> now - clip.createdAtMillis in 0..WEEK_MS
            }
            inTab && (query.isBlank() || clip.title.contains(query.trim(), ignoreCase = true))
        }
    }
    val totalBytes = remember(clips) {
        clips.sumOf { clip -> runCatching { File(clip.videoPath).length() }.getOrDefault(0L) }
    }
    val previewClip = clips.firstOrNull { it.id == previewId }
    val menuClip = clips.firstOrNull { it.id == menuClipId }
    val deleteClip = clips.firstOrNull { it.id == deleteClipId }

    AppScaffold(
        title = "",
        onBack = null,
        bottomBar = { BottomNavBar(selected = BottomTab.LIBRARY, onSelect = onSelectTab) },
    ) { _ ->
        if (previewClip != null) {
            if (showEdit) {
                EditScriptDialog(
                    script = editScript,
                    isLoading = isEditLoading,
                    error = editError?.let { AppStrings.errorText(it) },
                    isSubmitting = isRerendering,
                    onDismiss = {
                        showEdit = false
                        viewModel.dismissEditScript()
                    },
                    onSubmit = { edited ->
                        viewModel.submitRerender(
                            previewClip.id,
                            edited,
                            previewClip.tool,
                        )
                    },
                    showSummaryAndKeyPoints = previewClip.tool != "voiceover",
                )
            }
            LibraryPreview(
                clip = previewClip,
                isRerendering = isRerendering,
                rerenderMessage = rerenderMessage,
                onEdit = {
                    if (!isRerendering) {
                        showEdit = true
                        viewModel.loadEditScript(previewClip.id, previewClip.tool)
                    }
                },
                onBack = {
                    if (onPreviewBack != null && previewId == initialPreviewId) {
                        onPreviewBack()
                    } else {
                        previewId = null
                    }
                },
                onToggleFavorite = {
                    viewModel.setFavorite(previewClip.id, !previewClip.isFavorite)
                },
                onDelete = { deleteClipId = previewClip.id },
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = AppStrings.t("ကျွန်တော့် Library", "My Library"),
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                            ),
                            color = AppText,
                        )
                        Text(
                            text = AppStrings.t(
                                "Recap ${clips.size} ခု၊ " +
                                    "${formatMegabytes(totalBytes)} — ဒီဖုန်းထဲမှာ",
                                "${clips.size} recaps, " +
                                    "${formatMegabytes(totalBytes)} on this device",
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedText,
                        )
                        Text(
                            text = AppStrings.t(
                                "Server ပေါ်က ရလဒ်ကို $retentionDays ရက် သိမ်းပါတယ် " +
                                    "(Pro/Premium 30 ရက်) — ဖုန်းထဲ ဒေါင်းထားတာက မပျက်ပါ။",
                                "Results stay on the server for $retentionDays days " +
                                    "(Pro/Premium: 30 days) — downloads on this phone stay.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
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
                }

                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = {
                            Text(
                                AppStrings.t(
                                    "Recap ခေါင်းစဉ် ရှာပါ...",
                                    "Search recaps, titles...",
                                ),
                                color = MutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = { AppIcon(symbol = "🔍", size = 22.dp, tint = MutedText) },
                        trailingIcon = if (query.isNotEmpty()) {
                            {
                                AppIcon(symbol = "✕", size = 24.dp, tint = MutedText )
                            }
                        } else {
                            null
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = AppText,
                            unfocusedTextColor = AppText,
                            focusedBorderColor = BrandLavender,
                            unfocusedBorderColor = NavyOutline,
                            cursorColor = BrandLavender,
                            focusedContainerColor = NavyCard,
                            unfocusedContainerColor = NavyCard,
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Fixed chip height + short single-language labels
                        // keep all three chips one line and equal height.
                        LibraryTab.entries.forEach { tab ->
                            ChoicePill(
                                label = AppStrings.t(
                                    tab.labelMyanmar,
                                    tab.labelEnglish,
                                ),
                                selected = tab == selectedTab,
                                onSelect = { selectedTab = tab },
                                modifier = Modifier.height(44.dp),
                            )
                        }
                    }
                }

                if (visible.isEmpty()) {
                    item {
                        DarkCard {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(CircleShape)
                                        .background(InsetSurface)
                                        .border(2.dp, RecapGradient, CircleShape),
                                ) {
                                    AppIcon(symbol = "🎬", size = 24.dp, tint = AppText)
                                }
                                Text(
                                    text = emptyMessage(selectedTab, query),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MutedText,
                                )
                            }
                        }
                    }
                } else {
                    // Two-column grid built from chunked rows (plain
                    // LazyColumn, no experimental grid APIs).
                    items(visible.chunked(2)) { rowClips ->
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            rowClips.forEach { clip ->
                                LibraryGridCard(
                                    clip = clip,
                                    retentionDays = retentionDays,
                                    onOpen = { previewId = clip.id },
                                    onMenu = { menuClipId = clip.id },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (rowClips.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }

    if (menuClip != null) {
        AlertDialog(
            onDismissRequest = { menuClipId = null },
            containerColor = NavyCard,
            title = {
                Text(
                    text = menuClip.title,
                    color = AppText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    MenuRow(
                        icon = if (menuClip.isFavorite) "♥" else "♡",
                        label = if (menuClip.isFavorite) {
                            AppStrings.t("အကြိုက်ဆုံးက ဖယ်မယ်", "Remove from Favorites")
                        } else {
                            AppStrings.t("အကြိုက်ဆုံး ထည့်မယ်", "Add to Favorites")
                        },
                        onClick = {
                            viewModel.setFavorite(menuClip.id, !menuClip.isFavorite)
                            menuClipId = null
                        },
                    )
                    MenuRow(
                        icon = "↗",
                        label = AppStrings.t("မျှဝေမယ်", "Share"),
                        onClick = {
                            val file = File(menuClip.videoPath)
                            if (file.exists()) {
                                runCatching { shareVideoFile(context, file) }
                            }
                            menuClipId = null
                        },
                    )
                    MenuRow(
                        icon = "🗑",
                        label = AppStrings.t("ဖျက်မယ်", "Delete"),
                        color = ErrorRed,
                        onClick = {
                            deleteClipId = menuClip.id
                            menuClipId = null
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { menuClipId = null }) {
                    Text(AppStrings.t("ပိတ်မယ်", "Close"), color = BrandLavender)
                }
            },
        )
    }

    if (deleteClip != null) {
        AlertDialog(
            onDismissRequest = { deleteClipId = null },
            containerColor = NavyCard,
            title = {
                Text(
                    AppStrings.t("ဒီ recap ကို ဖျက်မလား?", "Delete this recap?"),
                    color = AppText,
                )
            },
            text = {
                Text(
                    text = AppStrings.t(
                        "\"${deleteClip.title}\" ကို ဒီဖုန်းကနေ ဖျက်ပါမယ်။",
                        "\"${deleteClip.title}\" will be removed " +
                            "from this device.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.delete(deleteClip.id)
                        if (previewId == deleteClip.id) previewId = null
                        deleteClipId = null
                    },
                ) {
                    Text(AppStrings.t("ဖျက်မယ်", "Delete"), color = ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteClipId = null }) {
                    Text(AppStrings.t("မဖျက်တော့ဘူး", "Cancel"), color = BrandLavender)
                }
            },
        )
    }
}

private fun emptyMessage(tab: LibraryTab, query: String): String = when {
    query.isNotBlank() -> AppStrings.t(
        "\"$query\" နဲ့ ကိုက်တာ မရှိပါ။",
        "No recaps match \"$query\".",
    )
    tab == LibraryTab.FAVORITES -> AppStrings.t(
        "အကြိုက်ဆုံး မရှိသေးပါ။ Recap တစ်ခုရဲ့ ⋮ ကို နှိပ်ပြီး ထည့်ပါ။",
        "No favorites yet. Tap ⋮ on a recap to add one.",
    )
    tab == LibraryTab.THIS_WEEK -> AppStrings.t(
        "ဒီအပတ် recap မရှိသေးပါ။",
        "No recaps this week yet.",
    )
    else -> AppStrings.t(
        "Recap မရှိသေးပါ။ Home ဒါမှမဟုတ် Editor ကနေ စလုပ်ပါ။",
        "No saved recaps yet. Create one from Home or Editor.",
    )
}

/** Thumbnail gradient per clip, stable for the same clip id. */
private fun thumbBrush(clip: SavedClip): Brush {
    val brushes = listOf(
        RecapGradient,
        SubtitlesGradient,
        VoiceoverGradient,
        DubbingGradient,
        TrimGradient,
    )
    val index = (clip.id.hashCode() and Int.MAX_VALUE) % brushes.size
    return brushes[index]
}

@Composable
private fun LibraryGridCard(
    clip: SavedClip,
    retentionDays: Int,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(20.dp))
                .background(thumbBrush(clip))
                .border(1.dp, GlassBorderBrush, RoundedCornerShape(20.dp))
                .clickable(onClick = onOpen),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0B0820).copy(alpha = 0.82f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.55f), CircleShape),
            ) {
                AppIcon(symbol = "🎬", size = 24.dp, tint = Color.White)
            }
            if (clip.isDemo) {
                Box(modifier = Modifier.align(Alignment.TopStart).padding(8.dp)) {
                    StatusChip(text = AppStrings.t("ဒီမို", "DEMO"))
                }
            }
            if (clip.isFavorite) {
                AppIcon(symbol = "♥", size = 24.dp, tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(10.dp))
            }
            // Gradient play button overlapping the thumbnail corner,
            // as in the mockup. No duration badge: SavedClip has no
            // duration data, so none is invented.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(AppGradient)
                    .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape),
            ) {
                AppIcon(symbol = "▶", size = 24.dp, tint = Color.White)
            }
        }
        Row(verticalAlignment = Alignment.Top) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f).clickable(onClick = onOpen),
            ) {
                Text(
                    text = clip.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = AppText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = toolLabel(clip.tool),
                    style = MaterialTheme.typography.labelMedium,
                    color = BrandLavender,
                )
                Text(
                    text = formatDate(clip.createdAtMillis),
                    style = MaterialTheme.typography.labelMedium,
                    color = MutedText,
                )
                val daysLeft = (
                    (clip.createdAtMillis +
                        retentionDays * 24L * 60L * 60L * 1000L -
                        System.currentTimeMillis()) /
                        (24L * 60L * 60L * 1000L)
                    ).toInt()
                Text(
                    text = if (daysLeft > 0) {
                        AppStrings.t(
                            "Server မှာ $daysLeft ရက် ကျန်",
                            "$daysLeft days left on server",
                        )
                    } else {
                        AppStrings.t(
                            "Server copy သက်တမ်းကုန်ပြီ",
                            "Server copy expired",
                        )
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedText,
                )
            }
            AppIcon(symbol = "⋮", size = 24.dp, tint = MutedText )
        }
    }
}

@Composable
private fun MenuRow(icon: String, label: String, color: Color = AppText, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        AppIcon(symbol = icon, size = 24.dp, tint = color)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * In-screen preview for a saved clip (Library has no navigation route to
 * the clip-flow preview, which is bound to a live job). Plays the real
 * saved file; shows its real title, date and transcript.
 */
@Composable
private fun LibraryPreview(
    clip: SavedClip,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    isRerendering: Boolean = false,
    rerenderMessage: String? = null,
    onEdit: () -> Unit = {},
) {
    var showFullscreen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val file = remember(clip.videoPath) { File(clip.videoPath) }
    val fileExists = remember(clip.videoPath) { file.exists() }

    val player = remember(clip.id) {
        if (fileExists) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                repeatMode = ExoPlayer.REPEAT_MODE_OFF
                prepare()
                playWhenReady = true
            }
        } else {
            null
        }
    }
    DisposableEffect(player) {
        onDispose { player?.release() }
    }
    if (showFullscreen) {
        FullscreenVideoDialog(player = player) { showFullscreen = false }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BackButton(onClick = onBack)
            Text(
                text = AppStrings.t("ဗီဒီယို ကြည့်မယ်", "Video Preview"),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                ),
                color = AppText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (fileExists) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(NavyCard)
                    .border(1.dp, GlassBorderBrush, RoundedCornerShape(22.dp)),
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = true
                            this.player = player
                        }
                    },
                    update = { view -> view.player = player },
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable { showFullscreen = true },
                ) {
                    AppIcon(symbol = "⛶", size = 24.dp, tint = Color.White)
                }
            }
        } else {
            DarkCard {
                Text(
                    text = AppStrings.t(
                        "ဒီ recap ရဲ့ ဗီဒီယို ဖိုင်ကို ဒီဖုန်းမှာ မတွေ့ပါ။",
                        "The video file for this recap is missing " +
                            "on this device.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                )
            }
        }

        Text(
            text = clip.title,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = AppText,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip(text = toolLabel(clip.tool))
            StatusChip(text = formatDate(clip.createdAtMillis))
            if (fileExists) {
                StatusChip(text = formatMegabytes(file.length()))
            }
            if (clip.isDemo) {
                StatusChip(text = AppStrings.t("ဒီမို", "DEMO"))
            }
        }

        if (clip.tool == "recap" || clip.tool == "voiceover") OutlineButton(
            text = if (isRerendering) {
                AppStrings.t(
                    "ပြင်ထားတဲ့ အတိုင်း ပြန်လုပ်နေပါတယ်…",
                    "Re-rendering with your edits…",
                )
            } else {
                AppStrings.t(
                    "စာသား ပြင်ပြီး ပြန်လုပ်မယ်",
                    "Edit text & re-render",
                )
            },
            onClick = onEdit,
        )
        rerenderMessage?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = AppText,
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            ActionTile(
                symbol = "↗",
                label = AppStrings.t("မျှဝေမယ်", "Share"),
                onClick = { if (fileExists) runCatching { shareVideoFile(context, file) } },
                enabled = fileExists,
                modifier = Modifier.weight(1f),
            )
            ActionTile(
                symbol = if (clip.isFavorite) "♥" else "♡",
                label = if (clip.isFavorite) {
                    AppStrings.t("အကြိုက်ဆုံး", "Favorited")
                } else {
                    AppStrings.t("အကြိုက်ထည့်မယ်", "Favorite")
                },
                onClick = onToggleFavorite,
                modifier = Modifier.weight(1f),
            )
            ActionTile(
                symbol = "🗑",
                label = AppStrings.t("ဖျက်မယ်", "Delete"),
                onClick = onDelete,
                modifier = Modifier.weight(1f),
            )
        }

        if (clip.transcriptText.isNotBlank()) {
            DarkCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = AppStrings.t("စာသား", "Transcript"),
                        style = MaterialTheme.typography.titleMedium,
                        color = AppText,
                    )
                    Text(
                        text = clip.transcriptText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
