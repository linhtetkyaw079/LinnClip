package com.linn.linnclip.presentation.common


import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.linn.linnclip.R
import com.linn.linnclip.presentation.theme.AppText

/**
 * Real vector icons (Material Symbols, Apache-2.0) replacing emoji glyphs.
 * Call sites still pass the old symbol string; it maps to a drawable here.
 */
@DrawableRes
fun iconResFor(symbol: String): Int = when (symbol.trim()) {
    "🎬", "▣" -> R.drawable.ic_movie
    "💬" -> R.drawable.ic_subtitles
    "🎙" -> R.drawable.ic_mic
    "🌐" -> R.drawable.ic_translate
    "splitter" -> R.drawable.ic_splitter
    "longtoshort" -> R.drawable.ic_long_to_short
    "dhamma" -> R.drawable.ic_dhamma
    "🔊" -> R.drawable.ic_volume_up
    "🔁" -> R.drawable.ic_repeat
    "✂", "✂️" -> R.drawable.ic_content_cut
    "⌂" -> R.drawable.ic_home
    "▤" -> R.drawable.ic_video_library
    "⚙" -> R.drawable.ic_settings
    "♥", "♡" -> R.drawable.ic_favorite
    "↗" -> R.drawable.ic_north_east
    "🗑" -> R.drawable.ic_delete
    "▶" -> R.drawable.ic_play_arrow
    "❚❚" -> R.drawable.ic_pause
    "✕" -> R.drawable.ic_close
    "✓", "✅" -> R.drawable.ic_check
    "🔒" -> R.drawable.ic_lock
    "→" -> R.drawable.ic_arrow_forward
    "⬇", "⬇️" -> R.drawable.ic_download
    "⧉", "📋" -> R.drawable.ic_content_copy
    "✏️", "✎" -> R.drawable.ic_edit
    "🔍" -> R.drawable.ic_search
    "👤" -> R.drawable.ic_person
    "🪙" -> R.drawable.ic_payments
    "🧾" -> R.drawable.ic_receipt
    "💾" -> R.drawable.ic_save
    "🛡" -> R.drawable.ic_shield
    "🐞" -> R.drawable.ic_bug_report
    "☁⬆" -> R.drawable.ic_cloud_upload
    "🔗" -> R.drawable.ic_link
    "🔑" -> R.drawable.ic_key
    "✈", "📨" -> R.drawable.ic_send
    "⭐" -> R.drawable.ic_star
    "🎵", "♪" -> R.drawable.ic_music_note
    "🗓" -> R.drawable.ic_calendar_month
    "🛠" -> R.drawable.ic_construction
    "🔄" -> R.drawable.ic_refresh
    "🤖" -> R.drawable.ic_smart_toy
    "✍️" -> R.drawable.ic_edit_note
    "🫥" -> R.drawable.ic_visibility_off
    "🌫" -> R.drawable.ic_blur_on
    "🔥" -> R.drawable.ic_bolt
    "✦", "✨" -> R.drawable.ic_auto_awesome
    "📄" -> R.drawable.ic_description
    "🔖" -> R.drawable.ic_bookmark
    "📌" -> R.drawable.ic_push_pin
    "⛶" -> R.drawable.ic_fullscreen
    "💳" -> R.drawable.ic_credit_card
    "🎁" -> R.drawable.ic_star
    "ℹ" -> R.drawable.ic_info
    "⌨" -> R.drawable.ic_keyboard
    "▾" -> R.drawable.ic_arrow_drop_down
    else -> R.drawable.ic_auto_awesome
}

@Composable
fun AppIcon(
    symbol: String,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = AppText,
) {
    Icon(
        painter = painterResource(iconResFor(symbol)),
        contentDescription = null,
        modifier = modifier.size(size),
        tint = tint,
    )
}
