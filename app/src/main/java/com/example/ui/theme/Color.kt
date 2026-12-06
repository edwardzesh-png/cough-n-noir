package com.example.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.example.core.DesignStyle

// Showcase Palette Tokens
val CyanNeon = Color(0xFF38BDF8)
val CyanDeep = Color(0xFF0284C7)
val MintAccent = Color(0xFF34D399)
val MintDeep = Color(0xFF047857)
val VioletStudio = Color(0xFFA78BFA)
val AmberGlow = Color(0xFFFBBF24)
val CoralRecord = Color(0xFFF43F5E)

val MidnightBg = Color(0xFF0F1218)
val MidnightSurface = Color(0xFF161A22)
val MidnightSurfaceHigh = Color(0xFF202633)
val MidnightSurfaceHighest = Color(0xFF2A3242)

val LightBg = Color(0xFFF3F6FA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceHigh = Color(0xFFE8EEF5)
val SlateInk = Color(0xFF0F172A)
val SlateMuted = Color(0xFF475569)
val MistText = Color(0xFFF1F5F9)
val MistMuted = Color(0xFF94A3B8)

val ObsidianDarkScheme: ColorScheme = darkColorScheme(
    primary = MintAccent,
    onPrimary = Color(0xFF06281E),
    primaryContainer = Color(0xFF123B31),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = CyanNeon,
    onSecondary = Color(0xFF062538),
    secondaryContainer = Color(0xFF172D3D),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = VioletStudio,
    error = CoralRecord,
    background = MidnightBg,
    onBackground = MistText,
    surface = MidnightSurface,
    onSurface = MistText,
    surfaceContainer = MidnightSurface,
    surfaceContainerHigh = MidnightSurfaceHigh,
    surfaceContainerHighest = MidnightSurfaceHighest,
    surfaceVariant = MidnightSurfaceHigh,
    onSurfaceVariant = MistMuted,
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF334155)
)

val ObsidianLightScheme: ColorScheme = lightColorScheme(
    primary = MintDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = CyanDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    tertiary = Color(0xFF6D28D9),
    error = Color(0xFFE11D48),
    background = LightBg,
    onBackground = SlateInk,
    surface = LightSurface,
    onSurface = SlateInk,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = Color(0xFFDCE4EE),
    surfaceVariant = LightSurfaceHigh,
    onSurfaceVariant = SlateMuted,
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFCBD5E1)
)

val MinimalistLightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF0F172A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF1F5F9),
    onPrimaryContainer = Color(0xFF0F172A),
    secondary = Color(0xFF334155),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = Color(0xFF1E293B),
    tertiary = Color(0xFF2563EB),
    error = Color(0xFFE11D48),
    background = Color(0xFFFAFAFB),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF2F5F9),
    surfaceContainerHighest = Color(0xFFE2E8F0),
    surfaceVariant = Color(0xFFF2F5F9),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFCBD5E1)
)

val MinimalistDarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFE2E8F0),
    onPrimary = Color(0xFF1E2024),
    primaryContainer = Color(0xFF2D3239),
    onPrimaryContainer = Color(0xFFF1F5F9),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF1E2024),
    secondaryContainer = Color(0xFF333842),
    onSecondaryContainer = Color(0xFFE2E8F0),
    tertiary = Color(0xFF93C5FD),
    error = CoralRecord,
    background = Color(0xFF202124),
    onBackground = Color(0xFFE8EAED),
    surface = Color(0xFF292A2D),
    onSurface = Color(0xFFE8EAED),
    surfaceContainer = Color(0xFF292A2D),
    surfaceContainerHigh = Color(0xFF35373B),
    surfaceContainerHighest = Color(0xFF404247),
    surfaceVariant = Color(0xFF35373B),
    onSurfaceVariant = Color(0xFF9AA0A6),
    outline = Color(0xFF5F6368),
    outlineVariant = Color(0xFF5F6368)
)

val BrutalistLightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF18181B),
    onPrimary = Color(0xFFFAFAFA),
    primaryContainer = Color(0xFFE4E4E7),
    onPrimaryContainer = Color(0xFF18181B),
    secondary = Color(0xFFD97706),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF78350F),
    tertiary = Color(0xFF0284C7),
    error = Color(0xFFDC2626),
    background = Color(0xFFFAF9F6),
    onBackground = Color(0xFF18181B),
    surface = Color.White,
    onSurface = Color(0xFF18181B),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF0EFEA),
    surfaceContainerHighest = Color(0xFFE4E4E7),
    surfaceVariant = Color(0xFFF0EFEA),
    onSurfaceVariant = Color(0xFF27272A),
    outline = Color(0xFF18181B),
    outlineVariant = Color(0xFF18181B)
)

val BrutalistDarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFFBBF24),
    onPrimary = Color(0xFF202124),
    primaryContainer = Color(0xFF382F22),
    onPrimaryContainer = Color(0xFFFDE68A),
    secondary = Color(0xFFE2E8F0),
    onSecondary = Color(0xFF18191D),
    secondaryContainer = Color(0xFF32363E),
    onSecondaryContainer = Color(0xFFF4F4F5),
    tertiary = Color(0xFF38BDF8),
    error = CoralRecord,
    background = Color(0xFF18191D),
    onBackground = Color(0xFFF4F4F5),
    surface = Color(0xFF23252B),
    onSurface = Color(0xFFF4F4F5),
    surfaceContainer = Color(0xFF23252B),
    surfaceContainerHigh = Color(0xFF2E313A),
    surfaceContainerHighest = Color(0xFF383C46),
    surfaceVariant = Color(0xFF2E313A),
    onSurfaceVariant = Color(0xFFA1A1AA),
    outline = Color(0xFFFBBF24),
    outlineVariant = Color(0xFFFBBF24)
)

val PastelLightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF059669),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCFCE7),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = Color(0xFFF97316),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFEDD5),
    onSecondaryContainer = Color(0xFF7C2D12),
    tertiary = Color(0xFF10B981),
    error = Color(0xFFE11D48),
    background = Color(0xFFF4FAF6),
    onBackground = Color(0xFF132A20),
    surface = Color.White,
    onSurface = Color(0xFF132A20),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFE7F7EE),
    surfaceContainerHighest = Color(0xFFD5F0E2),
    surfaceVariant = Color(0xFFE7F7EE),
    onSurfaceVariant = Color(0xFF2D5745),
    outline = Color(0xFF10B981),
    outlineVariant = Color(0xFF10B981).copy(alpha = 0.5f)
)

val PastelDarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF1B2421),
    primaryContainer = Color(0xFF233B32),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFFFDBA74),
    onSecondary = Color(0xFF271B14),
    secondaryContainer = Color(0xFF3D2E28),
    onSecondaryContainer = Color(0xFFFFEDD5),
    tertiary = Color(0xFF5EEAD4),
    error = CoralRecord,
    background = Color(0xFF1E2422),
    onBackground = Color(0xFFE8F0EC),
    surface = Color(0xFF272F2C),
    onSurface = Color(0xFFE8F0EC),
    surfaceContainer = Color(0xFF272F2C),
    surfaceContainerHigh = Color(0xFF323D39),
    surfaceContainerHighest = Color(0xFF3D4B46),
    surfaceVariant = Color(0xFF323D39),
    onSurfaceVariant = Color(0xFFA5B8B0),
    outline = Color(0xFF10B981),
    outlineVariant = Color(0xFF10B981).copy(alpha = 0.5f)
)

fun baseSchemeFor(style: DesignStyle, dark: Boolean): ColorScheme = when (style) {
    DesignStyle.OBSIDIAN_NEON -> if (dark) ObsidianDarkScheme else ObsidianLightScheme
    DesignStyle.MINIMALIST -> if (dark) MinimalistDarkScheme else MinimalistLightScheme
    DesignStyle.BRUTALIST -> if (dark) BrutalistDarkScheme else BrutalistLightScheme
    DesignStyle.PASTEL -> if (dark) PastelDarkScheme else PastelLightScheme
}
