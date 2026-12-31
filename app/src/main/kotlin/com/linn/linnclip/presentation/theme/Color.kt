package com.linn.linnclip.presentation.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Theme choice + resolved darkness, as Compose snapshot state.
 *
 * [mode] is "light", "dark" or "system" (persisted via SettingsPrefs,
 * loaded in MainActivity before the first frame). [systemDark] mirrors
 * the phone's own dark-mode setting and is refreshed by LinnClipTheme.
 * Reading [isDark] during composition subscribes that screen, so
 * changing the mode in Settings repaints the whole app immediately —
 * the palette values below are getters over this state, which is how
 * every existing Navy/MutedText/GlassBrush call site adapts without
 * each screen needing its own light/dark branch.
 */
object AppThemeState {
    const val MODE_LIGHT = "light"
    const val MODE_DARK = "dark"
    const val MODE_SYSTEM = "system"

    var mode: String by mutableStateOf(MODE_SYSTEM)
        private set

    var systemDark: Boolean by mutableStateOf(true)

    val isDark: Boolean
        get() = when (mode) {
            MODE_LIGHT -> false
            MODE_DARK -> true
            else -> systemDark
        }

    /** Load the persisted choice (MainActivity) or apply a new one. */
    fun updateMode(value: String) {
        mode = when (value) {
            MODE_LIGHT, MODE_DARK -> value
            else -> MODE_SYSTEM
        }
    }
}

private val dark: Boolean get() = AppThemeState.isDark

/**
 * LinnClip premium palette. Dark: near-black violet-navy base, glassy
 * raised surfaces. Light: soft lavender-white base, white cards, deep
 * violet text. The purple to electric-blue brand gradient accents are
 * the same in both. Names keep their dark-era spelling (Navy*) so call
 * sites stay untouched; the values adapt to the selected theme.
 */
val NavyDeep: Color get() = if (dark) Color(0xFF05030F) else Color(0xFFF4F2FF)
val NavySurface: Color get() = if (dark) Color(0xFF0D0A24) else Color(0xFFFFFFFF)
val NavyCard: Color get() = if (dark) Color(0xFF171233) else Color(0xFFFFFFFF)
val NavyCardRaised: Color get() = if (dark) Color(0xFF201847) else Color(0xFFEDE9FF)
val NavyOutline: Color get() = if (dark) Color(0xFF322A63) else Color(0xFFD6CFF5)

/** Inset circle/field fill inside a card (avatar, action tile, pill). */
val InsetSurface: Color get() = if (dark) Color(0xFF0B0820) else Color(0xFFF1EDFF)

/** Primary text/icon colour on the app background and cards. */
val AppText: Color get() = if (dark) Color.White else Color(0xFF171233)

val BrandViolet = Color(0xFF9D6BFF)
val BrandPurple = Color(0xFF7C3AED)
val BrandBlue = Color(0xFF2E6BFF)
val BrandCyan = Color(0xFF38BDF8)

/** Accent text: pale lavender on dark, deep violet on light. */
val BrandLavender: Color get() = if (dark) Color(0xFFC4B5FD) else Color(0xFF6D28D9)
val BrandPink = Color(0xFFE879F9)

val MutedText: Color get() = if (dark) Color(0xFFA5A3C9) else Color(0xFF5B5780)
val FaintText: Color get() = if (dark) Color(0xFF6E6C96) else Color(0xFF8A86AD)
val ErrorRed: Color get() = if (dark) Color(0xFFFF6B7A) else Color(0xFFDC2626)
val SuccessGreen: Color get() = if (dark) Color(0xFF34D399) else Color(0xFF059669)
val WarningAmber: Color get() = if (dark) Color(0xFFFBBF24) else Color(0xFFD97706)

/** Glass fill for cards: a soft top-lit sheen over the base. */
val GlassBrush: Brush
    get() = Brush.verticalGradient(
        if (dark) {
            listOf(Color(0xFF221A4D), Color(0xFF140F33))
        } else {
            listOf(Color(0xFFFFFFFF), Color(0xFFF1EDFF))
        },
    )

/** Hairline gradient border that makes glass cards catch the light. */
val GlassBorderBrush: Brush
    get() = Brush.linearGradient(
        listOf(
            Color(0xFF8B5CF6).copy(alpha = if (dark) 0.55f else 0.35f),
            NavyOutline.copy(alpha = 0.35f),
            Color(0xFF38BDF8).copy(alpha = if (dark) 0.40f else 0.30f),
        ),
    )

/** Purple to electric-blue gradient for primary buttons, logo, and rings. */
val AppGradient: Brush = Brush.horizontalGradient(
    listOf(BrandViolet, BrandPurple, BrandBlue, BrandCyan),
)

/** Diagonal variant for large surfaces such as the splash logo and hero card. */
val AppGradientDiagonal: Brush = Brush.linearGradient(
    listOf(Color(0xFF6D28D9), BrandPurple, BrandBlue, Color(0xFF0EA5E9)),
)

/** Per-tool icon-tile gradients for the Home tools grid. */
val RecapGradient: Brush = Brush.linearGradient(listOf(Color(0xFF8B5CF6), Color(0xFF6D28D9)))
val SubtitlesGradient: Brush = Brush.linearGradient(listOf(Color(0xFF2E6BFF), Color(0xFF0EA5E9)))
val DubbingGradient: Brush = Brush.linearGradient(listOf(Color(0xFFDB2777), Color(0xFF7C3AED)))
val VoiceoverGradient: Brush = Brush.linearGradient(listOf(Color(0xFFE879F9), Color(0xFF7C3AED)))
val TrimGradient: Brush = Brush.linearGradient(listOf(Color(0xFF0D9488), Color(0xFF2563EB)))
val RecapAgainGradient: Brush = Brush.linearGradient(listOf(Color(0xFF0D9488), Color(0xFF2563EB)))
val TranslateGradient: Brush = Brush.linearGradient(listOf(Color(0xFF10B981), Color(0xFF06B6D4)))
val SplitterGradient: Brush = Brush.linearGradient(listOf(Color(0xFFF59E0B), Color(0xFFEF4444)))
val LongToShortGradient: Brush = Brush.linearGradient(listOf(Color(0xFFEC4899), Color(0xFF8B5CF6)))
val DhammaGradient: Brush = Brush.linearGradient(listOf(Color(0xFFF59E0B), Color(0xFFB45309)))
