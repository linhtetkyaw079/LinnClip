package com.linn.linnclip.presentation.theme

import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Material colour scheme for the resolved theme. Built fresh on every
 * recomposition (never cached in a top-level val) so a Light/Dark/
 * System switch in Settings applies app-wide immediately, dialogs
 * and menus included. Brand gradient accents stay the same.
 */
private fun linnClipColors(isDark: Boolean): ColorScheme =
    if (isDark) {
        darkColorScheme(
            primary = BrandViolet,
            onPrimary = Color.White,
            primaryContainer = NavyCardRaised,
            onPrimaryContainer = Color.White,
            secondary = BrandBlue,
            onSecondary = Color.White,
            secondaryContainer = NavyCard,
            onSecondaryContainer = Color.White,
            tertiary = BrandPink,
            onTertiary = Color.White,
            tertiaryContainer = NavyCard,
            onTertiaryContainer = Color.White,
            background = NavyDeep,
            onBackground = Color.White,
            surface = NavySurface,
            onSurface = Color.White,
            surfaceVariant = NavyCard,
            onSurfaceVariant = MutedText,
            surfaceDim = NavyDeep,
            surfaceBright = NavyCardRaised,
            surfaceContainerLowest = NavyDeep,
            surfaceContainerLow = NavySurface,
            surfaceContainer = NavyCard,
            surfaceContainerHigh = NavyCard,
            surfaceContainerHighest = NavyCardRaised,
            outline = NavyOutline,
            outlineVariant = NavyOutline,
            error = ErrorRed,
            onError = Color.White,
            errorContainer = NavyCard,
            onErrorContainer = ErrorRed,
            inverseSurface = Color.White,
            inverseOnSurface = NavyDeep,
            inversePrimary = BrandPurple,
            scrim = Color.Black,
        )
    } else {
        lightColorScheme(
            primary = BrandPurple,
            onPrimary = Color.White,
            primaryContainer = NavyCardRaised,
            onPrimaryContainer = AppText,
            secondary = BrandBlue,
            onSecondary = Color.White,
            secondaryContainer = NavyCardRaised,
            onSecondaryContainer = AppText,
            tertiary = Color(0xFFC026D3),
            onTertiary = Color.White,
            tertiaryContainer = NavyCardRaised,
            onTertiaryContainer = AppText,
            background = NavyDeep,
            onBackground = AppText,
            surface = NavySurface,
            onSurface = AppText,
            surfaceVariant = NavyCardRaised,
            onSurfaceVariant = MutedText,
            surfaceDim = NavyDeep,
            surfaceBright = NavySurface,
            surfaceContainerLowest = NavySurface,
            surfaceContainerLow = NavySurface,
            surfaceContainer = NavySurface,
            surfaceContainerHigh = NavySurface,
            surfaceContainerHighest = NavyCardRaised,
            outline = NavyOutline,
            outlineVariant = NavyOutline,
            error = ErrorRed,
            onError = Color.White,
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = ErrorRed,
            inverseSurface = AppText,
            inverseOnSurface = NavyDeep,
            inversePrimary = BrandLavender,
            scrim = Color.Black,
        )
    }

/**
 * Type hierarchy: tight, heavy display/headline for hero moments,
 * semibold titles for cards, airy body text for Myanmar + English copy.
 * Default font family is kept so Myanmar glyphs render everywhere.
 */
private val LinnClipTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.ExtraBold, fontSize = 36.sp, lineHeight = 42.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineLarge = TextStyle(
        fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 38.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold, fontSize = 27.sp, lineHeight = 33.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold, fontSize = 23.sp, lineHeight = 29.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp,
    ),
)

/**
 * App theme: Light, Dark, or following the phone (Settings >
 * Appearance, persisted). The root Surface gives every screen the
 * adaptive background and default text colour, and the system bars
 * flip their icon colour so they stay readable in both themes.
 */
@Composable
fun LinnClipTheme(content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val context = LocalContext.current
    SideEffect {
        AppThemeState.systemDark = systemDark
        val activity = context as? ComponentActivity
        if (activity != null) {
            if (AppThemeState.isDark) {
                activity.enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                    navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                )
            } else {
                activity.enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.light(
                        AndroidColor.TRANSPARENT,
                        AndroidColor.TRANSPARENT,
                    ),
                    navigationBarStyle = SystemBarStyle.light(
                        AndroidColor.TRANSPARENT,
                        AndroidColor.TRANSPARENT,
                    ),
                )
            }
        }
    }
    MaterialTheme(
        colorScheme = linnClipColors(AppThemeState.isDark),
        typography = LinnClipTypography,
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = NavyDeep,
            contentColor = AppText,
        ) {
            content()
        }
    }
}
