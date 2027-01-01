package com.aether.ledger.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

val LocalLedgerPalette = staticCompositionLocalOf { GeneratedTokens.trueBlack }
val LocalPrivacyMask = staticCompositionLocalOf { false }

/**
 * Typography tokens. Replace FontFamily.SansSerif / Monospace with bundled res/font/
 * Space Grotesk, IBM Plex Sans, and JetBrains Mono TTFs whenever added.
 */
object LedgerFontFamilies {
    val Display: FontFamily = FontFamily.SansSerif
    val Sans: FontFamily = FontFamily.SansSerif
    val Mono: FontFamily = FontFamily.Monospace
}

private val LedgerTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = LedgerFontFamilies.Display,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.8).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineSmall = TextStyle(
        fontFamily = LedgerFontFamilies.Display,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = LedgerFontFamilies.Sans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = LedgerFontFamilies.Sans,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = LedgerFontFamilies.Sans,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = LedgerFontFamilies.Sans,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = LedgerFontFamilies.Sans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
)

@Composable
fun AetherLedgerTheme(
    themeId: LedgerThemeId = LedgerThemeId.DEFAULT,
    privacyMaskEnabled: Boolean = false,
    content: @Composable () -> Unit,
) {
    val palette = GeneratedTokens.paletteFor(themeId)
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.lent,
            onSecondary = palette.onAccent,
            tertiary = palette.gold,
            background = palette.bg,
            onBackground = palette.text,
            surface = palette.surface,
            onSurface = palette.text,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.muted,
            outline = palette.border,
            outlineVariant = palette.border,
            error = palette.outflow,
            onError = palette.onAccent,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.lent,
            onSecondary = palette.onAccent,
            tertiary = palette.gold,
            background = palette.bg,
            onBackground = palette.text,
            surface = palette.surface,
            onSurface = palette.text,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.muted,
            outline = palette.border,
            outlineVariant = palette.border,
            error = palette.outflow,
            onError = palette.onAccent,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !palette.isDark
            insetsController.isAppearanceLightNavigationBars = !palette.isDark
        }
    }

    CompositionLocalProvider(
        LocalLedgerPalette provides palette,
        LocalPrivacyMask provides privacyMaskEnabled,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LedgerTypography,
            content = content,
        )
    }
}
