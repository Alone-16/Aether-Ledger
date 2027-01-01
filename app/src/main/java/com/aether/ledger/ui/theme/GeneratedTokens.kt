// GENERATED FILE — DO NOT EDIT MANUALLY.
// Source: design-system/tokens.json
// Regenerate with: node scripts/generate-android-tokens.mjs

package com.aether.ledger.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

enum class LedgerThemeId(val storageKey: String, val label: String, val isDark: Boolean) {
    TRUE_BLACK("true-black", "True-Black AMOLED", true),
    OBSIDIAN("obsidian", "Obsidian", true),
    MIDNIGHT_GALAXY("midnight-galaxy", "Midnight Galaxy", true),
    OCEAN_DEPTHS("ocean-depths", "Ocean Depths", true),
    GOLDEN_HOUR("golden-hour", "Golden Hour", true),
    ARCTIC_FROST("arctic-frost", "Arctic Frost", false),
    MODERN_MINIMALIST("modern-minimalist", "Modern Minimalist", false);

    companion object {
        val DEFAULT: LedgerThemeId = TRUE_BLACK
        fun fromKey(key: String?): LedgerThemeId = entries.firstOrNull { it.storageKey == key } ?: DEFAULT
    }
}

@Immutable
data class LedgerPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceWell: Color,
    val border: Color,
    val text: Color,
    val textSecondary: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val gold: Color,
    val inflow: Color,
    val outflow: Color,
    val lent: Color,
    val borrowed: Color,
    val transfer: Color,
    val goal: Color,
)

object GeneratedTokens {
    val trueBlack = LedgerPalette(
        isDark = true,
        bg = Color(0xFF000000),
        surface = Color(0xFF0D1117),
        surfaceElevated = Color(0xFF161C26),
        surfaceWell = Color(0xFF080B10),
        border = Color(0xFF232C3B),
        text = Color(0xFFEDF2F7),
        textSecondary = Color(0xFFCBD5E1),
        muted = Color(0xFF94A3B8),
        accent = Color(0xFF2DD4BF),
        onAccent = Color(0xFF041816),
        gold = Color(0xFFF5B942),
        inflow = Color(0xFF34D399),
        outflow = Color(0xFFFB7185),
        lent = Color(0xFF38BDF8),
        borrowed = Color(0xFFFBBF24),
        transfer = Color(0xFFA78BFA),
        goal = Color(0xFF2DD4BF),
    )

    val obsidian = LedgerPalette(
        isDark = true,
        bg = Color(0xFF0B1017),
        surface = Color(0xFF111824),
        surfaceElevated = Color(0xFF17202F),
        surfaceWell = Color(0xFF0D141E),
        border = Color(0xFF243044),
        text = Color(0xFFEDF2F7),
        textSecondary = Color(0xFFCBD5E1),
        muted = Color(0xFF94A3B8),
        accent = Color(0xFF2DD4BF),
        onAccent = Color(0xFF041816),
        gold = Color(0xFFF5B942),
        inflow = Color(0xFF34D399),
        outflow = Color(0xFFFB7185),
        lent = Color(0xFF38BDF8),
        borrowed = Color(0xFFFBBF24),
        transfer = Color(0xFFA78BFA),
        goal = Color(0xFF2DD4BF),
    )

    val midnightGalaxy = LedgerPalette(
        isDark = true,
        bg = Color(0xFF0F0C1A),
        surface = Color(0xFF171327),
        surfaceElevated = Color(0xFF211B36),
        surfaceWell = Color(0xFF120E20),
        border = Color(0xFF30284D),
        text = Color(0xFFEEEBF8),
        textSecondary = Color(0xFFD1C9E6),
        muted = Color(0xFFA79BC4),
        accent = Color(0xFF5EEAD4),
        onAccent = Color(0xFF0B1F1C),
        gold = Color(0xFFECC468),
        inflow = Color(0xFF4DD4A8),
        outflow = Color(0xFFFB7185),
        lent = Color(0xFF8CA6F2),
        borrowed = Color(0xFFECC468),
        transfer = Color(0xFFC4B5FD),
        goal = Color(0xFF5EEAD4),
    )

    val oceanDepths = LedgerPalette(
        isDark = true,
        bg = Color(0xFF0D1621),
        surface = Color(0xFF14202E),
        surfaceElevated = Color(0xFF1C2C3E),
        surfaceWell = Color(0xFF0A111A),
        border = Color(0xFF273B52),
        text = Color(0xFFEBF5F0),
        textSecondary = Color(0xFFCBE0DB),
        muted = Color(0xFF8CB0B5),
        accent = Color(0xFF4BC1C1),
        onAccent = Color(0xFF061B1B),
        gold = Color(0xFFE9C162),
        inflow = Color(0xFF4DD4A8),
        outflow = Color(0xFFFB7185),
        lent = Color(0xFF5EC2F2),
        borrowed = Color(0xFFE9C162),
        transfer = Color(0xFFB8A8F5),
        goal = Color(0xFF4BC1C1),
    )

    val goldenHour = LedgerPalette(
        isDark = true,
        bg = Color(0xFF15110E),
        surface = Color(0xFF1F1916),
        surfaceElevated = Color(0xFF2A221D),
        surfaceWell = Color(0xFF100D0A),
        border = Color(0xFF3C312A),
        text = Color(0xFFF4ECE2),
        textSecondary = Color(0xFFDFD2C3),
        muted = Color(0xFFB5A18F),
        accent = Color(0xFFF2B22E),
        onAccent = Color(0xFF1C1304),
        gold = Color(0xFFF5C556),
        inflow = Color(0xFF4ADE80),
        outflow = Color(0xFFFB7185),
        lent = Color(0xFF60A5FA),
        borrowed = Color(0xFFF5C556),
        transfer = Color(0xFFC4B5FD),
        goal = Color(0xFFF2B22E),
    )

    val arcticFrost = LedgerPalette(
        isDark = false,
        bg = Color(0xFFF4F7FB),
        surface = Color(0xFFFFFFFF),
        surfaceElevated = Color(0xFFFBFDFF),
        surfaceWell = Color(0xFFE9F0F8),
        border = Color(0xFFD2DCE8),
        text = Color(0xFF111C2D),
        textSecondary = Color(0xFF2C3E55),
        muted = Color(0xFF4E6078),
        accent = Color(0xFF0F766E),
        onAccent = Color(0xFFFFFFFF),
        gold = Color(0xFF8F5D00),
        inflow = Color(0xFF047857),
        outflow = Color(0xFFBE123C),
        lent = Color(0xFF0369A1),
        borrowed = Color(0xFF92400E),
        transfer = Color(0xFF6D28D9),
        goal = Color(0xFF0F766E),
    )

    val modernMinimalist = LedgerPalette(
        isDark = false,
        bg = Color(0xFFF6F7F8),
        surface = Color(0xFFFFFFFF),
        surfaceElevated = Color(0xFFFCFCFD),
        surfaceWell = Color(0xFFECEFF2),
        border = Color(0xFFD5DCE2),
        text = Color(0xFF192026),
        textSecondary = Color(0xFF36414B),
        muted = Color(0xFF52616F),
        accent = Color(0xFF0F766E),
        onAccent = Color(0xFFFFFFFF),
        gold = Color(0xFF8A5A04),
        inflow = Color(0xFF047857),
        outflow = Color(0xFFBE123C),
        lent = Color(0xFF0369A1),
        borrowed = Color(0xFF854D0E),
        transfer = Color(0xFF6D28D9),
        goal = Color(0xFF0F766E),
    )

    fun paletteFor(themeId: LedgerThemeId): LedgerPalette = when (themeId) {
        LedgerThemeId.TRUE_BLACK -> trueBlack
        LedgerThemeId.OBSIDIAN -> obsidian
        LedgerThemeId.MIDNIGHT_GALAXY -> midnightGalaxy
        LedgerThemeId.OCEAN_DEPTHS -> oceanDepths
        LedgerThemeId.GOLDEN_HOUR -> goldenHour
        LedgerThemeId.ARCTIC_FROST -> arcticFrost
        LedgerThemeId.MODERN_MINIMALIST -> modernMinimalist
    }
}
